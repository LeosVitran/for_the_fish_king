package com.forthefishking.fishing;

import com.forthefishking.compat.CompatHooks;
import com.forthefishking.config.ModServerConfig;
import com.forthefishking.core.FishMeasurementMath;
import com.forthefishking.core.FishTier;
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
import com.forthefishking.registry.ModAttachments;
import com.forthefishking.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.ItemFishedEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Random;

/**
 * Core server-side fishing intercept and lifecycle handler.
 * Runs at {@link EventPriority#LOW} so fishing minigame mods (such as Stardew Fishing) can run first.
 */
public final class FishingInterceptHandler {
    private static final Random RANDOM = new Random();

    @SubscribeEvent(priority = EventPriority.LOW)
    public void onItemFished(ItemFishedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!(player.level() instanceof ServerLevel serverLevel)) {
            return;
        }

        List<ItemStack> drops = event.getDrops();
        if (drops.isEmpty()) {
            return;
        }

        FishingHook hook = event.getHookEntity();
        OptionalDouble preRolledPercentile = hook != null
                ? BiteHintTracker.INSTANCE.consumePercentileForHook(hook.getId())
                : OptionalDouble.empty();

        ItemStack interceptedFish = null;
        List<ItemStack> passthroughDrops = new ArrayList<>();

        for (ItemStack drop : drops) {
            if (interceptedFish == null && shouldInterceptFish(drop)) {
                interceptedFish = drop.copy();
            } else if (!drop.isEmpty()) {
                passthroughDrops.add(drop.copy());
            }
        }

        if (interceptedFish == null) {
            return;
        }

        // Cancel vanilla item spawning to prevent duplication, then preserve all vanilla fishing side effects
        event.setCanceled(true);

        ItemStack rodStack = findFishingRodInHands(player);
        if (hook != null) {
            CriteriaTriggers.FISHING_ROD_HOOKED.trigger(player, rodStack, hook, drops);
        }
        player.awardStat(Stats.FISH_CAUGHT, 1);

        // Spawn vanilla XP orb
        serverLevel.addFreshEntity(new ExperienceOrb(
                serverLevel, player.getX(), player.getY() + 0.5, player.getZ() + 0.5,
                serverLevel.random.nextInt(6) + 1
        ));

        // Spawn any non-fish bonus drops as normal
        if (hook != null) {
            for (ItemStack extra : passthroughDrops) {
                spawnFishedItemEntity(serverLevel, hook, player, extra);
            }
        }

        double baitBonus = TrophyBaitItem.consumeBestBait(player);
        if (baitBonus > 0.0) {
            serverLevel.sendParticles(ParticleTypes.GLOW,
                    player.getX(), player.getY() + 1.0, player.getZ(),
                    8, 0.35, 0.25, 0.35, 0.05);
        }

        SpecimenData preBuilt = hook != null ? ReelingManager.INSTANCE.consumePreBuiltSpecimen(hook.getId()) : null;
        SpecimenData specimenData = preBuilt != null
                ? preBuilt
                : buildSpecimenData(serverLevel, player, interceptedFish, preRolledPercentile, baitBonus);

        // Record in persistent Fishing Journal (auto-synced to client via NeoForge AttachmentType)
        FishingJournalData currentJournal = player.getData(ModAttachments.FISHING_JOURNAL.get());
        FishingJournalData.RecordOutcome outcome = currentJournal.recordCatch(specimenData);
        player.setData(ModAttachments.FISHING_JOURNAL.get(), outcome.updated());

        if (outcome.isNotableDiscovery()) {
            specimenData = specimenData.withPersonalRecord(true);
        }

        triggerCatchCelebration(serverLevel, player, specimenData, outcome);

