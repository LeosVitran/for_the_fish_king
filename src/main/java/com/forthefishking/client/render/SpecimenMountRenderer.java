package com.forthefishking.client.render;

import com.forthefishking.core.SpecimenData;
import com.forthefishking.data.FishSpec;
import com.forthefishking.data.FishSpecManager;
import com.forthefishking.entity.SpecimenMountEntity;
import com.forthefishking.item.FishSpecimenItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.model.data.ModelData;

import java.util.Optional;

/**
 * 3-Level Fallback Renderer for {@link SpecimenMountEntity}:
 * <ul>
 *   <li>Plaque: Renders the Blockbench 3D mount model flush against the wall.</li>
 *   <li>Level 1 / 2 (3D Fish): Renders the dedicated or template Blockbench 3D fish model at true scale.</li>
 *   <li>Level 3 (Universal Fallback): Renders any unknown modded fish via vanilla extruded item model at true scale.</li>
 * </ul>
 */
public class SpecimenMountRenderer extends EntityRenderer<SpecimenMountEntity> {
    private final ItemRenderer itemRenderer;

    public SpecimenMountRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.itemRenderer = context.getItemRenderer();
    }

    @Override
    public boolean shouldRender(SpecimenMountEntity entity, Frustum frustum, double camX, double camY, double camZ) {
        return super.shouldRender(entity, frustum, camX, camY, camZ)
                || frustum.isVisible(entity.getBoundingBoxForCulling());
    }

    @Override
    public void render(
            SpecimenMountEntity entity,
            float entityYaw,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight
    ) {
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);

        Direction facing = entity.getDirection();
        poseStack.pushPose();

        // Align local +Z pointing outward from the supporting wall (entity origin sits at AABB center)
        float yawDeg = switch (facing) {
            case SOUTH -> 0.0f;
            case WEST -> -90.0f;
            case NORTH -> 180.0f;
            case EAST -> 90.0f;
            default -> 0.0f;
        };
        poseStack.mulPose(Axis.YP.rotationDegrees(yawDeg));

        // Entity center sits at half AABB depth in front of the wall; shift back so z=0 is the exact wall face
        double halfDepth = facing.getAxis() == Direction.Axis.Z
                ? entity.getBoundingBox().getZsize() * 0.5
                : entity.getBoundingBox().getXsize() * 0.5;
        poseStack.translate(0.0, 0.0, -halfDepth);

        ModelBlockRenderer blockRenderer = Minecraft.getInstance().getBlockRenderer().getModelRenderer();
        RenderType renderType = RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS);
        VertexConsumer consumer = bufferSource.getBuffer(renderType);

        // 1. Render 3D wall plaque (model z=6..9 -> translate z by -6/16 = -0.375 so back sits flush at wall z=0)
        ResourceLocation plaqueModelId = ResourceLocation.parse(entity.getMountMaterial().modelPath());
        BakedModel plaqueModel = SpecimenModelRegistry.getBakedModel(plaqueModelId);
        if (plaqueModel != null) {
            poseStack.pushPose();
            poseStack.translate(-0.5, -0.5, -0.375);
            blockRenderer.renderModel(
                    poseStack.last(),
                    consumer,
                    null,
                    plaqueModel,
                    1.0f, 1.0f, 1.0f,
                    packedLight,
                    OverlayTexture.NO_OVERLAY,
                    ModelData.EMPTY,
                    renderType
            );
            poseStack.popPose();
        }

        // 2. Render mounted fish specimen (Level 1/2 3D Blockbench model -> Level 3 vanilla item fallback)
        Optional<SpecimenData> dataOpt = entity.getSpecimenData();
        if (dataOpt.isPresent()) {
            SpecimenData data = dataOpt.get();
            FishSpec spec = FishSpecManager.INSTANCE.resolve(data.sourceItem());
            float scale = Math.max(0.25f, spec.computeWallScale(data.lengthCm()));

            BakedModel fish3dModel = spec.model()
                    .map(SpecimenModelRegistry::getBakedModel)
                    .orElse(null);

            if (fish3dModel != null) {
                render3dFishModel(poseStack, blockRenderer, consumer, renderType, fish3dModel, scale, entity.isFlipped(), packedLight);
            } else {
                renderLevel3FallbackItem(entity, poseStack, bufferSource, scale, packedLight);
            }
        }

        poseStack.popPose();
    }

    private static void render3dFishModel(
            PoseStack poseStack,
            ModelBlockRenderer blockRenderer,
            VertexConsumer consumer,
            RenderType renderType,
            BakedModel fishModel,
            float scale,
            boolean flipped,
            int packedLight
    ) {
        poseStack.pushPose();
        // Plaque front bed is at z = 0.156 (2.5px); center fish right onto the plaque front surface
        float depthScale = Mth.clamp(scale, 0.55f, 1.55f);
        poseStack.translate(0.0, 0.0, 0.145 + 0.045 * depthScale);
        if (flipped) {
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0f));
        }
        poseStack.scale(scale, scale, depthScale);
        // Center [0..16] Java block model on (8, 8, 8.5)
        poseStack.translate(-0.5, -0.5, -0.53125);

        blockRenderer.renderModel(
                poseStack.last(),
                consumer,
                null,
                fishModel,
                1.0f, 1.0f, 1.0f,
                packedLight,
                OverlayTexture.NO_OVERLAY,
                ModelData.EMPTY,
                renderType
        );
        poseStack.popPose();
    }

    private void renderLevel3FallbackItem(
            SpecimenMountEntity entity,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            float scale,
            int packedLight
    ) {
        ItemStack sourceFish = FishSpecimenItem.getSourceItemStack(entity.getSpecimenStack());
        if (sourceFish.isEmpty()) {
            return;
        }
        poseStack.pushPose();
        poseStack.translate(0.0, 0.0, 0.165);
        if (entity.isFlipped()) {
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0f));
        }
        // Standard vanilla fish item sprites are drawn diagonally; rotate -45 deg to align horizontally on the plaque
        poseStack.mulPose(Axis.ZP.rotationDegrees(-45.0f));
        poseStack.scale(scale * 0.85f, scale * 0.85f, Mth.clamp(0.6f + scale * 0.25f, 0.6f, 1.4f));
        itemRenderer.renderStatic(
                sourceFish,
                ItemDisplayContext.FIXED,
                packedLight,
                OverlayTexture.NO_OVERLAY,
                poseStack,
                bufferSource,
                entity.level(),
                entity.getId()
        );
        poseStack.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(SpecimenMountEntity entity) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}
