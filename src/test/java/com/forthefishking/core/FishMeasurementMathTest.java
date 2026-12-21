package com.forthefishking.core;

import com.forthefishking.data.FishSpec;
import com.forthefishking.data.FishSpecManager;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class FishMeasurementMathTest {

    private static final FishSpec COD_SPEC = new FishSpec(
            25.0f, 60.0f, 150.0f, 0.0105,
            Optional.of(ResourceLocation.fromNamespaceAndPath("forthefishking", "specimen/cod")),
            60.0f
    );

    @Test
    void lengthAndWeightAlwaysStayWithinConfiguredBounds() {
        Random random = new Random(42L);
        for (int i = 0; i < 20_000; i++) {
            FishMeasurementMath.Measurement m = FishMeasurementMath.roll(COD_SPEC, random);
            assertTrue(m.lengthCm() >= COD_SPEC.minLengthCm() && m.lengthCm() <= COD_SPEC.maxLengthCm(),
                    "Length out of bounds: " + m.lengthCm());

            double baseWeight = COD_SPEC.densityK() * m.lengthCm() * m.lengthCm() * m.lengthCm();
            double minWeight = baseWeight * (1.0 - FishMeasurementMath.MAX_PLUMPNESS_VARIANCE) - 1.0;
            double maxWeight = baseWeight * (1.0 + FishMeasurementMath.MAX_PLUMPNESS_VARIANCE) + 1.0;
            assertTrue(m.weightGrams() >= minWeight && m.weightGrams() <= maxWeight,
                    "Weight out of bounds for L=" + m.lengthCm() + ": " + m.weightGrams());
        }
    }

    @Test
    void empiricalTierDistributionMatchesDesignPercentiles() {
        Random random = new Random(20261221L);
        int samples = 50_000;
        Map<FishTier, Integer> counts = new EnumMap<>(FishTier.class);
        for (FishTier tier : FishTier.values()) {
            counts.put(tier, 0);
        }

        for (int i = 0; i < samples; i++) {
            FishMeasurementMath.Measurement m = FishMeasurementMath.roll(COD_SPEC, random);
            counts.merge(m.tier(), 1, Integer::sum);
        }

        assertEquals(0.05, counts.get(FishTier.TINY) / (double) samples, 0.005);
        assertEquals(0.65, counts.get(FishTier.COMMON) / (double) samples, 0.008);
        assertEquals(0.20, counts.get(FishTier.LARGE) / (double) samples, 0.007);
        assertEquals(0.08, counts.get(FishTier.GIANT) / (double) samples, 0.005);
        assertEquals(0.02, counts.get(FishTier.FISH_KING) / (double) samples, 0.003);
    }

    @Test
    void lengthMappingIsStrictlyIncreasingAndInvertible() {
        double prev = 0.0;
        double[] quantiles = {0.01, 0.05, 0.25, 0.50, 0.70, 0.90, 0.98, 0.995};
        for (double q : quantiles) {
            double len = FishMeasurementMath.lengthForPercentile(COD_SPEC, q);
            assertTrue(len > prev, "Length must strictly increase with percentile");
            prev = len;

            double recovered = FishMeasurementMath.percentileForLength(COD_SPEC, len);
            assertEquals(q, recovered, 0.002, "Inverse percentile mismatch at q=" + q);
        }
        assertEquals(COD_SPEC.avgLengthCm(), FishMeasurementMath.lengthForPercentile(COD_SPEC, 0.50), 0.01);
    }

    @Test
    void fishSpecManagerResolvesDatapackTargetItemIds() {
        ResourceLocation mapped = FishSpecManager.resolveTargetItemId(
                ResourceLocation.fromNamespaceAndPath("forthefishking", "minecraft/cod"));
        assertEquals(ResourceLocation.withDefaultNamespace("cod"), mapped);

        ResourceLocation thirdParty = FishSpecManager.resolveTargetItemId(
                ResourceLocation.fromNamespaceAndPath("modpack", "aquaculture/arapaima"));
        assertEquals(ResourceLocation.fromNamespaceAndPath("aquaculture", "arapaima"), thirdParty);

        ResourceLocation direct = FishSpecManager.resolveTargetItemId(
                ResourceLocation.fromNamespaceAndPath("forthefishking", "river_bass"));
        assertEquals(ResourceLocation.fromNamespaceAndPath("forthefishking", "river_bass"), direct);
    }

    @Test
    void codecsRoundTripAndFormattingWorks() {
        JsonElement specJson = FishSpec.CODEC.encodeStart(JsonOps.INSTANCE, COD_SPEC).getOrThrow();
        FishSpec decodedSpec = FishSpec.CODEC.parse(JsonOps.INSTANCE, specJson).getOrThrow();
        assertEquals(COD_SPEC, decodedSpec);

        SpecimenData specimen = new SpecimenData(
                ResourceLocation.withDefaultNamespace("cod"),
                128.4f,
                22450.0f,
                FishTier.FISH_KING,
                "LeosVitran",
                15L,
                ResourceLocation.withDefaultNamespace("ocean"),
                true
        );
        JsonElement specimenJson = SpecimenData.CODEC.encodeStart(JsonOps.INSTANCE, specimen).getOrThrow();
        SpecimenData decodedSpecimen = SpecimenData.CODEC.parse(JsonOps.INSTANCE, specimenJson).getOrThrow();
        assertEquals(specimen, decodedSpecimen);
        assertEquals("128.4 cm", specimen.formattedLength());
        assertEquals("22.45 kg", specimen.formattedWeight());

        SpecimenData tiny = new SpecimenData(
                ResourceLocation.withDefaultNamespace("tropical_fish"),
                9.2f,
                14.5f,
                FishTier.TINY,
                "Alex",
                1L,
                ResourceLocation.withDefaultNamespace("warm_ocean"),
                false
        );
        assertEquals("14.5 g", tiny.formattedWeight());
    }
}
