package com.forthefishking.client.render;

import com.forthefishking.ForTheFishKing;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.ModelEvent;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;

/**
 * Registers all standalone 3D specimen & plaque JSON models under {@code models/specimen/*.json}
 * so NeoForge bakes them into the {@link ModelManager} automatically.
 */
public final class SpecimenModelRegistry {
    public static final ResourceLocation OAK_MOUNT_MODEL = ForTheFishKing.id("specimen/oak_mount");

    private static final List<ResourceLocation> BUILTIN_MODELS = List.of(
            OAK_MOUNT_MODEL,
            ForTheFishKing.id("specimen/cod"),
            ForTheFishKing.id("specimen/salmon"),
            ForTheFishKing.id("specimen/pufferfish"),
            ForTheFishKing.id("specimen/tropical_fish")
    );

    private SpecimenModelRegistry() {}

    public static void onRegisterAdditionalModels(ModelEvent.RegisterAdditional event) {
        for (ResourceLocation id : BUILTIN_MODELS) {
            event.register(ModelResourceLocation.standalone(id));
        }

        // Also auto-discover any additional resource-pack or Phase 2 models placed under models/specimen/*.json
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.getResourceManager() != null) {
            Map<ResourceLocation, ?> found = mc.getResourceManager().listResources(
                    "models/specimen",
                    path -> path.getPath().endsWith(".json")
            );
            for (ResourceLocation resourceId : found.keySet()) {
                String p = resourceId.getPath();
                // Strip leading "models/" and trailing ".json"
                if (p.startsWith("models/") && p.endsWith(".json")) {
                    String modelPath = p.substring("models/".length(), p.length() - ".json".length());
                    ResourceLocation modelId = ResourceLocation.fromNamespaceAndPath(resourceId.getNamespace(), modelPath);
                    event.register(ModelResourceLocation.standalone(modelId));
                }
            }
        }
    }

    @Nullable
    public static BakedModel getBakedModel(ResourceLocation modelId) {
        ModelManager modelManager = Minecraft.getInstance().getModelManager();
        BakedModel baked = modelManager.getModel(ModelResourceLocation.standalone(modelId));
        if (baked == null || baked == modelManager.getMissingModel()) {
            return null;
        }
        return baked;
    }
}
