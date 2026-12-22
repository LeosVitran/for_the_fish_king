package com.forthefishking.client.render;

import com.forthefishking.core.FishVariant;
import com.forthefishking.core.SpecimenData;
import com.forthefishking.item.FishSpecimenItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.client.model.data.ModelData;

import java.util.Optional;

/**
 * Custom BEWLR for {@code forthefishking:fish_specimen}.
 * Automatically borrows the real source fish item icon (vanilla or any modded fish)
 * and mounts it in front of a wooden trophy backing plaque so specimens are instantly recognizable.
 */
public class SpecimenItemRenderer extends BlockEntityWithoutLevelRenderer {
    private static final ItemStack FALLBACK_FISH = new ItemStack(Items.COD);

    public SpecimenItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(
            ItemStack stack,
            ItemDisplayContext displayContext,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight,
            int packedOverlay
    ) {
        Minecraft mc = Minecraft.getInstance();
        ItemRenderer itemRenderer = mc.getItemRenderer();
        ModelBlockRenderer blockRenderer = mc.getBlockRenderer().getModelRenderer();

        poseStack.pushPose();
        // BEWLR receives pose centered at [0..1] cube corner; move to center (0.5, 0.5, 0.5)
        poseStack.translate(0.5, 0.5, 0.5);

        // 1. Render miniature oak plaque backing behind the fish icon
        BakedModel plaqueModel = SpecimenModelRegistry.getBakedModel(SpecimenModelRegistry.OAK_MOUNT_MODEL);
        if (plaqueModel != null) {
            RenderType renderType = RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS);
            VertexConsumer consumer = bufferSource.getBuffer(renderType);

            poseStack.pushPose();
            poseStack.translate(0.0, 0.0, -0.06);
            poseStack.scale(0.95f, 0.95f, 0.85f);
            poseStack.translate(-0.5, -0.5, -0.46875);
            blockRenderer.renderModel(
                    poseStack.last(),
                    consumer,
                    null,
                    plaqueModel,
                    1.0f, 1.0f, 1.0f,
                    packedLight,
                    packedOverlay,
                    ModelData.EMPTY,
                    renderType
            );
            poseStack.popPose();
        }

        // 2. Render the actual source fish item neatly framed in front of the plaque
        ItemStack sourceFish = FishSpecimenItem.getSourceItemStack(stack);
        if (sourceFish.isEmpty()) {
            sourceFish = FALLBACK_FISH;
        }

        // Slight visual size hint in inventory for Fish Kings + apply specimen's color/morph tint directly to the icon!
        Optional<SpecimenData> dataOpt = FishSpecimenItem.getSpecimenData(stack);
        FishVariant variant = dataOpt.map(SpecimenData::variant).orElse(FishVariant.NORMAL);
        float fishScale = dataOpt.map(d -> d.tier().isFishKing() ? 0.84f : 0.76f).orElse(0.76f);
        float animTime = mc.level != null ? (mc.level.getGameTime() % 24000L) : 0.0f;
        MultiBufferSource fishBuffer = TintedMultiBufferSource.wrapIfNeeded(bufferSource, variant, animTime);
        int fishLight = TintedMultiBufferSource.adjustPackedLight(packedLight, variant);

        poseStack.pushPose();
        poseStack.translate(0.0, 0.01, 0.06);
        poseStack.scale(fishScale, fishScale * variant.heightScale(), 0.85f);
        itemRenderer.renderStatic(
                sourceFish,
                ItemDisplayContext.FIXED,
                fishLight,
                OverlayTexture.NO_OVERLAY,
                poseStack,
                fishBuffer,
                mc.level,
                0
        );
        poseStack.popPose();

        poseStack.popPose();
    }
}
