package com.forthefishking.item;

import com.forthefishking.config.ModClientConfig;
import com.forthefishking.config.ModServerConfig;
import com.forthefishking.core.MountMaterial;
import com.forthefishking.data.FishSpec;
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
        assertEquals(ModServerConfig.ThirdPartySizePolicy.SKIP_EXISTING,
                ModServerConfig.THIRD_PARTY_SIZE_POLICY.getDefault());

        assertEquals(ModClientConfig.CatchDecisionMode.SMART_PROMPT,
                ModClientConfig.CATCH_DECISION_MODE.getDefault());
        assertTrue(ModClientConfig.ENABLE_INSPECT_HUD.getDefault());
    }

    @Test
    void allModelsTexturesVanillaSpecsAndCrossModCompatPacksCrossValidate() throws IOException {
        List<String> specsToCheck = List.of(
                "data/forthefishking/forthefishking/fish_specs/minecraft/cod.json",
                "data/forthefishking/forthefishking/fish_specs/minecraft/salmon.json",
                "data/forthefishking/forthefishking/fish_specs/minecraft/pufferfish.json",
                "data/forthefishking/forthefishking/fish_specs/minecraft/tropical_fish.json",
                "data/forthefishking/forthefishking/fish_specs/bettervannilafishes/amphiprion_perideraion.json",
                "data/forthefishking/forthefishking/fish_specs/bettervannilafishes/galeocerdo_cuvier.json",
                "data/forthefishking/forthefishking/fish_specs/bettervannilafishes/gadus_morhua.json",
                "data/forthefishking/forthefishking/fish_specs/netherdepthsupgrade/blazefish.json",
                "data/forthefishking/forthefishking/fish_specs/netherdepthsupgrade/wither_bonefish.json",
                "data/forthefishking/forthefishking/fish_specs/aquamirae/spinefish.json",
                "data/forthefishking/forthefishking/fish_specs/aquaculture/arapaima.json",
                "data/forthefishking/forthefishking/fish_specs/aquaculture/tuna.json",
                "data/forthefishking/forthefishking/fish_specs/hybrid-aquatic/oarfish.json",
                "data/forthefishking/forthefishking/fish_specs/tide/sailfish.json",
                "data/forthefishking/forthefishking/fish_specs/fishofthieves/stormfish.json"
        );
        for (String path : specsToCheck) {
            validateFishSpecAndModel(path);
        }

        for (MountMaterial mat : MountMaterial.values()) {
            verifySpecimenModelAndTexture(mat.modelLocation());
            JsonObject itemModel = loadClasspathJson("assets/forthefishking/models/item/" + mat.itemId() + ".json")
                    .getAsJsonObject();
            assertEquals("front", itemModel.get("gui_light").getAsString());
            float guiYaw = itemModel.getAsJsonObject("display")
                    .getAsJsonObject("gui").getAsJsonArray("rotation").get(1).getAsFloat();
            assertTrue(Math.abs(guiYaw) <= 45.0f);
            JsonObject recipe = loadClasspathJson("data/forthefishking/recipes/" + mat.itemId() + ".json").getAsJsonObject();
            assertTrue(recipe.getAsJsonObject("result").has("item"), "1.19.2 recipe must use result.item: " + mat.itemId());
        }

        List<ResourceLocation> core3dModels = List.of(
                new ResourceLocation("forthefishking", "specimen/gilded_king_mount_base"),
                new ResourceLocation("forthefishking", "specimen/gilded_king_crown"),
                new ResourceLocation("forthefishking", "specimen/template_streamlined"),
                new ResourceLocation("forthefishking", "specimen/template_slender"),
                new ResourceLocation("forthefishking", "specimen/template_deep_bodied"),
                new ResourceLocation("forthefishking", "specimen/template_bottom_dweller"),
                new ResourceLocation("forthefishking", "specimen/template_apex_giant")
        );
        for (ResourceLocation modelId : core3dModels) {
            verifySpecimenModelAndTexture(modelId);
        }

        for (String itemId : List.of("fishing_journal", "trophy_bait", "fish_king_bait", "specimen_case")) {
            assertNotNull(loadClasspathJson("assets/forthefishking/models/item/" + itemId + ".json"));
            verifyPng("assets/forthefishking/textures/item/" + itemId + ".png");
            JsonObject recipe = loadClasspathJson("data/forthefishking/recipes/" + itemId + ".json").getAsJsonObject();
            assertTrue(recipe.getAsJsonObject("result").has("item"), "1.19.2 recipe must use result.item: " + itemId);
        }

        List<String> otherJson = List.of(
                "data/forthefishking/tags/items/specimen_fish.json",
                "data/forthefishking/tags/items/specimen_blacklist.json",
                "data/forthefishking/recipes/oak_specimen_mount.json",
                "assets/forthefishking/models/item/oak_specimen_mount.json",
                "assets/forthefishking/models/item/fish_specimen.json",
                "assets/forthefishking/sounds.json",
                "assets/forthefishking/lang/zh_cn.json",
                "assets/forthefishking/lang/en_us.json",
                "forthefishking.mixins.json",
                "pack.mcmeta"
        );
        for (String path : otherJson) {
            assertNotNull(loadClasspathJson(path), "Failed to parse " + path);
        }
        verifyPng("logo.png");
    }

    private static void validateFishSpecAndModel(String specPath) throws IOException {
        JsonElement parsed = loadClasspathJson(specPath);
        FishSpec spec = FishSpec.CODEC.parse(JsonOps.INSTANCE, parsed)
                .getOrThrow(false, msg -> { throw new AssertionError(msg); });
        assertTrue(spec.minLengthCm() < spec.avgLengthCm() && spec.avgLengthCm() < spec.maxLengthCm());
        if (spec.model().isPresent()) {
            verifySpecimenModelAndTexture(spec.model().get());
        }
    }

    private static void verifySpecimenModelAndTexture(ResourceLocation modelId) throws IOException {
        String modelPath = "assets/" + modelId.getNamespace() + "/models/" + modelId.getPath() + ".json";
        JsonObject modelObj = loadClasspathJson(modelPath).getAsJsonObject();

        if (!modelObj.has("elements")) {
            assertTrue(modelObj.has("parent"));
            ResourceLocation parentId = new ResourceLocation(modelObj.get("parent").getAsString());
            String parentPath = "assets/" + parentId.getNamespace() + "/models/" + parentId.getPath() + ".json";
            JsonObject parentObj = loadClasspathJson(parentPath).getAsJsonObject();
            assertTrue(parentObj.has("elements") && parentObj.getAsJsonArray("elements").size() > 0);
        } else {
            assertTrue(modelObj.getAsJsonArray("elements").size() > 0);
        }

        assertTrue(modelObj.has("textures"));
        JsonObject textures = modelObj.getAsJsonObject("textures");
        assertTrue(textures.has("0"));
        ResourceLocation texId = new ResourceLocation(textures.get("0").getAsString());
        verifyPng("assets/" + texId.getNamespace() + "/textures/" + texId.getPath() + ".png");
    }

    private static void verifyPng(String pngPath) throws IOException {
        try (InputStream png = SpecimenAndResourcesTest.class.getClassLoader().getResourceAsStream(pngPath)) {
            assertNotNull(png, "Missing PNG: " + pngPath);
            byte[] header = png.readNBytes(8);
            assertEquals(8, header.length);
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
