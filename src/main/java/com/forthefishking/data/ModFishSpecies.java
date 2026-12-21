package com.forthefishking.data;

import com.forthefishking.ForTheFishKing;
import net.minecraft.resources.ResourceLocation;

/**
 * The 14 curated Phase 2 original fish species spanning freshwater, swamp/jungle,
 * ocean/deep sea, cold/cave, and Nether habitats.
 */
public enum ModFishSpecies {
    // Freshwater (Rivers / Plains / Forests)
    LARGEMOUTH_BASS("largemouth_bass", "template_streamlined", Habitat.FRESHWATER, 22f, 46f, 98f, 0.0135, 46f, 2, 0.1f, 6, 0.6f, false),
    RAINBOW_TROUT("rainbow_trout", "template_streamlined", Habitat.FRESHWATER, 20f, 48f, 105f, 0.0115, 48f, 2, 0.1f, 6, 0.6f, true),
    GIANT_KOI("giant_koi", "template_streamlined", Habitat.FRESHWATER, 28f, 65f, 135f, 0.0145, 62f, 2, 0.1f, 6, 0.6f, false),
    RIVER_EEL("river_eel", "template_slender", Habitat.FRESHWATER, 35f, 80f, 165f, 0.0024, 80f, 2, 0.1f, 6, 0.6f, false),
    GIANT_CATFISH("giant_catfish", "template_bottom_dweller", Habitat.FRESHWATER, 45f, 115f, 245f, 0.0110, 95f, 3, 0.15f, 7, 0.7f, false),

    // Swamp / Jungle
    NORTHERN_PIKE("northern_pike", "template_slender", Habitat.SWAMP, 35f, 82f, 155f, 0.0068, 78f, 2, 0.1f, 6, 0.6f, false),
    ARAPAIMA("arapaima", "template_apex_giant", Habitat.JUNGLE, 75f, 165f, 320f, 0.0092, 110f, 3, 0.2f, 8, 0.8f, true),

    // Ocean / Deep Sea
    BLUEFIN_TUNA("bluefin_tuna", "template_apex_giant", Habitat.OCEAN, 80f, 185f, 340f, 0.0145, 120f, 3, 0.2f, 8, 0.8f, true),
    HAIRTAIL("hairtail", "template_slender", Habitat.OCEAN, 45f, 105f, 210f, 0.0018, 95f, 2, 0.1f, 6, 0.6f, false),
    DEEPSEA_ANGLERFISH("deepsea_anglerfish", "template_bottom_dweller", Habitat.DEEP_OCEAN, 18f, 42f, 95f, 0.0220, 42f, 2, 0.1f, 5, 0.5f, false),

    // Cold / Cave
    ARCTIC_CHAR("arctic_char", "template_streamlined", Habitat.COLD, 22f, 52f, 112f, 0.0112, 52f, 2, 0.1f, 6, 0.65f, true),
    GLOWING_CAVE_BLINDFISH("glowing_cave_blindfish", "template_deep_bodied", Habitat.CAVE, 10f, 24f, 54f, 0.0155, 26f, 2, 0.1f, 5, 0.5f, false),

    // Nether (Easter-egg progression)
    MAGMA_BONEFISH("magma_bonefish", "template_slender", Habitat.NETHER, 30f, 72f, 155f, 0.0085, 70f, 2, 0.1f, 6, 0.65f, false),
    OBSIDIAN_SCALEFISH("obsidian_scalefish", "template_deep_bodied", Habitat.NETHER, 25f, 60f, 138f, 0.0195, 58f, 2, 0.15f, 7, 0.7f, false);

    public enum Habitat {
        FRESHWATER,
        SWAMP,
        JUNGLE,
        OCEAN,
        DEEP_OCEAN,
        COLD,
        CAVE,
        NETHER
    }

    private final String id;
    private final String templateName;
    private final Habitat habitat;
    private final float minLengthCm;
    private final float avgLengthCm;
    private final float maxLengthCm;
    private final double densityK;
    private final float baseModelLengthCm;
    private final int rawNutrition;
    private final float rawSaturation;
    private final int cookedNutrition;
    private final float cookedSaturation;
    private final boolean salmonFlesh;

    ModFishSpecies(
            String id,
            String templateName,
            Habitat habitat,
            float minLengthCm,
            float avgLengthCm,
            float maxLengthCm,
            double densityK,
            float baseModelLengthCm,
            int rawNutrition,
            float rawSaturation,
            int cookedNutrition,
            float cookedSaturation,
            boolean salmonFlesh
    ) {
        this.id = id;
        this.templateName = templateName;
        this.habitat = habitat;
        this.minLengthCm = minLengthCm;
        this.avgLengthCm = avgLengthCm;
        this.maxLengthCm = maxLengthCm;
        this.densityK = densityK;
        this.baseModelLengthCm = baseModelLengthCm;
        this.rawNutrition = rawNutrition;
        this.rawSaturation = rawSaturation;
        this.cookedNutrition = cookedNutrition;
        this.cookedSaturation = cookedSaturation;
        this.salmonFlesh = salmonFlesh;
    }

    public String id() {
        return id;
    }

    public String cookedId() {
        return "cooked_" + id;
    }

    public ResourceLocation rawItemLocation() {
        return ForTheFishKing.id(id);
    }

    public ResourceLocation cookedItemLocation() {
        return ForTheFishKing.id(cookedId());
    }

    public String templateName() {
        return templateName;
    }

    public Habitat habitat() {
        return habitat;
    }

    public float minLengthCm() {
        return minLengthCm;
    }

    public float avgLengthCm() {
        return avgLengthCm;
    }

    public float maxLengthCm() {
        return maxLengthCm;
    }

    public double densityK() {
        return densityK;
    }

    public float baseModelLengthCm() {
        return baseModelLengthCm;
    }

    public int rawNutrition() {
        return rawNutrition;
    }

    public float rawSaturation() {
        return rawSaturation;
    }

    public int cookedNutrition() {
        return cookedNutrition;
    }

    public float cookedSaturation() {
        return cookedSaturation;
    }

    public boolean isSalmonFlesh() {
        return salmonFlesh;
    }

    public boolean isEmissiveAccent() {
        return this == DEEPSEA_ANGLERFISH || this == GLOWING_CAVE_BLINDFISH || this == MAGMA_BONEFISH;
    }
}
