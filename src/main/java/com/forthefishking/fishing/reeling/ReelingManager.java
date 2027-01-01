package com.forthefishking.fishing.reeling;

import com.forthefishking.compat.CompatHooks;
import com.forthefishking.config.ModServerConfig;
import com.forthefishking.core.FishTier;
import com.forthefishking.core.FishVariant;
import com.forthefishking.data.FishSpecManager;
import com.forthefishking.fishing.BiteHintTracker;
import com.forthefishking.fishing.CatchRoll;
import com.forthefishking.fishing.FishingInterceptHandler;
import com.forthefishking.registry.ModSounds;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemFishedEvent;

import javax.annotation.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

/**
 * Server-authoritative coordinator for active 3D line-tension reeling sessions.
 * <p>
 * Keeps zero direct client-only imports for dedicated-server safety; client synchronization
 * is wired via callback dispatchers in {@code ModNetworking}.
 */
public final class ReelingManager {
    public static final ReelingManager INSTANCE = new ReelingManager();

    public record SyncSnapshot(
            int hookEntityId,
            boolean active,
            float tension,
            float staminaRatio,
            float distance,
            float maxDistance,
            float overstressRatio,
            FishBehaviorState behaviorState,
            int lateralSign,
            float counterBonus,
            FishTier tier
    ) {}

    public record OutcomeEvent(ReelingOutcome outcome, FishTier tier) {}

    /** Grace window (ticks) after a reeling session ends during which leftover right-click holds cannot recast/auto-fillet. */
    public static final int POST_REELING_RECAST_GUARD_TICKS = 16;

    private final Map<UUID, ReelingSession> sessionsByPlayer = new ConcurrentHashMap<>();
    private final Map<Integer, UUID> playerByHookId = new ConcurrentHashMap<>();
    private final Map<UUID, Long> recastGuardUntilTick = new ConcurrentHashMap<>();
    private final Set<Integer> bypassRetrieveHookIds = ConcurrentHashMap.newKeySet();

    private volatile BiConsumer<ServerPlayer, SyncSnapshot> stateDispatcher = (player, snap) -> {};
    private volatile BiConsumer<ServerPlayer, OutcomeEvent> outcomeDispatcher = (player, evt) -> {};

    private ReelingManager() {}

    public void setDispatchers(
            BiConsumer<ServerPlayer, SyncSnapshot> stateDispatcher,
            BiConsumer<ServerPlayer, OutcomeEvent> outcomeDispatcher
    ) {
        this.stateDispatcher = stateDispatcher != null ? stateDispatcher : (p, s) -> {};
        this.outcomeDispatcher = outcomeDispatcher != null ? outcomeDispatcher : (p, o) -> {};
    }

    public boolean isReelingSystemEnabled() {
        return switch (ModServerConfig.REELING_MODE.get()) {
            case DISABLED -> false;
            case ENABLED -> true;
            case AUTO -> !CompatHooks.isExternalFishingMinigameLoaded();
        };
    }

    public boolean isPlayerReeling(UUID playerId) {
        return playerId != null && sessionsByPlayer.containsKey(playerId);
    }

    public boolean isInRecastGuard(UUID playerId, long currentServerTick) {
        if (playerId == null) {
            return false;
        }
        Long until = recastGuardUntilTick.get(playerId);
        if (until == null) {
            return false;
        }
        if (currentServerTick >= until) {
            recastGuardUntilTick.remove(playerId, until);
            return false;
        }
        return true;
    }

    void markRecastGuard(UUID playerId, long currentServerTick) {
        if (playerId != null) {
            recastGuardUntilTick.put(playerId, currentServerTick + POST_REELING_RECAST_GUARD_TICKS);
        }
    }

    public boolean isHookReeling(int hookEntityId) {
        return playerByHookId.containsKey(hookEntityId);
    }

    public boolean isBypassingRetrieve(int hookEntityId) {
        return bypassRetrieveHookIds.contains(hookEntityId);
    }

    public double getAllowedMaxDistanceSqr(int hookEntityId) {
        UUID playerId = playerByHookId.get(hookEntityId);
        if (playerId == null) {
            return 1024.0; // Vanilla 32^2
        }
        ReelingSession session = sessionsByPlayer.get(playerId);
        double maxDist = session != null ? session.profile().maxDistance() + 6.0 : 46.0;
        // A short virtual line must still allow a physical cast anywhere in vanilla reach.
        return Math.max(1024.0, maxDist * maxDist);
    }

