package com.forthefishking.fishing;

import com.forthefishking.compat.CompatHooks;
import com.forthefishking.config.ModServerConfig;
import com.forthefishking.core.FishVariant;
import com.forthefishking.core.SpecimenData;
import com.forthefishking.data.FishSpec;
import com.forthefishking.data.FishSpecManager;
import com.forthefishking.data.ModTags;
import com.forthefishking.fishing.reeling.ReelingManager;
import com.forthefishking.fishing.reeling.ReelingOutcome;
import com.forthefishking.item.FishSpecimenItem;
import com.forthefishking.item.TrophyBaitItem;
import com.forthefishking.journal.FishingJournalData;
import com.forthefishking.journal.JournalStorage;
import com.forthefishking.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.biome.Biome;
import net.minecraftforge.common.ToolActions;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.ItemFishedEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;

/**
 * Core server-side fishing intercept and lifecycle handler.
 * Runs at {@link EventPriority#LOWEST} so fishing minigame mods (such as Stardew Fishing) can run first.
 */
public final class FishingInterceptHandler {
    private static final Random RANDOM = new Random();

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onItemFished(ItemFishedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!(player.level instanceof ServerLevel serverLevel)) {
            return;
        }

        List<ItemStack> drops = event.getDrops();
        if (drops.isEmpty()) {
            return;
        }

        FishingHook hook = event.getHookEntity();
        int selected = -1;
        for (int i = 0; i < drops.size(); i++) {
            if (shouldInterceptFish(drops.get(i))) {
                selected = i;
                break;
            }
        }
        if (selected < 0) return;

        event.setCanceled(true);
        List<ItemStack> passthroughDrops = new ArrayList<>();
        ItemStack interceptedFish = splitForDecision(drops.get(selected), passthroughDrops);
        // Vanilla awards XP per original loot entry, never per item in a split stack.
        for (int i = 0; i < drops.size(); i++) {
            ItemStack drop = drops.get(i);
            if (drop.isEmpty()) continue;
            if (i != selected) passthroughDrops.add(drop.copy());
            awardFishingLoot(serverLevel, player, i == selected || drop.is(ItemTags.FISHES));
        }

        if (hook != null) {
            CriteriaTriggers.FISHING_ROD_HOOKED.trigger(player, findFishingRodInHands(player), hook, drops);
        }
        for (ItemStack extra : passthroughDrops) {
            if (hook != null) spawnFishedItemEntity(serverLevel, hook, player, extra);
            else player.drop(extra, false);
        }

        CatchRoll roll = hook == null ? CatchRoll.create(player, 0, RANDOM)
                : BiteHintTracker.INSTANCE.take(hook.getId(), player);
        double baitBonus = TrophyBaitItem.consumeSelectedBait(player, roll.bait());
        if (baitBonus > 0.0) {
            player.inventoryMenu.broadcastChanges();
            serverLevel.sendParticles(ParticleTypes.GLOW,
                    player.getX(), player.getY() + 1.0, player.getZ(),
                    8, 0.35, 0.25, 0.35, 0.05);
        }

        SpecimenData specimenData = buildSpecimenData(serverLevel, player, interceptedFish, roll, baitBonus);

        FishingJournalData.RecordOutcome outcome = JournalStorage.recordCatch(player, specimenData);

        if (outcome.isNotableDiscovery()) {
            specimenData = specimenData.withPersonalRecord(true);
        }

        triggerCatchCelebration(serverLevel, player, specimenData, outcome);

