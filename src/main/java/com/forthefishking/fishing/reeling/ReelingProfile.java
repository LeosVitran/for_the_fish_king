package com.forthefishking.fishing.reeling;

import com.forthefishking.core.FishTier;
import com.forthefishking.core.FishVariant;

/**
 * Immutable physics & difficulty profile for a single hooked fish, driven directly by its
 * real-world tier, weight, variant morph, and the angler's rod enchantments.
 * <p>
 * Pacing guarantees:
 * <ul>
 *   <li>TINY / COMMON: pure white-line safe zone, holding right-click lands smoothly in 1.5–3.5s.</li>
 *   <li>LARGE: 10–16s tactical fight (2–3 pull/thrash cycles, holding blindly snaps).</li>
 *   <li>GIANT: 16–26s intense duel with directional counter-pulling and desperate final run.</li>
 *   <li>FISH_KING / Fantasy morphs: 24–38s epic tug-of-war with opening surge, near-shore dashes, and final run.</li>
 * </ul>
 */
public record ReelingProfile(
        FishTier tier,
        FishVariant variant,
        float maxStamina,
        float initialDistance,
        float maxDistance,
        float basePullForce,
        float weightMultiplier,
        boolean canThrash,
        boolean hasOpeningBurst,
        boolean hasFinalRun,
        int minRestTicks,
        int maxRestTicks,
        int minPullTicks,
        int maxPullTicks,
        int minThrashTicks,
        int maxThrashTicks,
        float thrashChance,
        float reelSpeedBlocksPerSec,
        int maxOverstressTicks,
        float luckTensionReduction,
        int unbreakingLevel,
        double difficultyScale
) {
    public static final float LANDING_DISTANCE = 2.2f;
    public static final float NEAR_SHORE_DASH_DISTANCE = 5.4f;

    public static ReelingProfile create(
            FishTier rawTier,
            float weightGrams,
            FishVariant rawVariant,
            double actualHorizontalDistance,
            int unbreakingLevel,
            int lureLevel,
            int luckOfSeaLevel,
            double maxDistanceConfig,
            double difficultyScaleConfig
    ) {
        FishTier tier = rawTier != null ? rawTier : FishTier.COMMON;
        FishVariant variant = rawVariant != null ? rawVariant : FishVariant.NORMAL;
        double diffScale = Math.max(0.5, Math.min(2.0, difficultyScaleConfig));
        float maxDist = (float) Math.max(20.0, Math.min(64.0, maxDistanceConfig));

        // Fantasy morphs elevate fight intensity by one tier (up to FISH_KING)
        FishTier fightTier = tier;
        if (variant.isFantasy()) {
            fightTier = switch (tier) {
                case TINY, COMMON -> FishTier.LARGE;
                case LARGE -> FishTier.GIANT;
                case GIANT, FISH_KING -> FishTier.FISH_KING;
            };
        }

        double weightKg = Math.max(0.05, weightGrams / 1000.0);
        float weightMult = (float) clamp(0.90 + 0.12 * Math.log(1.0 + weightKg), 0.88, 1.40);
        float variantStaminaMult = variant.isFantasy() ? 1.22f : (variant.isRealistic() ? 1.08f : 1.00f);

        float maxStamina;
        float minInitDist;
        float maxInitDist;
        float basePullForce;
        boolean canThrash;
        boolean hasOpeningBurst;
        boolean hasFinalRun;
        int minRest;
        int maxRest;
        int minPull;
        int maxPull;
        int minThrash;
        int maxThrash;
        float thrashChance;

        switch (fightTier) {
            case TINY -> {
                maxStamina = 14.0f;
                minInitDist = 6.5f;
                maxInitDist = 9.0f;
                basePullForce = 0.08f;
                canThrash = false;
                hasOpeningBurst = false;
                hasFinalRun = false;
                minRest = 40;
                maxRest = 60;
                minPull = 12;
                maxPull = 20;
                minThrash = 0;
                maxThrash = 0;
                thrashChance = 0.0f;
            }
            case COMMON -> {
                maxStamina = 24.0f;
                minInitDist = 8.8f;
                maxInitDist = 13.0f;
                basePullForce = 0.14f;
                canThrash = false;
                hasOpeningBurst = false;
                hasFinalRun = false;
                minRest = 36;
                maxRest = 55;
                minPull = 16;
                maxPull = 26;
                minThrash = 0;
                maxThrash = 0;
                thrashChance = 0.0f;
            }
            case LARGE -> {
                maxStamina = 96.0f * weightMult * variantStaminaMult;
                minInitDist = 15.0f;
                maxInitDist = 21.0f;
                basePullForce = 0.72f * weightMult * (float) diffScale;
                canThrash = true;
                hasOpeningBurst = false;
                hasFinalRun = false;
                minRest = 26;
                maxRest = 42;
                minPull = 38;
                maxPull = 60;
                minThrash = 26;
                maxThrash = 38;
                thrashChance = 0.52f;
            }
            case GIANT -> {
                maxStamina = 165.0f * weightMult * variantStaminaMult;
                minInitDist = 18.5f;
                maxInitDist = 25.0f;
                basePullForce = 0.90f * weightMult * (float) diffScale;
                canThrash = true;
                hasOpeningBurst = false;
                hasFinalRun = true;
                minRest = 22;
                maxRest = 36;
                minPull = 36;
                maxPull = 58;
                minThrash = 32;
                maxThrash = 48;
                thrashChance = 0.65f;
            }
            default -> { // FISH_KING
                maxStamina = 240.0f * weightMult * variantStaminaMult;
                minInitDist = 21.5f;
                maxInitDist = 27.5f;
                basePullForce = 1.06f * weightMult * (float) diffScale;
                canThrash = true;
                hasOpeningBurst = true;
                hasFinalRun = true;
                minRest = 18;
                maxRest = 32;
                minPull = 34;
                maxPull = 54;
                minThrash = 36;
                maxThrash = 54;
                thrashChance = 0.76f;
            }
        }

        // Clamp virtual distance based on actual cast distance, bounded cleanly for both tiny ponds & wide oceans
        float upper = Math.min(maxInitDist, maxDist - 9.0f);
        float clampedInitDist = (float) clamp(actualHorizontalDistance, Math.min(minInitDist, upper), upper);

        int safeUnbreaking = Math.max(0, Math.min(10, unbreakingLevel));
        int safeLure = Math.max(0, Math.min(10, lureLevel));
        int safeLuck = Math.max(0, Math.min(10, luckOfSeaLevel));

        // Lure boosts reel-in speed (+8% per level)
        float reelSpeed = 3.95f * (1.0f + 0.08f * safeLure);

        // Unbreaking extends red-line overstress grace buffer (+12% per level; base 22 ticks = 1.10s for readable tension pacing)
        int maxOverstress = Math.max(16, Math.round(22.0f * (1.0f + 0.12f * safeUnbreaking)));

        // Luck of the Sea dampens peak burst tension (-5% per level, capped at -25%)
        float luckReduction = (float) Math.max(0.75, 1.0 - 0.05 * safeLuck);

        return new ReelingProfile(
                fightTier,
                variant,
                maxStamina,
                clampedInitDist,
                maxDist,
                basePullForce,
                weightMult,
                canThrash,
                hasOpeningBurst,
                hasFinalRun,
                minRest,
                maxRest,
                minPull,
                maxPull,
                minThrash,
                maxThrash,
                thrashChance,
                reelSpeed,
                maxOverstress,
                luckReduction,
                safeUnbreaking,
                diffScale
        );
    }

    public boolean isSmallWhiteLineFish() {
        return !canThrash;
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
