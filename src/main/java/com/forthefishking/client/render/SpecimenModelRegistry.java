package com.forthefishking.client.render;

import com.forthefishking.ForTheFishKing;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.event.TextureStitchEvent;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;

/**
 * Registers standalone 3D plaque, vanilla fish, and 5 universal template models under {@code models/specimen/*.json}
 * and stitches {@code textures/specimen/*.png} into {@link InventoryMenu#BLOCK_ATLAS} (required in 1.19.2).
 */
public final class SpecimenModelRegistry {
    public static final ResourceLocation OAK_MOUNT_MODEL = ForTheFishKing.id("specimen/oak_mount");
    public static final ResourceLocation GILDED_KING_MOUNT_BASE_MODEL = ForTheFishKing.id("specimen/gilded_king_mount_base");
    public static final ResourceLocation GILDED_KING_CROWN_MODEL = ForTheFishKing.id("specimen/gilded_king_crown");

    private static final List<ResourceLocation> BUILTIN_MODELS = List.of(
            OAK_MOUNT_MODEL,
            ForTheFishKing.id("specimen/spruce_mount"),
            ForTheFishKing.id("specimen/dark_oak_mount"),
            ForTheFishKing.id("specimen/cherry_mount"),
            ForTheFishKing.id("specimen/mangrove_mount"),
            ForTheFishKing.id("specimen/blackstone_mount"),
            ForTheFishKing.id("specimen/oxidized_copper_mount"),
            ForTheFishKing.id("specimen/gilded_king_mount"),
            GILDED_KING_MOUNT_BASE_MODEL,
            GILDED_KING_CROWN_MODEL,
            ForTheFishKing.id("specimen/cod"),
            ForTheFishKing.id("specimen/salmon"),
            ForTheFishKing.id("specimen/pufferfish"),
            ForTheFishKing.id("specimen/tropical_fish"),
            ForTheFishKing.id("specimen/template_streamlined"),
            ForTheFishKing.id("specimen/template_slender"),
            ForTheFishKing.id("specimen/template_deep_bodied"),
            ForTheFishKing.id("specimen/template_bottom_dweller"),
            ForTheFishKing.id("specimen/template_apex_giant")
    );

    private static final List<ResourceLocation> BUILTIN_TEXTURES = List.of(
            ForTheFishKing.id("specimen/oak_mount"),
            ForTheFishKing.id("specimen/spruce_mount"),
            ForTheFishKing.id("specimen/dark_oak_mount"),
            ForTheFishKing.id("specimen/cherry_mount"),
            ForTheFishKing.id("specimen/mangrove_mount"),
            ForTheFishKing.id("specimen/blackstone_mount"),
            ForTheFishKing.id("specimen/oxidized_copper_mount"),
            ForTheFishKing.id("specimen/gilded_king_mount"),
            ForTheFishKing.id("specimen/cod"),
            ForTheFishKing.id("specimen/salmon"),
            ForTheFishKing.id("specimen/pufferfish"),
            ForTheFishKing.id("specimen/tropical_fish"),
            ForTheFishKing.id("specimen/template_streamlined"),
            ForTheFishKing.id("specimen/template_slender"),
            ForTheFishKing.id("specimen/template_deep_bodied"),
            ForTheFishKing.id("specimen/template_bottom_dweller"),
            ForTheFishKing.id("specimen/template_apex_giant")
    );

    private SpecimenModelRegistry() {}

    public static void onRegisterAdditionalModels(ModelEvent.RegisterAdditional event) {
        for (ResourceLocation id : BUILTIN_MODELS) {
            event.register(id);
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.getResourceManager() != null) {
            Map<ResourceLocation, ?> found = mc.getResourceManager().listResources(
                    "models/specimen",
                    path -> path.getPath().endsWith(".json")
            );
            for (ResourceLocation resourceId : found.keySet()) {
                String p = resourceId.getPath();
                if (p.startsWith("models/") && p.endsWith(".json")) {
                    String modelPath = p.substring("models/".length(), p.length() - ".json".length());
                    event.register(new ResourceLocation(resourceId.getNamespace(), modelPath));
                }
            }
        }
    }

    public static void onTextureStitch(TextureStitchEvent.Pre event) {
        if (!InventoryMenu.BLOCK_ATLAS.equals(event.getAtlas().location())) {
            return;
        }
        for (ResourceLocation tex : BUILTIN_TEXTURES) {
            event.addSprite(tex);
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.getResourceManager() != null) {
            Map<ResourceLocation, ?> found = mc.getResourceManager().listResources(
                    "textures/specimen",
                    path -> path.getPath().endsWith(".png")
            );
            for (ResourceLocation resourceId : found.keySet()) {
                String p = resourceId.getPath();
                if (p.startsWith("textures/") && p.endsWith(".png")) {
                    String spritePath = p.substring("textures/".length(), p.length() - ".png".length());
                    event.addSprite(new ResourceLocation(resourceId.getNamespace(), spritePath));
                }
            }
        }
    }

    @Nullable
    public static BakedModel getBakedModel(ResourceLocation modelId) {
        ModelManager modelManager = Minecraft.getInstance().getModelManager();
        BakedModel baked = modelManager.getModel(modelId);
        if (baked == null || baked == modelManager.getMissingModel()) {
            return null;
        }
        return baked;
    }
}