        long currentServerTick = serverLevel.getServer().getTickCount();
        PendingCatchManager.INSTANCE.registerPendingCatch(player, interceptedFish, specimenData, currentServerTick);
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            PendingCatchManager.INSTANCE.tick(event.getServer());
            ReelingManager.INSTANCE.tick(event.getServer());
        }
    }

    @SubscribeEvent
    public void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            JournalStorage.syncToClient(player);
        }
    }

    @SubscribeEvent
    public void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            JournalStorage.syncToClient(player);
        }
    }

    @SubscribeEvent
    public void onPlayerClone(PlayerEvent.Clone event) {
        JournalStorage.copyOnClone(event.getOriginal(), event.getEntity());
    }

    @SubscribeEvent
    public void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ReelingManager.INSTANCE.abortForPlayer(player, ReelingOutcome.CANCELLED);
            PendingCatchManager.INSTANCE.settleFallback(player, false);
        }
    }

    @SubscribeEvent
    public void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ReelingManager.INSTANCE.abortForPlayer(player, ReelingOutcome.CANCELLED);
        }
    }

    @SubscribeEvent
    public void onPlayerDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ReelingManager.INSTANCE.abortForPlayer(player, ReelingOutcome.CANCELLED);
            PendingCatchManager.INSTANCE.settleFallback(player, true);
        }
    }

    @SubscribeEvent
    public void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        long serverTick = player.server != null ? player.server.getTickCount() : 0L;
        boolean isRod = event.getItemStack().canPerformAction(ToolActions.FISHING_ROD_CAST)
                || event.getItemStack().getItem() instanceof FishingRodItem;

        // During an active 3D reeling session OR right after it finishes (post-reeling recast guard),
        // absorb leftover held right-clicks so the rod does not instantly recast & auto-fillet the new catch!
        if (isRod && (ReelingManager.INSTANCE.isPlayerReeling(player.getUUID())
                || ReelingManager.INSTANCE.isInRecastGuard(player.getUUID(), serverTick))) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.CONSUME);
            return;
        }

        // Recasting the fishing rod deliberately settles any prior pending catch automatically
        // (with a brief 12-tick anti-accidental grace period right after catch registration)
        if (isRod && player.fishing == null) {
            Optional<PendingCatch> pending = PendingCatchManager.INSTANCE.getPending(player.getUUID());
            if (pending.isPresent() && (serverTick - pending.get().createdServerTick()) >= 12L) {
                PendingCatchManager.INSTANCE.settleFallback(player, false);
            }
        }
    }

    @SubscribeEvent
    public void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
        if (!event.getLevel().isClientSide && event.getEntity() instanceof FishingHook hook) {
            BiteHintTracker.INSTANCE.clearForHook(hook.getId());
            ReelingManager.INSTANCE.onHookRemoved(hook);
        }
    }

    @SubscribeEvent
    public void onServerStopping(ServerStoppingEvent event) {
        PendingCatchManager.INSTANCE.settleAllOnlineAndClear(event.getServer());
        BiteHintTracker.INSTANCE.clearAll();
        ReelingManager.INSTANCE.clearAll();
    }

    static ItemStack splitForDecision(ItemStack stack, List<ItemStack> extras) {
        if (stack.getCount() > 1) {
            ItemStack remaining = stack.copy();
            remaining.shrink(1);
            extras.add(remaining);
        }
        ItemStack decision = stack.copy();
        decision.setCount(1);
        return decision;
    }

    public static boolean shouldInterceptFish(ItemStack stack) {
        if (!ModTags.isEligibleFish(stack)) {
            return false;
        }
        Optional<Float> thirdPartyLen = CompatHooks.detectThirdPartyLengthCm(stack);
        if (thirdPartyLen.isPresent()
                && ModServerConfig.THIRD_PARTY_SIZE_POLICY.get() == ModServerConfig.ThirdPartySizePolicy.SKIP_EXISTING) {
            return false;
        }
        return true;
    }

    private static SpecimenData buildSpecimenData(
            ServerLevel level,
            ServerPlayer player,
            ItemStack rawFish,
            CatchRoll roll,
            double baitLuckBonus
    ) {
        ResourceLocation itemId = Registry.ITEM.getKey(rawFish.getItem());
        FishSpec spec = FishSpecManager.INSTANCE.resolve(rawFish);

        CatchRoll.Result measurement = roll.measure(spec, CompatHooks.detectThirdPartyLengthCm(rawFish),
                ModServerConfig.THIRD_PARTY_SIZE_POLICY.get(), baitLuckBonus);

        long gameDay = Math.max(1L, (level.getDayTime() / 24000L) + 1L);
        ResourceLocation biomeId = resolveBiomeId(level, player);

        return new SpecimenData(
                itemId,
                measurement.lengthCm(),
                measurement.weightGrams(),
                measurement.tier(),
                player.getScoreboardName(),
                gameDay,
                biomeId,
                false,
                measurement.variant()
        );
    }

    private static ResourceLocation resolveBiomeId(ServerLevel level, ServerPlayer player) {
        Biome biome = level.getBiome(player.blockPosition()).value();
        ResourceLocation key = level.registryAccess().registryOrThrow(Registry.BIOME_REGISTRY).getKey(biome);
        return key != null ? key : new ResourceLocation("plains");
    }

    private static void triggerCatchCelebration(
            ServerLevel level,
            ServerPlayer player,
            SpecimenData data,
            FishingJournalData.RecordOutcome outcome
    ) {
        Component fishName = FishSpecimenItem.resolveFishDisplayName(data.sourceItem());

        if (data.tier().isFishKing()) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    ModSounds.FISH_KING_FANFARE.get(), SoundSource.PLAYERS, 1.0f, 1.0f);
            level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING,
                    player.getX(), player.getY() + 1.2, player.getZ(),
                    24, 0.5, 0.4, 0.5, 0.15);

            if (ModServerConfig.BROADCAST_FISH_KING.get()) {
                Component broadcast = Component.translatable(
                        "chat.forthefishking.fish_king_broadcast",
                        Component.literal(data.catcherName()).withStyle(ChatFormatting.YELLOW),
                        fishName.copy().withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                        Component.literal(data.formattedLength()).withStyle(ChatFormatting.WHITE),
                        Component.literal(data.formattedWeight()).withStyle(ChatFormatting.WHITE)
                ).withStyle(ChatFormatting.GOLD);
                level.getServer().getPlayerList().broadcastSystemMessage(broadcast, false);
            }
        } else if (outcome.brokeAnyRecord()) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    ModSounds.RECORD_BREAK.get(), SoundSource.PLAYERS, 0.9f, 1.15f);
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                    player.getX(), player.getY() + 1.1, player.getZ(),
                    14, 0.4, 0.3, 0.4, 0.1);
            String key = (outcome.brokeLength() && outcome.brokeWeight())
                    ? "chat.forthefishking.personal_record_dual"
                    : (outcome.brokeLength() ? "chat.forthefishking.personal_record_length" : "chat.forthefishking.personal_record_weight");
            player.sendSystemMessage(Component.translatable(key, fishName, data.formattedLength(), data.formattedWeight())
                    .withStyle(ChatFormatting.GREEN));
        } else if (outcome.isNewSpecies()) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    ModSounds.RECORD_BREAK.get(), SoundSource.PLAYERS, 0.7f, 1.3f);
            player.sendSystemMessage(Component.translatable("chat.forthefishking.new_species_unlocked", fishName)
                    .withStyle(ChatFormatting.AQUA));
        }

        // Dedicated celebration for ultra-rare fantasy morphs & realistic morph discoveries
        FishVariant variant = data.variant();
        if (variant.isFantasy()) {
            if (!data.tier().isFishKing()) {
                level.playSound(null, player.getX(), player.getY(), player.getZ(),
                        ModSounds.FISH_KING_FANFARE.get(), SoundSource.PLAYERS, 1.0f, 1.18f);
            }
            level.sendParticles(ParticleTypes.END_ROD,
                    player.getX(), player.getY() + 1.25, player.getZ(),
                    28, 0.55, 0.45, 0.55, 0.12);
            if (ModServerConfig.BROADCAST_FISH_KING.get()) {
                Component fantasyBroadcast = Component.translatable(
                        "chat.forthefishking.fantasy_variant_broadcast",
                        Component.literal(data.catcherName()).withStyle(ChatFormatting.YELLOW),
                        variant.displayName(),
                        fishName.copy().withStyle(variant.chatFormatting(), ChatFormatting.BOLD),
                        Component.literal(data.formattedLength()).withStyle(ChatFormatting.WHITE)
                ).withStyle(ChatFormatting.LIGHT_PURPLE);
                level.getServer().getPlayerList().broadcastSystemMessage(fantasyBroadcast, false);
            }
        } else if (variant.isRealistic()) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    ModSounds.RECORD_BREAK.get(), SoundSource.PLAYERS, 0.75f, 1.28f);
            player.sendSystemMessage(Component.translatable(
                    "chat.forthefishking.realistic_variant_caught",
                    variant.displayName(),
                    fishName.copy().withStyle(ChatFormatting.WHITE)
            ).withStyle(ChatFormatting.GRAY));
        }
    }

    public static ItemStack findFishingRodInHands(ServerPlayer player) {
        if (player.getMainHandItem().canPerformAction(ToolActions.FISHING_ROD_CAST)
                || player.getMainHandItem().getItem() instanceof FishingRodItem) {
            return player.getMainHandItem();
        }
        if (player.getOffhandItem().canPerformAction(ToolActions.FISHING_ROD_CAST)
                || player.getOffhandItem().getItem() instanceof FishingRodItem) {
            return player.getOffhandItem();
        }
        return ItemStack.EMPTY;
    }

    public static void awardFishingLoot(ServerLevel level, ServerPlayer player, boolean fish) {
        level.addFreshEntity(new ExperienceOrb(level, player.getX(), player.getY() + 0.5, player.getZ() + 0.5,
                level.random.nextInt(6) + 1));
        if (fish) player.awardStat(Stats.FISH_CAUGHT, 1);
    }

    public static void spawnFishedItemEntity(ServerLevel level, FishingHook hook, ServerPlayer player, ItemStack stack) {
        ItemEntity itemEntity = new ItemEntity(level, hook.getX(), hook.getY(), hook.getZ(), stack);
        double dx = player.getX() - hook.getX();
        double dy = player.getY() - hook.getY();
        double dz = player.getZ() - hook.getZ();
        itemEntity.setDeltaMovement(dx * 0.1, dy * 0.1 + Math.sqrt(Math.sqrt(dx * dx + dy * dy + dz * dz)) * 0.08, dz * 0.1);
        level.addFreshEntity(itemEntity);
    }
}
