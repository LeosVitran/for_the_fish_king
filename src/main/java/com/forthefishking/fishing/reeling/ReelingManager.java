package com.forthefishking.fishing.reeling;

import com.forthefishking.compat.CompatHooks;
import com.forthefishking.config.ModServerConfig;
import com.forthefishking.core.FishMeasurementMath;
import com.forthefishking.core.FishTier;
import com.forthefishking.core.FishVariant;
import com.forthefishking.core.SpecimenData;
import com.forthefishking.data.FishSpec;
import com.forthefishking.data.FishSpecManager;
import com.forthefishking.data.ModTags;
import com.forthefishking.fishing.BiteHintTracker;
import com.forthefishking.item.TrophyBaitItem;
import com.forthefishking.registry.ModSounds;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemFishedEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Random;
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
    private final Map<Integer, SpecimenData> preBuiltSpecimenByHookId = new ConcurrentHashMap<>();
    private final Map<UUID, Long> recastGuardUntilTick = new ConcurrentHashMap<>();
    private final Set<Integer> bypassRetrieveHookIds = ConcurrentHashMap.newKeySet();
    private final Random random = new Random();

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
        return maxDist * maxDist;
    }

    @Nullable
    public SpecimenData consumePreBuiltSpecimen(int hookEntityId) {
        return preBuiltSpecimenByHookId.remove(hookEntityId);
    }

    /**
     * Called from {@code FishingHookBiteMixin#retrieve} when a player attempts to retrieve a biting hook.
     *
     * @return {@code true} if the retrieve call was intercepted to start (or continue) a reeling session,
     *         {@code false} to let vanilla/modded retrieve execute immediately.
     */
    public boolean onHookRetrieveAttempt(FishingHook hook, ItemStack rod, int nibble, int hookLuck) {
        if (hook == null || hook.level().isClientSide() || !(hook.level() instanceof ServerLevel level)) {
            return false;
        }
        if (bypassRetrieveHookIds.contains(hook.getId())) {
            return false;
        }
        if (!(hook.getPlayerOwner() instanceof ServerPlayer player)) {
            return false;
        }

        // If already reeling this hook, absorb accidental duplicate retrieve calls
        if (playerByHookId.containsKey(hook.getId())) {
            return true;
        }

        if (!isReelingSystemEnabled()) {
            return false;
        }

        // Only intercept real fish bites (not empty recasts or hooked entities)
        if (nibble <= 0 || hook.getHookedIn() != null) {
            return false;
        }

        InteractionHand rodHand = resolveRodHand(player, rod);
        boolean isCustomHookSubclass = hook.getClass() != FishingHook.class;

        List<ItemStack> preRolledDrops = null;
        SpecimenData preBuiltSpecimen = null;
        FishTier tier;
        FishVariant variant = FishVariant.NORMAL;
        float weightGrams;

        double baitLuck = TrophyBaitItem.findBestBait(player).map(m -> m.bait().luckBonus()).orElse(0.0);
        double totalLuck = Math.max(0.0, hookLuck + player.getLuck() + baitLuck);
        OptionalDouble preRolledPct = BiteHintTracker.INSTANCE.peekPercentileForHook(hook.getId());

        if (!isCustomHookSubclass) {
            // Standard FishingHook (covers vanilla + loot-table-injected fish packs):
            // Pre-roll loot so junk/treasure skips reeling instantly, and real fish drive exact fight stats!
            preRolledDrops = rollVanillaFishingLoot(level, hook, player, rod, hookLuck);
            ItemStack firstFish = findFirstEligibleFish(preRolledDrops);
            if (firstFish == null) {
                return false; // Junk or treasure (boots, enchanted book, etc.) -> instant vanilla retrieve
            }

            FishSpec spec = FishSpecManager.INSTANCE.resolve(firstFish);
            FishMeasurementMath.Measurement measurement = preRolledPct.isPresent()
                    ? FishMeasurementMath.fromPercentile(spec, preRolledPct.getAsDouble(), random)
                    : FishMeasurementMath.roll(spec, random, totalLuck);
            variant = FishVariant.roll(random, totalLuck);
            weightGrams = Math.max(0.1f, Math.round(measurement.weightGrams() * variant.weightMultiplier() * 10.0f) / 10.0f);
            tier = measurement.tier();

            ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(firstFish.getItem());
            long gameDay = Math.max(1L, (level.getDayTime() / 24000L) + 1L);
            ResourceLocation biomeId = resolveBiomeId(level, player);
            preBuiltSpecimen = new SpecimenData(
                    itemId,
                    measurement.lengthCm(),
                    weightGrams,
                    tier,
                    player.getScoreboardName(),
                    gameDay,
                    biomeId,
                    false,
                    variant
            );
        } else {
            // Third-party FishingHook subclass (e.g. Aquaculture 2): let subclass run its own retrieve() on win
            double pct = preRolledPct.orElseGet(() -> FishMeasurementMath.roll(FishSpec.fallbackForRarity(Rarity.COMMON), random, totalLuck).percentile());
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
            return false;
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
                preBuiltSpecimen,
                profile,
                hookAngleRad,
                player.getYRot(),
                player.getXRot()
        );

        sessionsByPlayer.put(player.getUUID(), session);
        playerByHookId.put(hook.getId(), player.getUUID());

        // Hook-set splash cue
        level.playSound(null, hook.getX(), hook.getY(), hook.getZ(),
                ModSounds.BIG_FISH_BITE.get(), SoundSource.NEUTRAL,
                profile.tier().isLargeOrAbove() ? 1.0f : 0.65f,
                profile.tier().isFishKing() ? 0.62f : 0.95f);

        dispatchSync(player, session, true);
        return true;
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
        if (sessionsByPlayer.isEmpty()) {
            return;
        }

        Iterator<Map.Entry<UUID, ReelingSession>> it = sessionsByPlayer.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, ReelingSession> entry = it.next();
            UUID playerId = entry.getKey();
            ReelingSession session = entry.getValue();

            ServerPlayer player = server.getPlayerList().getPlayer(playerId);
            if (player == null || !player.isAlive() || player.isRemoved()) {
                it.remove();
                playerByHookId.remove(session.hookEntityId());
                continue;
            }

            if (!(player.level() instanceof ServerLevel level)) {
                it.remove();
                playerByHookId.remove(session.hookEntityId());
                continue;
            }

            Entity hookEntity = level.getEntity(session.hookEntityId());
            if (!(hookEntity instanceof FishingHook hook) || hook.isRemoved() || player.fishing != hook || !isHoldingRod(player, session.rodHand())) {
                it.remove();
                playerByHookId.remove(session.hookEntityId());
                dispatchEndSync(player, session.hookEntityId(), session.profile().tier());
                outcomeDispatcher.accept(player, new OutcomeEvent(ReelingOutcome.CANCELLED, session.profile().tier()));
                continue;
            }

            if (session.isAbortRequested()) {
                it.remove();
                playerByHookId.remove(session.hookEntityId());
                hook.discard();
                dispatchEndSync(player, session.hookEntityId(), session.profile().tier());
                outcomeDispatcher.accept(player, new OutcomeEvent(ReelingOutcome.CANCELLED, session.profile().tier()));
                continue;
            }

            ReelingPhysics.StepResult result = session.tick(level, player, hook);
            switch (result) {
                case ONGOING -> {
                    if (session.shouldSyncToClientNow()) {
                        dispatchSync(player, session, true);
                    }
                }
                case CAUGHT -> {
                    it.remove();
                    playerByHookId.remove(session.hookEntityId());
                    markRecastGuard(playerId, server.getTickCount());
                    dispatchEndSync(player, session.hookEntityId(), session.profile().tier());
                    outcomeDispatcher.accept(player, new OutcomeEvent(ReelingOutcome.CAUGHT, session.profile().tier()));
                    completeCatch(level, player, hook, session);
                }
                case SNAPPED -> {
                    it.remove();
                    playerByHookId.remove(session.hookEntityId());
                    markRecastGuard(playerId, server.getTickCount());
                    BiteHintTracker.INSTANCE.clearForHook(hook.getId());
                    session.damageRodOnSnap(player);
                    level.playSound(null, player.getX(), player.getY(), player.getZ(),
                            ModSounds.LINE_SNAP.get(), SoundSource.PLAYERS, 1.0f, 1.0f);
                    level.sendParticles(ParticleTypes.CRIT, hook.getX(), hook.getY() + 0.25, hook.getZ(),
                            10, 0.25, 0.2, 0.25, 0.12);
                    hook.discard();
                    dispatchEndSync(player, session.hookEntityId(), session.profile().tier());
                    outcomeDispatcher.accept(player, new OutcomeEvent(ReelingOutcome.SNAPPED, session.profile().tier()));
                }
                case ESCAPED -> {
                    it.remove();
                    playerByHookId.remove(session.hookEntityId());
                    markRecastGuard(playerId, server.getTickCount());
                    BiteHintTracker.INSTANCE.clearForHook(hook.getId());
                    level.playSound(null, hook.getX(), hook.getY(), hook.getZ(),
                            ModSounds.FISH_THRASH.get(), SoundSource.NEUTRAL, 0.85f, 0.72f);
                    hook.discard();
                    dispatchEndSync(player, session.hookEntityId(), session.profile().tier());
                    outcomeDispatcher.accept(player, new OutcomeEvent(ReelingOutcome.ESCAPED, session.profile().tier()));
                }
            }
        }
    }

    public void abortForPlayer(ServerPlayer player, ReelingOutcome reason) {
        if (player == null) {
            return;
        }
        ReelingSession removed = sessionsByPlayer.remove(player.getUUID());
        if (removed != null) {
            playerByHookId.remove(removed.hookEntityId());
            preBuiltSpecimenByHookId.remove(removed.hookEntityId());
            dispatchEndSync(player, removed.hookEntityId(), removed.profile().tier());
            outcomeDispatcher.accept(player, new OutcomeEvent(reason, removed.profile().tier()));
        }
    }

    public void onHookRemoved(int hookEntityId) {
        UUID playerId = playerByHookId.remove(hookEntityId);
        preBuiltSpecimenByHookId.remove(hookEntityId);
        bypassRetrieveHookIds.remove(hookEntityId);
        if (playerId != null) {
            sessionsByPlayer.remove(playerId);
        }
    }

    public void clearAll() {
        sessionsByPlayer.clear();
        playerByHookId.clear();
        preBuiltSpecimenByHookId.clear();
        recastGuardUntilTick.clear();
        bypassRetrieveHookIds.clear();
    }

    private void completeCatch(ServerLevel level, ServerPlayer player, FishingHook hook, ReelingSession session) {
        ItemStack rod = player.getItemInHand(session.rodHand());
        int hookId = hook.getId();

        if (session.isCustomHookSubclass() || session.preRolledDrops() == null) {
            // Custom FishingHook subclass (e.g. Aquaculture 2): bypass our intercept and run native retrieve()
            bypassRetrieveHookIds.add(hookId);
            try {
                int rodDamage = hook.retrieve(rod);
                if (rodDamage > 0 && !rod.isEmpty()) {
                    EquipmentSlot slot = session.rodHand() == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
                    rod.hurtAndBreak(rodDamage, player, slot);
                }
            } finally {
                bypassRetrieveHookIds.remove(hookId);
            }
            return;
        }

        // Standard FishingHook: deliver the exact pre-rolled drops through NeoForge ItemFishedEvent
        if (session.preBuiltSpecimen() != null) {
            preBuiltSpecimenByHookId.put(hookId, session.preBuiltSpecimen());
        }

        List<ItemStack> drops = new ArrayList<>();
        for (ItemStack stack : session.preRolledDrops()) {
            if (!stack.isEmpty()) {
                drops.add(stack.copy());
            }
        }

        int rodDamage = hook.onGround() ? 2 : 1;
        ItemFishedEvent event = new ItemFishedEvent(drops, rodDamage, hook);
        NeoForge.EVENT_BUS.post(event);

        if (event.isCanceled()) {
            // Our FishingInterceptHandler canceled vanilla item spawning and took over cleanly
            hook.discard();
            int finalDamage = event.getRodDamage();
            if (finalDamage > 0 && !rod.isEmpty()) {
                EquipmentSlot slot = session.rodHand() == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
                rod.hurtAndBreak(finalDamage, player, slot);
            }
            preBuiltSpecimenByHookId.remove(hookId);
            return;
        }

        // Fallback if event was not canceled (e.g., third-party size policy SKIP_EXISTING)
        preBuiltSpecimenByHookId.remove(hookId);
        CriteriaTriggers.FISHING_ROD_HOOKED.trigger(player, rod, hook, drops);
        for (ItemStack drop : drops) {
            ItemEntity itemEntity = new ItemEntity(level, hook.getX(), hook.getY(), hook.getZ(), drop);
            double dx = player.getX() - hook.getX();
            double dy = player.getY() - hook.getY();
            double dz = player.getZ() - hook.getZ();
            itemEntity.setDeltaMovement(dx * 0.1, dy * 0.1 + Math.sqrt(Math.sqrt(dx * dx + dy * dy + dz * dz)) * 0.08, dz * 0.1);
            level.addFreshEntity(itemEntity);
            level.addFreshEntity(new ExperienceOrb(player.level(), player.getX(), player.getY() + 0.5, player.getZ() + 0.5, level.random.nextInt(6) + 1));
            if (drop.is(ItemTags.FISHES)) {
                player.awardStat(Stats.FISH_CAUGHT, 1);
            }
        }

        hook.discard();
        if (rodDamage > 0 && !rod.isEmpty()) {
            EquipmentSlot slot = session.rodHand() == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
            rod.hurtAndBreak(rodDamage, player, slot);
        }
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

    private static List<ItemStack> rollVanillaFishingLoot(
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

    @Nullable
    private static ItemStack findFirstEligibleFish(List<ItemStack> drops) {
        for (ItemStack stack : drops) {
            if (ModTags.isEligibleFish(stack)) {
                Optional<Float> thirdPartyLen = CompatHooks.detectThirdPartyLengthCm(stack);
                if (thirdPartyLen.isPresent()
                        && ModServerConfig.THIRD_PARTY_SIZE_POLICY.get() == ModServerConfig.ThirdPartySizePolicy.SKIP_EXISTING) {
                    continue;
                }
                return stack;
            }
        }
        return null;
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

    private static ResourceLocation resolveBiomeId(ServerLevel level, ServerPlayer player) {
        Biome biome = level.getBiome(player.blockPosition()).value();
        ResourceLocation key = level.registryAccess().registryOrThrow(Registries.BIOME).getKey(biome);
        return key != null ? key : ResourceLocation.withDefaultNamespace("plains");
    }
}
