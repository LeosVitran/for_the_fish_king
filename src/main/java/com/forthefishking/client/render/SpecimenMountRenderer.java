package com.forthefishking.client.render;

import com.forthefishking.core.SpecimenData;
import com.forthefishking.data.FishSpec;
import com.forthefishking.data.FishSpecManager;
import com.forthefishking.entity.SpecimenMountBounds;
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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.model.data.ModelData;

import java.util.Optional;

/**
 * 4-Level Universal Trophy Renderer for {@link SpecimenMountEntity}:
 * <ol>
 *   <li><b>Level 1 (Universal 3D Living Entity)</b>: Renders the actual 3D entity model of any fish mod
 *       (including GeckoLib rigs like BetterVannilaFishes, Nether Depths Upgrade, Hybrid Aquatic, Tide, etc.).</li>
 *   <li><b>Level 2 (Dedicated / Template Blockbench 3D Model)</b>: Renders standalone 3D JSON fish models
 *       or our 5 universal fish templates for entity-less fishing mods (e.g. Aquaculture 2).</li>
 *   <li><b>Level 3 (External 3D Display Item)</b>: Optional 3D display item override in {@link FishSpec#displayItem()}.</li>
 *   <li><b>Level 4 (2D Extruded Item Fallback)</b>: Crash-proof fallback for completely unknown items.</li>
 * </ol>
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

        // Align local +Z pointing outward from the supporting wall (entity origin sits at constant AABB center)
        float yawDeg = switch (facing) {
            case SOUTH -> 0.0f;
            case WEST -> -90.0f;
            case NORTH -> 180.0f;
            case EAST -> 90.0f;
            default -> 0.0f;
        };
        poseStack.mulPose(Axis.YP.rotationDegrees(yawDeg));

        // Shift back by half constant WALL_DEPTH so z=0 is the exact supporting wall surface on all 4 directions
        poseStack.translate(0.0, 0.0, -SpecimenMountBounds.WALL_DEPTH * 0.5);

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

        // 2. Render mounted fish via the 4-level universal pipeline
        Optional<SpecimenData> dataOpt = entity.getSpecimenData();
        if (dataOpt.isPresent()) {
            SpecimenData data = dataOpt.get();
            FishSpec spec = FishSpecManager.INSTANCE.resolve(data.sourceItem());
            float scale = Math.max(0.25f, spec.computeWallScale(data.lengthCm()) * spec.renderScaleMultiplier());

            // Level 1: Universal 3D Living Entity rendering (GeckoLib + Vanilla + Modded entities)
            boolean rendered = TrophyEntityRenderer.tryRender(
                    entity.level(), data, spec, entity.isFlipped(), poseStack, bufferSource, packedLight
            );

            // Level 2: Dedicated or template Blockbench 3D JSON model
            if (!rendered && spec.model().isPresent()) {
                BakedModel fish3dModel = SpecimenModelRegistry.getBakedModel(spec.model().get());
                if (fish3dModel != null) {
                    render3dFishModel(poseStack, blockRenderer, consumer, renderType, fish3dModel, spec, scale, entity.isFlipped(), packedLight);
                    rendered = true;
                }
            }

            // Level 3: External 3D display item override
            if (!rendered && spec.displayItem().isPresent()) {
                Optional<ItemStack> displayStackOpt = BuiltInRegistries.ITEM.getOptional(spec.displayItem().get())
                        .map(ItemStack::new);
                if (displayStackOpt.isPresent() && !displayStackOpt.get().isEmpty()) {
                    renderDisplayItem(entity, displayStackOpt.get(), poseStack, bufferSource, spec, scale, packedLight, false);
                    rendered = true;
                }
            }

            // Level 4: Universal 2D extruded item fallback
            if (!rendered) {
                ItemStack sourceFish = FishSpecimenItem.getSourceItemStack(entity.getSpecimenStack());
                if (!sourceFish.isEmpty()) {
                    renderDisplayItem(entity, sourceFish, poseStack, bufferSource, spec, scale, packedLight, true);
                }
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
            FishSpec spec,
            float scale,
            boolean flipped,
            int packedLight
    ) {
        poseStack.pushPose();
        float depthScale = Mth.clamp(scale, 0.55f, 1.55f);
        poseStack.translate(0.0, spec.yOffset(), 0.145 + 0.045 * depthScale + spec.zOffset());
        if (flipped) {
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0f));
        }
        if (spec.yawOffset() != 0.0f) {
            poseStack.mulPose(Axis.YP.rotationDegrees(spec.yawOffset()));
        }
        if (spec.pitchOffset() != 0.0f) {
            poseStack.mulPose(Axis.XP.rotationDegrees(spec.pitchOffset()));
        }
        poseStack.scale(scale, scale, depthScale);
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

    private void renderDisplayItem(
            SpecimenMountEntity entity,
            ItemStack itemStack,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            FishSpec spec,
            float scale,
            int packedLight,
            boolean rotateDiagonalSprite
    ) {
        poseStack.pushPose();
        poseStack.translate(0.0, spec.yOffset(), 0.165 + spec.zOffset());
        if (entity.isFlipped()) {
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0f));
        }
        if (spec.yawOffset() != 0.0f) {
            poseStack.mulPose(Axis.YP.rotationDegrees(spec.yawOffset()));
        }
        if (rotateDiagonalSprite) {
            poseStack.mulPose(Axis.ZP.rotationDegrees(-45.0f));
        }
        poseStack.scale(scale * 0.85f, scale * 0.85f, Mth.clamp(0.6f + scale * 0.25f, 0.6f, 1.4f));
        itemRenderer.renderStatic(
                itemStack,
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
