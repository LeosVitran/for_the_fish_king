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
        assertTrue(ModServerConfig.ENABLE_LIVE_CAPTURE.getDefault());
        assertTrue(ModServerConfig.ALLOW_WATER_BUCKET_LIVE_CAPTURE.getDefault());
        assertEquals(400, ModServerConfig.MAX_AQUARIUM_VOLUME.getDefault());
        assertEquals(11, ModServerConfig.MAX_AQUARIUM_SIDE.getDefault());
        assertEquals(24, ModServerConfig.MAX_FISH_PER_AQUARIUM.getDefault());

        assertEquals(ModClientConfig.CatchDecisionMode.SMART_PROMPT,
                ModClientConfig.CATCH_DECISION_MODE.getDefault());
        assertFalse(ModClientConfig.AUTO_KEEP_LIVE_NATURAL_VARIANTS.getDefault());
        assertFalse(ModClientConfig.AUTO_KEEP_LIVE_FANTASY_VARIANTS.getDefault());
        assertTrue(ModClientConfig.ENABLE_INSPECT_HUD.getDefault());
        assertTrue(ModClientConfig.ENABLE_BAIT_STATUS_HUD.getDefault());
    }

    @Test
    void allModelsTexturesVanillaSpecsAndCrossModCompatPacksCrossValidate() throws IOException {
        // 1. Validate 4 vanilla fish_specs + sample specs across all 7 supported cross-mod ecosystems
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

        // 2. Validate ALL 8 mount plaque 3D models & textures + front-facing item displays + 5 universal templates
        for (MountMaterial mat : MountMaterial.values()) {
            verifySpecimenModelAndTexture(ResourceLocation.parse(mat.modelPath()));
            JsonObject itemModel = loadClasspathJson("assets/forthefishking/models/item/" + mat.itemId() + ".json")
                    .getAsJsonObject();
            assertEquals("front", itemModel.get("gui_light").getAsString(),
                    "Mount item must be front-lit in GUI: " + mat.itemId());
            float guiYaw = itemModel.getAsJsonObject("display")
                    .getAsJsonObject("gui").getAsJsonArray("rotation").get(1).getAsFloat();
            assertTrue(Math.abs(guiYaw) <= 45.0f,
                    "Mount item GUI must face front (+Z), not back (180 deg): " + mat.itemId() + " yaw=" + guiYaw);
            assertNotNull(loadClasspathJson("data/forthefishking/recipe/" + mat.itemId() + ".json"));
        }

        List<ResourceLocation> core3dModels = List.of(
                ResourceLocation.fromNamespaceAndPath("forthefishking", "specimen/gilded_king_mount_base"),
                ResourceLocation.fromNamespaceAndPath("forthefishking", "specimen/gilded_king_crown"),
                ResourceLocation.fromNamespaceAndPath("forthefishking", "specimen/template_streamlined"),
                ResourceLocation.fromNamespaceAndPath("forthefishking", "specimen/template_slender"),
                ResourceLocation.fromNamespaceAndPath("forthefishking", "specimen/template_deep_bodied"),
                ResourceLocation.fromNamespaceAndPath("forthefishking", "specimen/template_bottom_dweller"),
                ResourceLocation.fromNamespaceAndPath("forthefishking", "specimen/template_apex_giant")
        );
        for (ResourceLocation modelId : core3dModels) {
            verifySpecimenModelAndTexture(modelId);
        }

        // Validate Phase 3 progression items (journal, baits, specimen case) icons, models & recipes
        for (String itemId : List.of("fishing_journal", "trophy_bait", "fish_king_bait", "specimen_case", "empty_live_fish_bag")) {
            assertNotNull(loadClasspathJson("assets/forthefishking/models/item/" + itemId + ".json"));
            verifyPng("assets/forthefishking/textures/item/" + itemId + ".png");
            assertNotNull(loadClasspathJson("data/forthefishking/recipe/" + itemId + ".json"));
        }

        // Validate v1.1 Aquarium Controller block assets, textures, loot table, tag & recipes
        verifyPng("assets/forthefishking/textures/block/aquarium_controller_front.png");
        verifyPng("assets/forthefishking/textures/block/aquarium_controller_side.png");
        verifyPng("assets/forthefishking/textures/block/aquarium_controller_top.png");

        // 3. Validate core resources
        List<String> otherJson = List.of(
                "data/forthefishking/tags/item/specimen_fish.json",
                "data/forthefishking/tags/item/specimen_blacklist.json",
                "data/forthefishking/tags/item/aquarium_fish_food.json",
                "data/minecraft/tags/block/mineable/pickaxe.json",
                "data/forthefishking/loot_table/blocks/aquarium_controller.json",
                "data/forthefishking/recipe/aquarium_controller.json",
                "data/forthefishking/recipe/live_fish_to_specimen.json",
                "data/forthefishking/recipe/oak_specimen_mount.json",
                "assets/minecraft/atlases/blocks.json",
                "assets/forthefishking/blockstates/aquarium_controller.json",
                "assets/forthefishking/models/block/aquarium_controller.json",
                "assets/forthefishking/models/item/aquarium_controller.json",
                "assets/forthefishking/models/item/live_fish_bag.json",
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
        if (spec.model().isPresent()) {
            verifySpecimenModelAndTexture(spec.model().get());
        }
    }

    private static void verifySpecimenModelAndTexture(ResourceLocation modelId) throws IOException {
        String modelPath = "assets/" + modelId.getNamespace() + "/models/" + modelId.getPath() + ".json";
        JsonObject modelObj = loadClasspathJson(modelPath).getAsJsonObject();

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

    @Test
    void bothLanguagesHaveMatchingKeysAndArgumentCounts() throws IOException {
        var english = loadClasspathJson("assets/forthefishking/lang/en_us.json").getAsJsonObject();
        var chinese = loadClasspathJson("assets/forthefishking/lang/zh_cn.json").getAsJsonObject();
        assertEquals(english.keySet(), chinese.keySet());
        var placeholder = java.util.regex.Pattern.compile("%(?:[0-9]+[$])?s");
        for (String key : english.keySet()) {
            assertEquals(placeholder.matcher(english.get(key).getAsString()).results().count(),
                    placeholder.matcher(chinese.get(key).getAsString()).results().count(), key);
        }
    }
}
