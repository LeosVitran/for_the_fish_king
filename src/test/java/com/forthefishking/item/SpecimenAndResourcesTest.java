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
    void allPhase1ResourceJsonFilesModelsAndTexturesCrossValidate() throws IOException {
        List<String> fishSpecs = List.of(
                "data/forthefishking/forthefishking/fish_specs/minecraft/cod.json",
                "data/forthefishking/forthefishking/fish_specs/minecraft/salmon.json",
                "data/forthefishking/forthefishking/fish_specs/minecraft/pufferfish.json",
                "data/forthefishking/forthefishking/fish_specs/minecraft/tropical_fish.json"
        );
        for (String path : fishSpecs) {
            JsonElement parsed = loadClasspathJson(path);
            FishSpec spec = FishSpec.CODEC.parse(JsonOps.INSTANCE, parsed).getOrThrow();
            assertTrue(spec.minLengthCm() < spec.avgLengthCm() && spec.avgLengthCm() < spec.maxLengthCm(),
                    "Invalid fish length bounds in " + path);
            assertTrue(spec.model().isPresent(), "Expected 3D model path in " + path);
            verifySpecimenModelAndTexture(spec.model().get());
        }

        // Verify 3D oak plaque model & texture too
        verifySpecimenModelAndTexture(ResourceLocation.parse(MountMaterial.OAK.modelPath()));

        List<String> otherJson = List.of(
                "data/forthefishking/tags/item/specimen_fish.json",
                "data/forthefishking/tags/item/specimen_blacklist.json",
                "data/forthefishking/recipe/oak_specimen_mount.json",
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

    private static void verifySpecimenModelAndTexture(ResourceLocation modelId) throws IOException {
        String modelPath = "assets/" + modelId.getNamespace() + "/models/" + modelId.getPath() + ".json";
        JsonObject modelObj = loadClasspathJson(modelPath).getAsJsonObject();
        assertTrue(modelObj.has("elements") && modelObj.getAsJsonArray("elements").size() > 0,
                "Model missing geometry elements: " + modelPath);
        assertTrue(modelObj.has("textures"), "Model missing textures block: " + modelPath);

        JsonObject textures = modelObj.getAsJsonObject("textures");
        assertTrue(textures.has("0"), "Model missing texture #0: " + modelPath);
        ResourceLocation texId = ResourceLocation.parse(textures.get("0").getAsString());
        String pngPath = "assets/" + texId.getNamespace() + "/textures/" + texId.getPath() + ".png";

        try (InputStream png = SpecimenAndResourcesTest.class.getClassLoader().getResourceAsStream(pngPath)) {
            assertNotNull(png, "Missing texture PNG referenced by " + modelPath + ": " + pngPath);
            byte[] header = png.readNBytes(8);
            assertEquals(8, header.length, "Truncated PNG: " + pngPath);
            // Standard PNG magic signature: 89 50 4E 47 0D 0A 1A 0A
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
