package com.forthefishking.item;

import com.forthefishking.config.ModClientConfig;
import com.forthefishking.config.ModServerConfig;
import com.forthefishking.core.MountMaterial;
import com.forthefishking.data.FishSpec;
import com.forthefishking.data.ModFishSpecies;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SpecimenAndResourcesTest {

    @Test
    void mountMaterialLookupAndDefaultsWork() {
        assertEquals(MountMaterial.OAK, MountMaterial.byName("oak"));
        assertEquals(MountMaterial.OAK, MountMaterial.byName("unknown_material"));
        assertEquals("oak", MountMaterial.OAK.getSerializedName());
    }

    @Test
    void configDefaultsMatchDesignSpecification() {
        assertEquals(8, ModServerConfig.PENDING_CATCH_TIMEOUT_SECONDS.getDefault());
        assertTrue(ModServerConfig.ENABLE_BITE_HINT.getDefault());
        assertTrue(ModServerConfig.BROADCAST_FISH_KING.getDefault());
        assertEquals(0.45, ModServerConfig.ORIGINAL_FISH_REPLACE_CHANCE.getDefault(), 1e-6);
        assertEquals(ModServerConfig.ThirdPartySizePolicy.SKIP_EXISTING,
                ModServerConfig.THIRD_PARTY_SIZE_POLICY.getDefault());

        assertEquals(ModClientConfig.CatchDecisionMode.SMART_PROMPT,
                ModClientConfig.CATCH_DECISION_MODE.getDefault());
        assertTrue(ModClientConfig.ENABLE_INSPECT_HUD.getDefault());
    }

    @Test
    void allPhase1AndPhase2ModelsTexturesSpecsTagsAndRecipesCrossValidate() throws IOException {
        // 1. Validate 4 vanilla fish_specs
        List<String> vanillaSpecs = List.of(
                "data/forthefishking/forthefishking/fish_specs/minecraft/cod.json",
                "data/forthefishking/forthefishking/fish_specs/minecraft/salmon.json",
                "data/forthefishking/forthefishking/fish_specs/minecraft/pufferfish.json",
                "data/forthefishking/forthefishking/fish_specs/minecraft/tropical_fish.json"
        );
        for (String path : vanillaSpecs) {
            validateFishSpecAndModel(path);
        }

        // 2. Validate all 14 Phase 2 original fish: specs, 3D models, 3D PNGs, 16px raw/cooked icons, item models, 4 recipes each
        assertEquals(14, ModFishSpecies.values().length);
        for (ModFishSpecies sp : ModFishSpecies.values()) {
            validateFishSpecAndModel("data/forthefishking/forthefishking/fish_specs/forthefishking/" + sp.id() + ".json");

            assertNotNull(loadClasspathJson("assets/forthefishking/models/item/" + sp.id() + ".json"));
            assertNotNull(loadClasspathJson("assets/forthefishking/models/item/" + sp.cookedId() + ".json"));
            verifyPng("assets/forthefishking/textures/item/" + sp.id() + ".png");
            verifyPng("assets/forthefishking/textures/item/" + sp.cookedId() + ".png");

            assertNotNull(loadClasspathJson("data/forthefishking/recipe/smelting_" + sp.cookedId() + ".json"));
            assertNotNull(loadClasspathJson("data/forthefishking/recipe/smoking_" + sp.cookedId() + ".json"));
            assertNotNull(loadClasspathJson("data/forthefishking/recipe/campfire_" + sp.cookedId() + ".json"));

            JsonObject fdRecipe = loadClasspathJson(
                    "data/forthefishking/recipe/compat/farmersdelight/cutting_" + sp.id() + ".json").getAsJsonObject();
            assertTrue(fdRecipe.has("neoforge:conditions"), "Farmer's Delight recipe must be conditional");
        }

        // 3. Validate 3D oak plaque model & texture
        verifySpecimenModelAndTexture(ResourceLocation.parse(MountMaterial.OAK.modelPath()));

        // 4. Validate tags, loot modifiers, atlas, sounds, lang, mixin config
        List<String> foodTags = List.of(
                "data/minecraft/tags/item/fishes.json",
                "data/c/tags/item/foods/raw_fish.json",
                "data/c/tags/item/foods/cooked_fish.json"
        );
        for (String tagPath : foodTags) {
            String rawJson = loadClasspathJson(tagPath).toString();
            assertFalse(rawJson.contains("fish_specimen"),
                    "fish_specimen MUST NEVER appear in food/fish tag: " + tagPath);
        }

        List<String> otherJson = List.of(
                "data/forthefishking/tags/item/specimen_fish.json",
                "data/forthefishking/tags/item/specimen_blacklist.json",
                "data/forthefishking/recipe/oak_specimen_mount.json",
                "data/neoforge/loot_modifiers/global_loot_modifiers.json",
                "data/forthefishking/loot_modifiers/biome_fish_injection.json",
                "assets/minecraft/atlases/blocks.json",
                "assets/forthefishking/models/item/oak_specimen_mount.json",
                "assets/forthefishking/models/item/fish_specimen.json",
                "assets/forthefishking/sounds.json",
                "assets/forthefishking/lang/zh_cn.json",
                "assets/forthefishking/lang/en_us.json",
                "forthefishking.mixins.json"
        );
        for (String path : otherJson) {
            assertNotNull(loadClasspathJson(path), "Failed to parse " + path);
        }
    }

    private static void validateFishSpecAndModel(String specPath) throws IOException {
        JsonElement parsed = loadClasspathJson(specPath);
        FishSpec spec = FishSpec.CODEC.parse(JsonOps.INSTANCE, parsed).getOrThrow();
        assertTrue(spec.minLengthCm() < spec.avgLengthCm() && spec.avgLengthCm() < spec.maxLengthCm(),
                "Invalid fish length bounds in " + specPath);
        assertTrue(spec.model().isPresent(), "Expected 3D model path in " + specPath);
        verifySpecimenModelAndTexture(spec.model().get());
    }

    private static void verifySpecimenModelAndTexture(ResourceLocation modelId) throws IOException {
        String modelPath = "assets/" + modelId.getNamespace() + "/models/" + modelId.getPath() + ".json";
        JsonObject modelObj = loadClasspathJson(modelPath).getAsJsonObject();

        // Model must either carry its own Blockbench elements OR inherit from a Blockbench template that has elements
        if (!modelObj.has("elements")) {
            assertTrue(modelObj.has("parent"), "Model missing both elements and parent: " + modelPath);
            ResourceLocation parentId = ResourceLocation.parse(modelObj.get("parent").getAsString());
            String parentPath = "assets/" + parentId.getNamespace() + "/models/" + parentId.getPath() + ".json";
            JsonObject parentObj = loadClasspathJson(parentPath).getAsJsonObject();
            assertTrue(parentObj.has("elements") && parentObj.getAsJsonArray("elements").size() > 0,
                    "Parent template missing Blockbench geometry elements: " + parentPath);
        } else {
            assertTrue(modelObj.getAsJsonArray("elements").size() > 0, "Empty elements in " + modelPath);
        }

        assertTrue(modelObj.has("textures"), "Model missing textures block: " + modelPath);
        JsonObject textures = modelObj.getAsJsonObject("textures");
        assertTrue(textures.has("0"), "Model missing texture #0: " + modelPath);
        ResourceLocation texId = ResourceLocation.parse(textures.get("0").getAsString());
        verifyPng("assets/" + texId.getNamespace() + "/textures/" + texId.getPath() + ".png");
    }

    private static void verifyPng(String pngPath) throws IOException {
        try (InputStream png = SpecimenAndResourcesTest.class.getClassLoader().getResourceAsStream(pngPath)) {
            assertNotNull(png, "Missing texture PNG: " + pngPath);
            byte[] header = png.readNBytes(8);
            assertEquals(8, header.length, "Truncated PNG: " + pngPath);
            assertEquals((byte) 0x89, header[0]);
            assertEquals((byte) 0x50, header[1]);
            assertEquals((byte) 0x4E, header[2]);
            assertEquals((byte) 0x47, header[3]);
        }
    }

    private static JsonElement loadClasspathJson(String resourcePath) throws IOException {
        try (InputStream stream = SpecimenAndResourcesTest.class.getClassLoader().getResourceAsStream(resourcePath)) {
            assertNotNull(stream, "Missing classpath resource: " + resourcePath);
            try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                return JsonParser.parseReader(reader);
            }
        }
    }
}
