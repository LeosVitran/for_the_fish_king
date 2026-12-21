package com.forthefishking.core;

import com.forthefishking.data.FishSpec;

import java.util.Random;

/**
 * Pure measurement math for fish length, weight, and tier grading.
 * Decoupled from Minecraft runtime classes for unit testing and loader portability.
 */
public final class FishMeasurementMath {
    /**
     * Standard normal z-range mapped to [minLength, maxLength].
     * A 3.0-sigma two-piece log-normal places the median at avg_length while
     * matching right-skewed trophy fish growth and exact percentile cutoffs.
     */
    private static final double SIGMA_SPAN = 3.0;
    public static final double MAX_PLUMPNESS_VARIANCE = 0.12;

    public record Measurement(float lengthCm, float weightGrams, FishTier tier, double percentile) {}

    private FishMeasurementMath() {}

    public static Measurement roll(FishSpec spec, Random random) {
        return roll(spec, random, 0.0);
    }

    /**
     * Roll a fish measurement.
     *
     * @param spec       fish species specification
     * @param random     RNG source
     * @param luckBonus  optional luck modifier (>= 0 slightly biases upper tail; 0 = pure distribution)
     */
    public static Measurement roll(FishSpec spec, Random random, double luckBonus) {
        double u = random.nextDouble();
        if (luckBonus > 0.0) {
            // Mild upward bias without ever forcing guaranteed Fish Kings
            double clampedLuck = Math.min(5.0, luckBonus);
            double power = 1.0 / (1.0 + clampedLuck * 0.08);
            u = Math.pow(u, power);
        }
        return fromPercentile(spec, u, random);
    }

    public static Measurement fromPercentile(FishSpec spec, double percentile, Random random) {
        double p = clamp(percentile, 0.0, 1.0);
        float lengthCm = roundLength(lengthForPercentile(spec, p));
        double epsilon = (random.nextDouble() * 2.0 - 1.0) * MAX_PLUMPNESS_VARIANCE;
        float weightGrams = computeWeightGrams(spec.densityK(), lengthCm, epsilon);
        FishTier tier = FishTier.fromPercentile(p);
        return new Measurement(lengthCm, weightGrams, tier, p);
    }

    /**
     * Strictly monotonic mapping from percentile u in [0, 1] to length in [minLengthCm, maxLengthCm].
     */
    public static double lengthForPercentile(FishSpec spec, double percentile) {
        double p = clamp(percentile, 0.0005, 0.9995);
        double z = clamp(inverseStandardNormalCdf(p), -SIGMA_SPAN, SIGMA_SPAN);

        double logMin = Math.log(spec.minLengthCm());
        double logAvg = Math.log(spec.avgLengthCm());
        double logMax = Math.log(spec.maxLengthCm());

        double logLength;
        if (z < 0.0) {
            double sigmaLow = (logAvg - logMin) / SIGMA_SPAN;
            logLength = logAvg + z * sigmaLow;
        } else {
            double sigmaHigh = (logMax - logAvg) / SIGMA_SPAN;
            logLength = logAvg + z * sigmaHigh;
        }
        return clamp(Math.exp(logLength), spec.minLengthCm(), spec.maxLengthCm());
    }

    /**
     * Exact inverse of {@link #lengthForPercentile(FishSpec, double)}.
     * Useful when importing third-party fish lengths (e.g. Tide) into our tier grading system.
     */
    public static double percentileForLength(FishSpec spec, double lengthCm) {
        double clamped = clamp(lengthCm, spec.minLengthCm(), spec.maxLengthCm());
        double logVal = Math.log(clamped);
        double logMin = Math.log(spec.minLengthCm());
        double logAvg = Math.log(spec.avgLengthCm());
        double logMax = Math.log(spec.maxLengthCm());

        double z;
        if (logVal < logAvg) {
            double sigmaLow = (logAvg - logMin) / SIGMA_SPAN;
            z = sigmaLow > 0.0 ? (logVal - logAvg) / sigmaLow : 0.0;
        } else {
            double sigmaHigh = (logMax - logAvg) / SIGMA_SPAN;
            z = sigmaHigh > 0.0 ? (logVal - logAvg) / sigmaHigh : 0.0;
        }
        return clamp(standardNormalCdf(z), 0.0, 1.0);
    }