    /** Negative means vanilla owns retrieval. Otherwise the caller applies the returned rod damage. */
    public int onHookRetrieveAttempt(FishingHook hook, ItemStack rod, int nibble, int hookLuck) {
        if (hook == null || !(hook.level() instanceof ServerLevel level)
                || bypassRetrieveHookIds.contains(hook.getId())
                || !(hook.getPlayerOwner() instanceof ServerPlayer player)) return -1;
        if (isHookReeling(hook.getId())) return 0;
        if (nibble <= 0 || hook.getHookedIn() != null
                || !player.isAlive() || player.isRemoved() || hook.isRemoved()
                || hook.distanceToSqr(player) > 1024.0) return -1;

        boolean isCustomHookSubclass = hook.getClass() != FishingHook.class;
        List<ItemStack> preRolledDrops = isCustomHookSubclass
                ? null
                : BiteHintTracker.INSTANCE.getPreRolledDrops(hook.getId());

        if (!isReelingSystemEnabled()) {
            // Even when 3D reeling is disabled, settle the exact bite-time pre-rolled drops so
            // vanilla never re-rolls a Big Fish / Fish King bite into junk like rotten flesh.
            if (!isCustomHookSubclass && preRolledDrops != null && !CompatHooks.isExternalFishingMinigameLoaded()) {
                return settleDrops(level, player, hook, rod, preRolledDrops);
            }
            return -1;
        }

        InteractionHand rodHand = resolveRodHand(player, rod);
        FishTier tier;
        FishVariant variant = FishVariant.NORMAL;
        float weightGrams;
        CatchRoll roll = BiteHintTracker.INSTANCE.getOrCreate(hook.getId(), player, hookLuck);

        if (!isCustomHookSubclass) {
            // Reuse the bite-time pre-rolled drops if available; otherwise roll once here.
            // From here on vanilla must never run its loot table a second time.
            if (preRolledDrops == null) {
                preRolledDrops = rollVanillaFishingLoot(level, hook, player, rod, hookLuck);
            }
            ItemStack firstFish = preRolledDrops.stream().filter(FishingInterceptHandler::shouldInterceptFish)
                    .findFirst().orElse(null);
            if (firstFish == null) return settleDrops(level, player, hook, rod, preRolledDrops);

            CatchRoll.Result preview = roll.measure(FishSpecManager.INSTANCE.resolve(firstFish),
                    CompatHooks.detectThirdPartyLengthCm(firstFish), ModServerConfig.THIRD_PARTY_SIZE_POLICY.get(),
                    roll.previewBonus());
            variant = preview.variant();
            weightGrams = preview.weightGrams();
            tier = preview.tier();
        } else {
            // A subclass still owns its loot table and retrieve implementation.
            double pct = roll.percentile(roll.previewBonus());
            tier = FishTier.fromPercentile(pct);
            weightGrams = switch (tier) {
                case TINY -> 250.0f;
                case COMMON -> 1200.0f;
                case LARGE -> 4500.0f;
                case GIANT -> 14000.0f;
                case FISH_KING -> 35000.0f;
            };
        }

        // Optional server config: allow casual servers to skip reeling for small fish
        if (ModServerConfig.SKIP_REELING_FOR_TINY_AND_COMMON.get()
                && !tier.isLargeOrAbove()
                && !variant.isFantasy()) {
            return preRolledDrops == null ? -1 : settleDrops(level, player, hook, rod, preRolledDrops);
        }

        // End any stale session owned by this player
        abortForPlayer(player, ReelingOutcome.CANCELLED);

        int unbreaking = getEnchantmentLevel(level, rod, Enchantments.UNBREAKING);
        int lure = getEnchantmentLevel(level, rod, Enchantments.LURE);
        int luckOfSea = getEnchantmentLevel(level, rod, Enchantments.LUCK_OF_THE_SEA);

        double dx = hook.getX() - player.getX();
        double dz = hook.getZ() - player.getZ();
        double horizDist = Math.hypot(dx, dz);
        float hookAngleRad = (float) Math.atan2(dz, dx);

        ReelingProfile profile = ReelingProfile.create(
                tier,
                weightGrams,
                variant,
                horizDist,
                unbreaking,
                lure,
                luckOfSea,
                ModServerConfig.MAX_LINE_DISTANCE.get(),
                ModServerConfig.REELING_DIFFICULTY_SCALE.get()
        );

        ReelingSession session = new ReelingSession(
                player.getUUID(),
                hook.getId(),
                rodHand,
                isCustomHookSubclass,
                preRolledDrops,
                profile,
                hookAngleRad,
                player.getYRot()
        );

        sessionsByPlayer.put(player.getUUID(), session);
        playerByHookId.put(hook.getId(), player.getUUID());

        // Hook-set splash cue
        level.playSound(null, hook.getX(), hook.getY(), hook.getZ(),
                ModSounds.BIG_FISH_BITE.get(), SoundSource.NEUTRAL,
                profile.tier().isLargeOrAbove() ? 1.0f : 0.65f,
                profile.tier().isFishKing() ? 0.62f : 0.95f);

        dispatchSync(player, session, true);
        return 0;
    }

