package com.forthefishking.fishing;

import com.forthefishking.config.ModServerConfig;
import com.forthefishking.core.FishTier;
import com.forthefishking.item.TrophyBaitItem;
import com.forthefishking.registry.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.OptionalDouble;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

/**
 * Tracks pre-rolled fish size percentiles at bite time so big fish / Fish Kings produce
 * authentic bobber dip, splash, and sound hints that match the actual caught fish.
 */
public final class BiteHintTracker {
    public static final BiteHintTracker INSTANCE = new BiteHintTracker();

    public record BiteHintEvent(int hookEntityId, FishTier tier) {}

    private record PreRolledBite(double percentile, FishTier tier, long createdGameTime) {}

    private final Map<Integer, PreRolledBite> activeBites = new ConcurrentHashMap<>();
    private final Random random = new Random();
    private volatile BiConsumer<ServerPlayer, BiteHintEvent> clientHintDispatcher = (player, evt) -> {};

    BiteHintTracker() {}

    public void setClientHintDispatcher(BiConsumer<ServerPlayer, BiteHintEvent> dispatcher) {
        this.clientHintDispatcher = dispatcher != null ? dispatcher : (player, evt) -> {};
    }

    public void onHookBite(FishingHook hook, int hookLuck) {
        if (hook == null || hook.level().isClientSide() || !(hook.level() instanceof ServerLevel serverLevel)) {
            return;
        }

        Player owner = hook.getPlayerOwner();
        double baitLuck = TrophyBaitItem.findBestBait(owner).map(m -> m.bait().luckBonus()).orElse(0.0);
        double totalLuck = Math.max(0.0, hookLuck + (owner != null ? owner.getLuck() : 0.0) + baitLuck);
        double percentile = rollPercentileWithLuck(random, totalLuck);
        FishTier tier = FishTier.fromPercentile(percentile);

        recordPreRoll(hook.getId(), percentile, tier, serverLevel.getGameTime());

        if (!ModServerConfig.ENABLE_BITE_HINT.get() || !tier.isLargeOrAbove()) {
            return;
        }

        applyHeavyBiteEffects(serverLevel, hook, owner, tier);
    }

    void recordPreRoll(int hookEntityId, double percentile, FishTier tier, long gameTime) {
        activeBites.put(hookEntityId, new PreRolledBite(percentile, tier, gameTime));
    }

    public OptionalDouble peekPercentileForHook(int hookEntityId) {
        PreRolledBite bite = activeBites.get(hookEntityId);
        return bite != null ? OptionalDouble.of(bite.percentile()) : OptionalDouble.empty();
    }

    public OptionalDouble consumePercentileForHook(int hookEntityId) {
        PreRolledBite bite = activeBites.remove(hookEntityId);
        return bite != null ? OptionalDouble.of(bite.percentile()) : OptionalDouble.empty();
    }

    public void clearForHook(int hookEntityId) {
        activeBites.remove(hookEntityId);
    }

    public void clearAll() {
        activeBites.clear();
    }

    static double rollPercentileWithLuck(Random rng, double luckBonus) {
        double u = rng.nextDouble();
        if (luckBonus > 0.0) {
            double clampedLuck = Math.min(5.0, luckBonus);
            double power = 1.0 / (1.0 + clampedLuck * 0.08);
            u = Math.pow(u, power);
        }
        return u;
    }

    private void applyHeavyBiteEffects(ServerLevel level, FishingHook hook, Player owner, FishTier tier) {
        double extraDip;
        int splashCount;
        int bubbleCount;
        float pitch;

        switch (tier) {
            case FISH_KING -> {
                extraDip = 0.45;
                splashCount = 26;
                bubbleCount = 14;
                pitch = 0.58f;
            }
            case GIANT -> {
                extraDip = 0.32;
                splashCount = 16;
                bubbleCount = 9;
                pitch = 0.72f;
            }
            default -> { // LARGE
                extraDip = 0.20;
                splashCount = 10;
                bubbleCount = 5;
                pitch = 0.85f;
            }
        }

        Vec3 vel = hook.getDeltaMovement();
        hook.setDeltaMovement(vel.x, vel.y - extraDip, vel.z);
        hook.hurtMarked = true;

        double x = hook.getX();
        double y = hook.getY() + 0.1;
        double z = hook.getZ();

        level.sendParticles(ParticleTypes.SPLASH, x, y, z, splashCount, 0.35, 0.15, 0.35, 0.22);
        level.sendParticles(ParticleTypes.BUBBLE_POP, x, y, z, bubbleCount, 0.30, 0.10, 0.30, 0.08);
        if (tier.isFishKing()) {
            level.sendParticles(ParticleTypes.WAX_ON, x, y + 0.2, z, 10, 0.35, 0.25, 0.35, 0.06);
        }

        level.playSound(null, x, y, z, ModSounds.BIG_FISH_BITE.get(), SoundSource.NEUTRAL, 1.0f, pitch);

        if (owner instanceof ServerPlayer serverPlayer) {
            clientHintDispatcher.accept(serverPlayer, new BiteHintEvent(hook.getId(), tier));
        }
    }
}