        long currentServerTick = serverLevel.getServer().getTickCount();
        PendingCatchManager.INSTANCE.registerPendingCatch(player, interceptedFish, specimenData, currentServerTick);
    }

    @SubscribeEvent
    public void onServerTick(ServerTickEvent.Post event) {
        PendingCatchManager.INSTANCE.tick(event.getServer());
        ReelingManager.INSTANCE.tick(event.getServer());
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
        boolean isRod = event.getItemStack().canPerformAction(ItemAbilities.FISHING_ROD_CAST)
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
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof FishingHook hook) {
            BiteHintTracker.INSTANCE.clearForHook(hook.getId());
            ReelingManager.INSTANCE.onHookRemoved(hook.getId());
        }
    }

    @SubscribeEvent
    public void onServerStopping(ServerStoppingEvent event) {
        PendingCatchManager.INSTANCE.settleAllOnlineAndClear(event.getServer());
        BiteHintTracker.INSTANCE.clearAll();
        ReelingManager.INSTANCE.clearAll();
    }

    private static boolean shouldInterceptFish(ItemStack stack) {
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
            OptionalDouble preRolledPercentile,
            double baitLuckBonus
    ) {
        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(rawFish.getItem());
        FishSpec spec = FishSpecManager.INSTANCE.resolve(rawFish);

        double totalLuck = Math.max(0.0, player.getLuck() + baitLuckBonus);
        FishMeasurementMath.Measurement measurement;
        Optional<Float> thirdPartyLen = CompatHooks.detectThirdPartyLengthCm(rawFish);
        if (thirdPartyLen.isPresent()
                && ModServerConfig.THIRD_PARTY_SIZE_POLICY.get() == ModServerConfig.ThirdPartySizePolicy.IMPORT_EXISTING) {
            float len = FishMeasurementMath.roundLength(thirdPartyLen.get());
            double pct = FishMeasurementMath.percentileForLength(spec, len);
            double eps = (RANDOM.nextDouble() * 2.0 - 1.0) * FishMeasurementMath.MAX_PLUMPNESS_VARIANCE;
            float weight = FishMeasurementMath.computeWeightGrams(spec.densityK(), len, eps);
            measurement = new FishMeasurementMath.Measurement(len, weight, FishTier.fromPercentile(pct), pct);
        } else if (preRolledPercentile.isPresent()) {
            measurement = FishMeasurementMath.fromPercentile(spec, preRolledPercentile.getAsDouble(), RANDOM);
        } else {
            measurement = FishMeasurementMath.roll(spec, RANDOM, totalLuck);
        }

        FishVariant variant = FishVariant.roll(RANDOM, totalLuck);
        float adjustedWeight = Math.max(0.1f, Math.round(measurement.weightGrams() * variant.weightMultiplier() * 10.0f) / 10.0f);

        long gameDay = Math.max(1L, (level.getDayTime() / 24000L) + 1L);
        ResourceLocation biomeId = resolveBiomeId(level, player);

        return new SpecimenData(
                itemId,
                measurement.lengthCm(),
                adjustedWeight,
                measurement.tier(),
                player.getScoreboardName(),
                gameDay,
                biomeId,
                false,
                variant
        );
    }

    private static ResourceLocation resolveBiomeId(ServerLevel level, ServerPlayer player) {
        Biome biome = level.getBiome(player.blockPosition()).value();
        ResourceLocation key = level.registryAccess().registryOrThrow(Registries.BIOME).getKey(biome);
        return key != null ? key : ResourceLocation.withDefaultNamespace("plains");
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

    private static ItemStack findFishingRodInHands(ServerPlayer player) {
        if (player.getMainHandItem().getItem() instanceof FishingRodItem) {
            return player.getMainHandItem();
        }
        if (player.getOffhandItem().getItem() instanceof FishingRodItem) {
            return player.getOffhandItem();
        }
        return ItemStack.EMPTY;
    }

    private static void spawnFishedItemEntity(ServerLevel level, FishingHook hook, ServerPlayer player, ItemStack stack) {
        ItemEntity itemEntity = new ItemEntity(level, hook.getX(), hook.getY(), hook.getZ(), stack);
        double dx = player.getX() - hook.getX();
        double dy = player.getY() - hook.getY();
        double dz = player.getZ() - hook.getZ();
        itemEntity.setDeltaMovement(dx * 0.1, dy * 0.1 + Math.sqrt(Math.sqrt(dx * dx + dy * dy + dz * dz)) * 0.08, dz * 0.1);
        level.addFreshEntity(itemEntity);
    }
}
