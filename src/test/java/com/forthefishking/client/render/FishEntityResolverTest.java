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

        assertTrue(clownScale >= 0.22f && clownScale <= 4.5f);
        assertTrue(sharkScale >= 0.22f && sharkScale <= 4.5f);
        // Physical rendered size = scale * entitySpan; Tiger Shark must render dramatically larger than Clownfish!
        assertTrue(sharkScale * 2.0f > clownScale * 0.35f * 3.0f,
                "320cm Tiger Shark should render dramatically larger on the wall than a 12cm Clownfish");
    }
}
