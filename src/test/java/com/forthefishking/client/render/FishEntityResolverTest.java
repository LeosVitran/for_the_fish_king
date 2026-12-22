package com.forthefishking.client.render;

import com.forthefishking.core.FishTier;
import com.forthefishking.core.SpecimenData;
import com.forthefishking.data.FishSpec;
import com.forthefishking.data.ModTags;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class FishEntityResolverTest {

    @Test
    void candidatePathsNormalizePrefixesAndSuffixesAcrossModConventions() {
        List<String> rawTuna = FishEntityResolver.buildCandidatePaths("raw_tuna");
        assertTrue(rawTuna.contains("raw_tuna"));
        assertTrue(rawTuna.contains("tuna"));
        assertTrue(rawTuna.contains("tuna_fish"));

        List<String> bassFish = FishEntityResolver.buildCandidatePaths("largemouth_bass_fish");
        assertTrue(bassFish.contains("largemouth_bass_fish"));
        assertTrue(bassFish.contains("largemouth_bass"));

        List<String> scientific = FishEntityResolver.buildCandidatePaths("amphiprion_perideraion");
        assertTrue(scientific.contains("amphiprion_perideraion"));
    }

    @Test
    void excludedPathPatternsRejectModdedSpecimensBucketsEggsAndCookedFish() {
        assertTrue(ModTags.hasExcludedPathPattern("amphiprion_perideraion_specimen"));
        assertTrue(ModTags.hasExcludedPathPattern("tiger_shark_trophy"));
        assertTrue(ModTags.hasExcludedPathPattern("blazefish_bucket"));
        assertTrue(ModTags.hasExcludedPathPattern("cod_spawn_egg"));
        assertTrue(ModTags.hasExcludedPathPattern("cooked_spinefish"));
        assertTrue(ModTags.hasExcludedPathPattern("baked_salmon"));
        assertTrue(ModTags.hasExcludedPathPattern("cod_fillet"));

        assertFalse(ModTags.hasExcludedPathPattern("amphiprion_perideraion"));
        assertFalse(ModTags.hasExcludedPathPattern("blazefish"));
        assertFalse(ModTags.hasExcludedPathPattern("spinefish"));
        assertFalse(ModTags.hasExcludedPathPattern("raw_tuna"));
    }

    @Test
    void entityScaleNormalizesTinyAndGiantEntitiesProportionally() {
        FishSpec spec = new FishSpec(10f, 30f, 90f, 0.012, Optional.empty(), 45f);
        SpecimenData small = new SpecimenData(
                ResourceLocation.fromNamespaceAndPath("bettervannilafishes", "amphiprion_perideraion"),
                12.0f, 30.0f, FishTier.COMMON, "Player", 1L,
                ResourceLocation.withDefaultNamespace("warm_ocean"), false
        );
        SpecimenData huge = new SpecimenData(
                ResourceLocation.fromNamespaceAndPath("bettervannilafishes", "galeocerdo_cuvier"),
                320.0f, 310000.0f, FishTier.FISH_KING, "Player", 1L,
                ResourceLocation.withDefaultNamespace("deep_ocean"), true
        );

        float clownScale = TrophyEntityRenderer.computeEntityScale(small, spec, 0.35f, 0.30f);
        float sharkScale = TrophyEntityRenderer.computeEntityScale(huge, spec, 2.0f, 1.2f);

        assertTrue(clownScale >= 0.08f && clownScale <= 6.0f);
        assertTrue(sharkScale >= 0.08f && sharkScale <= 6.0f);
        // Physical rendered size = scale * entitySpan; Tiger Shark must render dramatically larger than Clownfish!
        assertTrue(sharkScale * 2.0f > clownScale * 0.35f * 3.0f,
                "320cm Tiger Shark should render dramatically larger on the wall than a 12cm Clownfish");
    }

    @Test
    void identicalLengthDifferentSpeciesRenderAtExactSamePhysicalSize() {
        // Two completely different species with vastly different native 3D model sizes (0.38 blk vs 2.40 blk)
        // caught at the EXACT same 100 cm length MUST render at the exact same 1.00 block physical length.
        float reefModelSpan = 0.38f;
        float sharkModelSpan = 2.40f;
        float codModelSpan = 0.906f;

        float reefScale100 = TrophyEntityRenderer.computeNormalizedScale(100.0f, reefModelSpan, 1.0f);
        float sharkScale100 = TrophyEntityRenderer.computeNormalizedScale(100.0f, sharkModelSpan, 1.0f);
        float codScale100 = TrophyEntityRenderer.computeNormalizedScale(100.0f, codModelSpan, 1.0f);

        assertEquals(1.0f, reefScale100 * reefModelSpan, 1e-4f, "100cm reef fish must span 1.0 block");
        assertEquals(1.0f, sharkScale100 * sharkModelSpan, 1e-4f, "100cm shark must span 1.0 block");
        assertEquals(1.0f, codScale100 * codModelSpan, 1e-4f, "100cm cod must span 1.0 block");

        // Double the length -> double the rendered wall span
        float sharkScale200 = TrophyEntityRenderer.computeNormalizedScale(200.0f, sharkModelSpan, 1.0f);
        assertEquals(2.0f, sharkScale200 * sharkModelSpan, 1e-4f, "200cm fish must span 2.0 blocks");
    }
}