    public static FishTier tierForLength(FishSpec spec, double lengthCm) {
        return FishTier.fromPercentile(percentileForLength(spec, lengthCm));
    }

    public static float computeWeightGrams(double densityK, double lengthCm, double plumpnessEpsilon) {
        double eps = clamp(plumpnessEpsilon, -MAX_PLUMPNESS_VARIANCE, MAX_PLUMPNESS_VARIANCE);
        double raw = densityK * lengthCm * lengthCm * lengthCm * (1.0 + eps);
        return roundWeight(raw);
    }

    public static float roundLength(double lengthCm) {
        return (float) (Math.round(lengthCm * 10.0) / 10.0);
    }

    public static float roundWeight(double weightGrams) {
        if (weightGrams >= 100.0) {
            return (float) Math.max(1.0, Math.round(weightGrams));
        }
        return (float) Math.max(0.1, Math.round(weightGrams * 10.0) / 10.0);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    /**
     * Abramowitz & Stegun 7.1.26 approximation for standard normal CDF (max error < 7.5e-8).
     */
    static double standardNormalCdf(double z) {
        double sign = z < 0.0 ? -1.0 : 1.0;
        double x = Math.abs(z) / Math.sqrt(2.0);
        double t = 1.0 / (1.0 + 0.3275911 * x);
        double poly = (((((1.061405429 * t - 1.453152027) * t) + 1.421413741) * t - 0.284496736) * t + 0.254829592) * t;
        double erf = 1.0 - poly * Math.exp(-x * x);
        return 0.5 * (1.0 + sign * erf);
    }

    /**
     * Peter J. Acklam's rational approximation for inverse standard normal CDF (max relative error < 1.15e-9).
     */
    static double inverseStandardNormalCdf(double p) {
        final double a1 = -3.969683028665376e+01;
        final double a2 =  2.209460984245205e+02;
        final double a3 = -2.759285104469687e+02;
        final double a4 =  1.383577518672690e+02;
        final double a5 = -3.066479806614716e+01;
        final double a6 =  2.506628277459239e+00;

        final double b1 = -5.447609879822406e+01;
        final double b2 =  1.615858368580409e+02;
        final double b3 = -1.556989798598866e+02;
        final double b4 =  6.680131188771972e+01;
        final double b5 = -1.328068155288572e+01;

        final double c1 = -7.784894002430293e-03;
        final double c2 = -3.223964580411365e-01;
        final double c3 = -2.400758277161838e+00;
        final double c4 = -2.549732539343734e+00;
        final double c5 =  4.374664141464968e+00;
        final double c6 =  2.938163982698783e+00;

        final double d1 =  7.784695709041462e-03;
        final double d2 =  3.224671290700398e-01;
        final double d3 =  2.445134137142996e+00;
        final double d4 =  3.754408661907416e+00;

        final double pLow = 0.02425;
        final double pHigh = 1.0 - pLow;

        if (p < pLow) {
            double q = Math.sqrt(-2.0 * Math.log(p));
            return (((((c1 * q + c2) * q + c3) * q + c4) * q + c5) * q + c6)
                    / ((((d1 * q + d2) * q + d3) * q + d4) * q + 1.0);
        } else if (p <= pHigh) {
            double q = p - 0.5;
            double r = q * q;
            return (((((a1 * r + a2) * r + a3) * r + a4) * r + a5) * r + a6) * q
                    / (((((b1 * r + b2) * r + b3) * r + b4) * r + b5) * r + 1.0);
        } else {
            double q = Math.sqrt(-2.0 * Math.log(1.0 - p));
            return -(((((c1 * q + c2) * q + c3) * q + c4) * q + c5) * q + c6)
                    / ((((d1 * q + d2) * q + d3) * q + d4) * q + 1.0);
        }
    }
}
