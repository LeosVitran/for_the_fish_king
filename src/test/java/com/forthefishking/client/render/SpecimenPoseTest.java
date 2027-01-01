package com.forthefishking.client.render;

import com.forthefishking.core.FishTier;
import com.forthefishking.core.SpecimenData;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpecimenPoseTest {
    private static SpecimenData fish(float cm, FishTier tier) {
        return new SpecimenData(ResourceLocation.withDefaultNamespace("salmon"), cm, 800, tier,
                "angler", 1, ResourceLocation.withDefaultNamespace("river"), false);
    }

    @Test
    void commonFishSwitchGripAtSeventyFiveCentimeters() {
        assertFalse(SpecimenPose.usesBothArms(fish(74.9f, FishTier.COMMON), true));
        assertTrue(SpecimenPose.usesBothArms(fish(75.0f, FishTier.COMMON), true));
    }

    @Test
    void largeTierCanUseBothArmsEvenForShortSpecies() {
        assertTrue(SpecimenPose.usesBothArms(fish(30, FishTier.LARGE), true));
        assertTrue(SpecimenPose.usesBothArms(fish(30, FishTier.FISH_KING), true));
    }

    @Test
    void occupiedSupportArmAlwaysLeavesASingleHandedGrip() {
        assertFalse(SpecimenPose.usesBothArms(fish(100, FishTier.COMMON), false));
        assertFalse(SpecimenPose.usesBothArms(fish(300, FishTier.GIANT), false));
    }
}