    public void handlePlayerInput(ServerPlayer player, int hookEntityId, boolean reelingHeld, float yaw, float pitch, boolean abort) {
        if (player == null) {
            return;
        }
        ReelingSession session = sessionsByPlayer.get(player.getUUID());
        if (session == null || session.hookEntityId() != hookEntityId) {
            return;
        }
        session.updateInput(reelingHeld, yaw, pitch, abort);
    }

    public void tick(MinecraftServer server) {
        long now = server.getTickCount();
        recastGuardUntilTick.values().removeIf(until -> now >= until);
        for (ReelingSession session : sessionsByPlayer.values()) {
            ServerPlayer player = server.getPlayerList().getPlayer(session.playerId());
            if (player == null || !player.isAlive() || player.isRemoved()) {
                finish(session, player, ReelingOutcome.CANCELLED);
                continue;
            }

            ServerLevel level = player.serverLevel();
            Entity entity = level.getEntity(session.hookEntityId());
            if (!(entity instanceof FishingHook hook) || hook.isRemoved() || player.fishing != hook) {
                finish(session, player, ReelingOutcome.CANCELLED);
                continue;
            }
            if (!isHoldingRod(player, session.rodHand()) || session.isAbortRequested()) {
                if (finish(session, player, ReelingOutcome.CANCELLED)) hook.discard();
                continue;
            }

            switch (session.tick(level, player, hook)) {
                case ONGOING -> {
                    if (session.shouldSyncToClientNow()) dispatchSync(player, session, true);
                }
                case CAUGHT -> {
                    if (finish(session, player, ReelingOutcome.CAUGHT)) completeCatch(level, player, hook, session);
                }
                case SNAPPED -> {
                    if (!finish(session, player, ReelingOutcome.SNAPPED)) continue;
                    session.damageRodOnSnap(player);
                    level.playSound(null, player.getX(), player.getY(), player.getZ(),
                            ModSounds.LINE_SNAP.get(), SoundSource.PLAYERS, 1.0f, 1.0f);
                    level.sendParticles(ParticleTypes.CRIT, hook.getX(), hook.getY() + 0.25, hook.getZ(),
                            10, 0.25, 0.2, 0.25, 0.12);
                    hook.discard();
                }
                case ESCAPED -> {
                    if (!finish(session, player, ReelingOutcome.ESCAPED)) continue;
                    level.playSound(null, hook.getX(), hook.getY(), hook.getZ(),
                            ModSounds.FISH_THRASH.get(), SoundSource.NEUTRAL, 0.85f, 0.72f);
                    hook.discard();
                }
            }
        }
    }

    private boolean finish(ReelingSession session, @Nullable ServerPlayer player, ReelingOutcome reason) {
        // Unlink first. Discarding the bobber may synchronously fire EntityLeaveLevelEvent.
        if (!sessionsByPlayer.remove(session.playerId(), session)) return false;
        playerByHookId.remove(session.hookEntityId(), session.playerId());
        if (reason != ReelingOutcome.CAUGHT) BiteHintTracker.INSTANCE.clearForHook(session.hookEntityId());
        if (player != null && player.connection != null && player.connection.isAcceptingMessages()) {
            markRecastGuard(session.playerId(), player.server.getTickCount());
            dispatchEndSync(player, session.hookEntityId(), session.profile().tier());
            outcomeDispatcher.accept(player, new OutcomeEvent(reason, session.profile().tier()));
        }
        return true;
    }

    public void abortForPlayer(ServerPlayer player, ReelingOutcome reason) {
        ReelingSession session = sessionsByPlayer.get(player.getUUID());
        if (session != null) finish(session, player, reason);
    }

    public void onHookRemoved(FishingHook hook) {
        UUID playerId = playerByHookId.get(hook.getId());
        if (playerId == null) return;
        ReelingSession session = sessionsByPlayer.get(playerId);
        if (session != null && session.hookEntityId() == hook.getId()) {
            finish(session, hook.getServer().getPlayerList().getPlayer(playerId), ReelingOutcome.CANCELLED);
        }
    }

    public void clearAll() {
        sessionsByPlayer.clear();
        playerByHookId.clear();
        recastGuardUntilTick.clear();
        bypassRetrieveHookIds.clear();
    }

