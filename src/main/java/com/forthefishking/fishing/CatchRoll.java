package com.forthefishking.fishing;

import com.forthefishking.config.ModServerConfig.ThirdPartySizePolicy;
import com.forthefishking.core.FishMeasurementMath;
import com.forthefishking.core.FishTier;
import com.forthefishking.core.FishVariant;
import com.forthefishking.data.FishSpec;
import com.forthefishking.item.TrophyBaitItem;
import net.minecraft.world.entity.player.Player;

import javax.annotation.Nullable;

import java.util.Optional;
import java.util.Random;

/** One random draw per bite. Replaying it against the final event stack never rerolls the fish. */
public record CatchRoll(double uniform, long seed, double baseLuck, @Nullable TrophyBaitItem bait) {
    public record Result(float lengthCm, float weightGrams, FishTier tier, FishVariant variant) {}

    static CatchRoll create(Player owner, int hookLuck, Random random) {
        return new CatchRoll(random.nextDouble(), random.nextLong(),
                hookLuck + (owner == null ? 0 : owner.getLuck()),
                owner == null ? null : TrophyBaitItem.findBestBait(owner).map(TrophyBaitItem.BaitMatch::bait).orElse(null));
    }

    public double previewBonus() {
        return bait == null ? 0 : bait.luckBonus();
    }

    public double percentile(double bonus) {
        double luck = net.minecraft.util.Mth.clamp(baseLuck + bonus, 0.0, 5.0);
        return Math.pow(uniform, 1.0 / (1.0 + luck * 0.08));
    }

    public Result measure(FishSpec spec, Optional<Float> existingLength, ThirdPartySizePolicy policy, double bonus) {
        Random random = new Random(seed);
        FishMeasurementMath.Measurement measurement;
        if (policy == ThirdPartySizePolicy.IMPORT_EXISTING && existingLength.isPresent()) {
            float length = FishMeasurementMath.roundLength(existingLength.get());
            double pct = FishMeasurementMath.percentileForLength(spec, length);
            double eps = (random.nextDouble() * 2 - 1) * FishMeasurementMath.MAX_PLUMPNESS_VARIANCE;
            float weight = FishMeasurementMath.computeWeightGrams(spec.densityK(), length, eps);
            measurement = new FishMeasurementMath.Measurement(length, weight, FishTier.fromPercentile(pct), pct);
        } else {
            measurement = FishMeasurementMath.fromPercentile(spec, percentile(bonus), random);
        }
        FishVariant variant = FishVariant.roll(random, baseLuck + bonus);
        float weight = Math.max(0.1f, Math.round(measurement.weightGrams() * variant.weightMultiplier() * 10f) / 10f);
        return new Result(measurement.lengthCm(), weight, measurement.tier(), variant);
    }
}
