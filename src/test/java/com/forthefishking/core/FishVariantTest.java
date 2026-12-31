package com.forthefishking.core;

import com.forthefishking.client.gui.CatchDecisionPolicy;
import com.forthefishking.config.ModClientConfig;
import com.forthefishking.journal.FishingJournalData;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class FishVariantTest {

    @Test
    void realisticAndUltraRareFantasyProbabilitiesStayWithinExpectedBands() {
        Random rng = new Random(20261223L);
        int samples = 200_000;
        Map<FishVariant, Integer> counts = new EnumMap<>(FishVariant.class);
        for (FishVariant v : FishVariant.values()) {
            counts.put(v, 0);
        }

        for (int i = 0; i < samples; i++) {
            FishVariant rolled = FishVariant.roll(rng, 0.0);
            counts.put(rolled, counts.get(rolled) + 1);
        }

        double fantasyRate = (counts.get(FishVariant.STARLIGHT)
                + counts.get(FishVariant.ABYSSAL)
                + counts.get(FishVariant.CELESTIAL)) / (double) samples;
        double realisticRate = (counts.get(FishVariant.PLUMP)
                + counts.get(FishVariant.SLENDER)
                + counts.get(FishVariant.CRIMSON)
                + counts.get(FishVariant.ALBINO)
                + counts.get(FishVariant.MELANISTIC)
                + counts.get(FishVariant.GOLDEN)) / (double) samples;
        double commonColorRate = (counts.get(FishVariant.SILVER)
                + counts.get(FishVariant.AZURE)
                + counts.get(FishVariant.VERDANT)
                + counts.get(FishVariant.AMBER)
                + counts.get(FishVariant.CORAL)
                + counts.get(FishVariant.INDIGO)
                + counts.get(FishVariant.BRONZE)) / (double) samples;
        double normalRate = counts.get(FishVariant.NORMAL) / (double) samples;

        // Ultra-rare fantasy morphs ~0.50% (strictly under 1.0%)
        assertTrue(fantasyRate > 0.0035 && fantasyRate < 0.0070,
                "Expected ~0.50% fantasy morph rate, got " + fantasyRate);
        // Rare realistic morphs ~12.5%
        assertTrue(realisticRate > 0.115 && realisticRate < 0.135,
                "Expected ~12.5% realistic morph rate, got " + realisticRate);
        // Everyday natural colorations ~77.0% so nearly every caught fish gets a distinct natural color
        assertTrue(commonColorRate > 0.740 && commonColorRate < 0.800,
                "Expected ~77% everyday natural coloration rate, got " + commonColorRate);
        // Original palette ~10.0%
        assertTrue(normalRate > 0.085 && normalRate < 0.115,
                "Expected ~10% original palette rate, got " + normalRate);
        // Celestial is the rarest of all
        assertTrue(counts.get(FishVariant.CELESTIAL) < counts.get(FishVariant.ABYSSAL));
        assertTrue(counts.get(FishVariant.ABYSSAL) < counts.get(FishVariant.STARLIGHT));
    }

    @Test
    void specimenDataCodecIsBackwardsCompatibleAndPreservesVariant() {
        SpecimenData original = new SpecimenData(
                ResourceLocation.withDefaultNamespace("cod"),
                110.0f, 15200.0f, FishTier.GIANT, "Angler", 12L,
                ResourceLocation.withDefaultNamespace("ocean"), false, FishVariant.STARLIGHT
        );

        JsonElement encoded = SpecimenData.CODEC.encodeStart(JsonOps.INSTANCE, original).getOrThrow();
        SpecimenData decoded = SpecimenData.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();
        assertEquals(FishVariant.STARLIGHT, decoded.variant());
        assertEquals(original, decoded);

        // Simulate a legacy save without the "variant" key -> must default cleanly to NORMAL
        JsonObject legacyObj = encoded.getAsJsonObject().deepCopy();
        legacyObj.remove("variant");
        SpecimenData legacyDecoded = SpecimenData.CODEC.parse(JsonOps.INSTANCE, legacyObj).getOrThrow();
        assertEquals(FishVariant.NORMAL, legacyDecoded.variant());
    }

    @Test
    void decisionPolicyProtectsBothRealisticAndFantasyVariantsFromAutoFillet() {
        SpecimenData commonNormal = new SpecimenData(
                ResourceLocation.withDefaultNamespace("cod"),
                50.0f, 1300.0f, FishTier.COMMON, "Player", 1L,
                ResourceLocation.withDefaultNamespace("ocean"), false, FishVariant.NORMAL
        );
        SpecimenData commonAzure = commonNormal.withVariant(FishVariant.AZURE);
        SpecimenData commonAlbino = commonNormal.withVariant(FishVariant.ALBINO);
        SpecimenData commonStarlight = commonNormal.withVariant(FishVariant.STARLIGHT);

        assertEquals(CatchDecisionPolicy.Action.AUTO_FILLET,
                CatchDecisionPolicy.evaluate(ModClientConfig.CatchDecisionMode.SMART_PROMPT, commonNormal));
        assertEquals(CatchDecisionPolicy.Action.AUTO_FILLET,
                CatchDecisionPolicy.evaluate(ModClientConfig.CatchDecisionMode.SMART_PROMPT, commonAzure));
        assertEquals(CatchDecisionPolicy.Action.PROMPT,
                CatchDecisionPolicy.evaluate(ModClientConfig.CatchDecisionMode.SMART_PROMPT, commonAlbino));
        assertEquals(CatchDecisionPolicy.Action.PROMPT,
                CatchDecisionPolicy.evaluate(ModClientConfig.CatchDecisionMode.SMART_PROMPT, commonStarlight));

        assertEquals(CatchDecisionPolicy.Action.AUTO_KEEP_SPECIMEN,
                CatchDecisionPolicy.evaluate(ModClientConfig.CatchDecisionMode.AUTO_TROPHY_ONLY, commonStarlight));
    }

    @Test
    void journalTracksDiscoveredVariantsWithoutDuplicates() {
        FishingJournalData journal = FishingJournalData.empty();
        SpecimenData normal = new SpecimenData(
                ResourceLocation.withDefaultNamespace("salmon"),
                65.0f, 3200.0f, FishTier.COMMON, "Player", 1L,
                ResourceLocation.withDefaultNamespace("river"), false, FishVariant.NORMAL
        );
        SpecimenData golden = normal.withVariant(FishVariant.GOLDEN);
        SpecimenData abyssal = normal.withVariant(FishVariant.ABYSSAL);

        journal = journal.recordCatch(normal).updated();
        assertTrue(journal.getRecord(normal.sourceItem()).orElseThrow().discoveredVariants().isEmpty());

        journal = journal.recordCatch(golden).updated();
        journal = journal.recordCatch(golden).updated();
        journal = journal.recordCatch(abyssal).updated();

        var rec = journal.getRecord(normal.sourceItem()).orElseThrow();
        assertEquals(2, rec.discoveredVariants().size());
        assertTrue(rec.discoveredVariants().contains(FishVariant.GOLDEN));
        assertTrue(rec.discoveredVariants().contains(FishVariant.ABYSSAL));
        assertEquals(2, journal.totalVariantDiscoveries());
    }

    @Test
    void colorfulRareAndFantasyVariantsHaveTieredSubtleParticles() {
        assertFalse(FishVariant.NORMAL.hasAmbientParticles());
        assertFalse(FishVariant.PLUMP.hasAmbientParticles());
        assertFalse(FishVariant.SLENDER.hasAmbientParticles());

        assertTrue(FishVariant.AZURE.hasAmbientParticles());
        assertTrue(FishVariant.GOLDEN.hasAmbientParticles());
        assertTrue(FishVariant.STARLIGHT.hasAmbientParticles());

        assertTrue(VariantParticleHelper.ambientIntervalTicks(FishVariant.STARLIGHT)
                < VariantParticleHelper.ambientIntervalTicks(FishVariant.GOLDEN));
        assertTrue(VariantParticleHelper.ambientIntervalTicks(FishVariant.GOLDEN)
                < VariantParticleHelper.ambientIntervalTicks(FishVariant.AZURE));
        assertTrue(VariantParticleHelper.handheldIntervalTicks(FishVariant.STARLIGHT, true)
                < VariantParticleHelper.handheldIntervalTicks(FishVariant.STARLIGHT, false));
    }
}