    private void completeCatch(ServerLevel level, ServerPlayer player, FishingHook hook, ReelingSession session) {
        ItemStack rod = player.getItemInHand(session.rodHand());
        int hookId = hook.getId();

        int damage;
        if (session.isCustomHookSubclass() || session.preRolledDrops() == null) {
            bypassRetrieveHookIds.add(hookId);
            try {
                damage = hook.retrieve(rod);
            } finally {
                bypassRetrieveHookIds.remove(hookId);
            }
        } else {
            damage = settleDrops(level, player, hook, rod, session.preRolledDrops());
        }
        if (damage > 0 && !rod.isEmpty()) {
            EquipmentSlot slot = session.rodHand() == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
            rod.hurtAndBreak(damage, player, slot);
        }
    }

    private static int settleDrops(ServerLevel level, ServerPlayer player, FishingHook hook,
                                   ItemStack rod, List<ItemStack> drops) {
        ItemFishedEvent event = new ItemFishedEvent(drops, hook.onGround() ? 2 : 1, hook);
        NeoForge.EVENT_BUS.post(event);
        if (event.isCanceled()) {
            hook.discard();
            return Math.max(0, event.getRodDamage());
        }
        CriteriaTriggers.FISHING_ROD_HOOKED.trigger(player, rod, hook, event.getDrops());
        for (ItemStack drop : event.getDrops()) {
            if (drop.isEmpty()) continue;
            FishingInterceptHandler.spawnFishedItemEntity(level, hook, player, drop);
            FishingInterceptHandler.awardFishingLoot(level, player, drop.is(ItemTags.FISHES));
        }

        hook.discard();
        return Math.max(0, event.getRodDamage());
    }

    private void dispatchSync(ServerPlayer player, ReelingSession session, boolean active) {
        ReelingPhysics.State s = session.state();
        stateDispatcher.accept(player, new SyncSnapshot(
                session.hookEntityId(),
                active,
                s.tension,
                session.staminaRatio(),
                s.distance,
                session.profile().maxDistance(),
                session.overstressRatio(),
                s.behavior,
                s.lateralSign,
                s.lastCounterBonus,
                session.profile().tier()
        ));
    }

    private void dispatchEndSync(ServerPlayer player, int hookEntityId, FishTier tier) {
        stateDispatcher.accept(player, new SyncSnapshot(
                hookEntityId,
                false,
                0.0f,
                0.0f,
                0.0f,
                40.0f,
                0.0f,
                FishBehaviorState.RESTING,
                0,
                0.0f,
                tier
        ));
    }

    public static List<ItemStack> rollVanillaFishingLoot(
            ServerLevel level,
            FishingHook hook,
            ServerPlayer player,
            ItemStack rod,
            int hookLuck
    ) {
        LootParams lootParams = new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, hook.position())
                .withParameter(LootContextParams.TOOL, rod)
                .withParameter(LootContextParams.THIS_ENTITY, hook)
                .withParameter(LootContextParams.ATTACKING_ENTITY, player)
                .withLuck((float) hookLuck + player.getLuck())
                .create(LootContextParamSets.FISHING);
        LootTable table = level.getServer().reloadableRegistries().getLootTable(BuiltInLootTables.FISHING);
        return table.getRandomItems(lootParams);
    }

    private static InteractionHand resolveRodHand(ServerPlayer player, ItemStack rod) {
        if (!rod.isEmpty() && player.getOffhandItem() == rod) {
            return InteractionHand.OFF_HAND;
        }
        if (player.getMainHandItem().canPerformAction(ItemAbilities.FISHING_ROD_CAST)) {
            return InteractionHand.MAIN_HAND;
        }
        if (player.getOffhandItem().canPerformAction(ItemAbilities.FISHING_ROD_CAST)) {
            return InteractionHand.OFF_HAND;
        }
        return InteractionHand.MAIN_HAND;
    }

    private static boolean isHoldingRod(ServerPlayer player, InteractionHand hand) {
        return player.getItemInHand(hand).canPerformAction(ItemAbilities.FISHING_ROD_CAST);
    }

    private static int getEnchantmentLevel(ServerLevel level, ItemStack rod, net.minecraft.resources.ResourceKey<net.minecraft.world.item.enchantment.Enchantment> key) {
        if (rod.isEmpty()) {
            return 0;
        }
        return level.registryAccess()
                .lookup(Registries.ENCHANTMENT)
                .flatMap(reg -> reg.get(key))
                .map(holder -> EnchantmentHelper.getItemEnchantmentLevel(holder, rod))
                .orElse(0);
    }

}
