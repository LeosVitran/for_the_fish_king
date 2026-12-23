package com.forthefishking.client.render;

import com.forthefishking.config.ModClientConfig;
import com.forthefishking.core.FishVariant;
import com.forthefishking.core.MountMaterial;
import com.forthefishking.core.SpecimenData;
import com.forthefishking.data.FishSpec;
import com.forthefishking.data.FishSpecManager;
import com.forthefishking.entity.SpecimenMountBounds;
import com.forthefishking.entity.SpecimenMountEntity;
import com.forthefishking.item.FishSpecimenItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Vector3f;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class SpecimenMountRenderer extends EntityRenderer<SpecimenMountEntity> {
    private static final Map<ResourceLocation, TrophyEntityRenderer.MeasuredBounds> BAKED_MODEL_BOUNDS =
            new ConcurrentHashMap<>();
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

        float yawDeg = switch (facing) {
            case SOUTH -> 0.0f;
            case WEST -> -90.0f;
            case NORTH -> 180.0f;
            case EAST -> 90.0f;
            default -> 0.0f;
        };
        poseStack.mulPose(Vector3f.YP.rotationDegrees(yawDeg));
        poseStack.translate(0.0, 0.0, -SpecimenMountBounds.WALL_DEPTH * 0.5);

        ModelBlockRenderer blockRenderer = Minecraft.getInstance().getBlockRenderer().getModelRenderer();
        RenderType renderType = RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS);
        VertexConsumer consumer = bufferSource.getBuffer(renderType);

        Optional<SpecimenData> dataOpt = entity.getSpecimenData();
        MountMaterial material = entity.getMountMaterial();
        boolean useDynamicCrown = material.isPrestigious() && dataOpt.isPresent();

        ResourceLocation plaqueModelId = useDynamicCrown
                ? SpecimenModelRegistry.GILDED_KING_MOUNT_BASE_MODEL
                : material.modelLocation();
        BakedModel plaqueModel = SpecimenModelRegistry.getBakedModel(plaqueModelId);
        if (plaqueModel == null && useDynamicCrown) {
            plaqueModel = SpecimenModelRegistry.getBakedModel(material.modelLocation());
        }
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

        TrophyEntityRenderer.RenderedFishExtent fishExtent = null;
        FishSpec resolvedSpec = null;
        float animTime = entity.tickCount + partialTick;
        if (dataOpt.isPresent()) {
            SpecimenData data = dataOpt.get();
            FishVariant variant = data.variant();
            FishSpec spec = FishSpecManager.INSTANCE.resolve(data.sourceItem());
            resolvedSpec = spec;
            float targetBlocks = FishSpec.computeMetricLengthBlocks(data.lengthCm()) * spec.renderScaleMultiplier();

            int lodDist = ModClientConfig.ENTITY_TROPHY_LOD_DISTANCE.get();
            double distSqr = this.entityRenderDispatcher.distanceToSqr(entity);
            if (distSqr <= (double) lodDist * (double) lodDist) {
                fishExtent = TrophyEntityRenderer.tryRender(
                        entity.level, data, spec, entity.isFlipped(), animTime, poseStack, bufferSource, packedLight
                );
            }

            if (fishExtent == null && spec.model().isPresent()) {
                ResourceLocation fishModelId = spec.model().get();
                BakedModel fish3dModel = SpecimenModelRegistry.getBakedModel(fishModelId);
                if (fish3dModel != null) {
                    MultiBufferSource variantBuffer = TintedMultiBufferSource.wrapIfNeeded(bufferSource, variant, animTime);
                    int fishLight = TintedMultiBufferSource.adjustPackedLight(packedLight, variant);
                    fishExtent = render3dFishModel(
                            poseStack, blockRenderer, variantBuffer.getBuffer(renderType), renderType,
                            fishModelId, fish3dModel, spec, variant, targetBlocks, entity.isFlipped(), fishLight
                    );
                }
            }

            if (fishExtent == null && spec.displayItem().isPresent()) {
                Item displayItem = ForgeRegistries.ITEMS.getValue(spec.displayItem().get());
                if (displayItem != null) {
                    ItemStack displayStack = new ItemStack(displayItem);
                    if (!displayStack.isEmpty()) {
                        MultiBufferSource variantBuffer = TintedMultiBufferSource.wrapIfNeeded(bufferSource, variant, animTime);
                        int fishLight = TintedMultiBufferSource.adjustPackedLight(packedLight, variant);
                        fishExtent = renderDisplayItem(entity, displayStack, poseStack, variantBuffer, spec, variant, targetBlocks, fishLight, false);
                    }
                }
            }

            if (fishExtent == null) {
                ItemStack sourceFish = FishSpecimenItem.getSourceItemStack(entity.getSpecimenStack());
                if (!sourceFish.isEmpty()) {
                    MultiBufferSource variantBuffer = TintedMultiBufferSource.wrapIfNeeded(bufferSource, variant, animTime);
                    int fishLight = TintedMultiBufferSource.adjustPackedLight(packedLight, variant);
                    fishExtent = renderDisplayItem(entity, sourceFish, poseStack, variantBuffer, spec, variant, targetBlocks, fishLight, true);
                }
            }
        }

        if (useDynamicCrown && fishExtent != null) {
            BakedModel crownModel = SpecimenModelRegistry.getBakedModel(SpecimenModelRegistry.GILDED_KING_CROWN_MODEL);
            if (crownModel != null) {
                boolean isFishKing = dataOpt.get().tier().isFishKing();
                float yOffset = resolvedSpec != null ? resolvedSpec.yOffset() : 0.0f;
                float crownBaseY = Math.max(0.24f, fishExtent.halfHeightBlocks() + yOffset + 0.045f);
                float crownZ = Mth.clamp(fishExtent.frontZBlocks() * 0.60f, 0.12f, 0.40f);
                float crownScale = Mth.clamp(0.95f + fishExtent.lengthBlocks() * 0.16f, 1.0f, 1.50f);
                float royalHover = isFishKing
                        ? Mth.sin((entity.tickCount + partialTick) * 0.085f) * 0.028f
                        : 0.0f;

                poseStack.pushPose();
                poseStack.translate(0.0, crownBaseY + royalHover, crownZ);
                poseStack.scale(crownScale, crownScale, crownScale);
                poseStack.translate(-0.5, 0.0, -0.5);
                VertexConsumer crownConsumer = bufferSource.getBuffer(renderType);
                blockRenderer.renderModel(
                        poseStack.last(),
                        crownConsumer,
                        null,
                        crownModel,
                        1.0f, 1.0f, 1.0f,
                        packedLight,
                        OverlayTexture.NO_OVERLAY,
                        ModelData.EMPTY,
                        renderType
                );
                poseStack.popPose();
            }
        }

        poseStack.popPose();
    }

    private static TrophyEntityRenderer.RenderedFishExtent render3dFishModel(
            PoseStack poseStack,
            ModelBlockRenderer blockRenderer,
            VertexConsumer consumer,
            RenderType renderType,
            ResourceLocation modelId,
            BakedModel fishModel,
            FishSpec spec,
            FishVariant variant,
            float targetBlocks,
            boolean flipped,
            int packedLight
    ) {
        TrophyEntityRenderer.MeasuredBounds bounds = BAKED_MODEL_BOUNDS.computeIfAbsent(
                modelId, id -> measureBakedModelBounds(fishModel)
        );
        float modelSpanX = Math.max(0.20f, bounds.spanX());
        float finalScale = Mth.clamp(targetBlocks / modelSpanX, 0.15f, 5.5f);
        float scaleY = finalScale * variant.heightScale();
        float depthScale = Math.min(finalScale * variant.thicknessScale(), 2.35f);
        float halfThickness = Math.max(0.04f, bounds.spanZ() * 0.5f * depthScale);
        float fishCenterZ = 0.160f + halfThickness + spec.zOffset();

        poseStack.pushPose();
        poseStack.translate(0.0, spec.yOffset(), fishCenterZ);
        if (flipped) {
            poseStack.mulPose(Vector3f.YP.rotationDegrees(180.0f));
        }
        if (spec.yawOffset() != 0.0f) {
            poseStack.mulPose(Vector3f.YP.rotationDegrees(spec.yawOffset()));
        }
        if (spec.pitchOffset() != 0.0f) {
            poseStack.mulPose(Vector3f.XP.rotationDegrees(spec.pitchOffset()));
        }
        poseStack.scale(finalScale, scaleY, depthScale);
        poseStack.translate(-bounds.centerX(), -bounds.centerY(), -bounds.centerZ());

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

        float halfHeight = Math.max(0.12f, bounds.spanY() * 0.5f * scaleY);
        return new TrophyEntityRenderer.RenderedFishExtent(halfHeight, fishCenterZ + halfThickness, modelSpanX * finalScale);
    }

    private TrophyEntityRenderer.RenderedFishExtent renderDisplayItem(
            SpecimenMountEntity entity,
            ItemStack itemStack,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            FishSpec spec,
            FishVariant variant,
            float targetBlocks,
            int packedLight,
            boolean rotateDiagonalSprite
    ) {
        float scale = Mth.clamp(targetBlocks, 0.22f, 4.50f);
        float scaleY = scale * variant.heightScale();
        float fishZ = 0.175f + spec.zOffset();
        poseStack.pushPose();
        poseStack.translate(0.0, spec.yOffset(), fishZ);
        if (entity.isFlipped()) {
            poseStack.mulPose(Vector3f.YP.rotationDegrees(180.0f));
        }
        if (spec.yawOffset() != 0.0f) {
            poseStack.mulPose(Vector3f.YP.rotationDegrees(spec.yawOffset()));
        }
        if (rotateDiagonalSprite) {
            poseStack.mulPose(Vector3f.ZP.rotationDegrees(-45.0f));
        }
        poseStack.scale(scale, scaleY, Mth.clamp(0.6f + scale * 0.25f, 0.6f, 1.5f));
        itemRenderer.renderStatic(
                itemStack,
                ItemTransforms.TransformType.FIXED,
                packedLight,
                OverlayTexture.NO_OVERLAY,
                poseStack,
                bufferSource,
                entity.getId()
        );
        poseStack.popPose();
        return new TrophyEntityRenderer.RenderedFishExtent(scaleY * 0.34f, fishZ + 0.05f, scale);
    }

    private static TrophyEntityRenderer.MeasuredBounds measureBakedModelBounds(BakedModel model) {
        float minX = Float.POSITIVE_INFINITY, maxX = Float.NEGATIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
        float minZ = Float.POSITIVE_INFINITY, maxZ = Float.NEGATIVE_INFINITY;
        RandomSource rng = RandomSource.create(42L);
        int count = 0;

        Direction[] faces = new Direction[Direction.values().length + 1];
        faces[0] = null;
        System.arraycopy(Direction.values(), 0, faces, 1, Direction.values().length);

        for (Direction face : faces) {
            List<BakedQuad> quads = model.getQuads(null, face, rng, ModelData.EMPTY, null);
            for (BakedQuad quad : quads) {
                int[] verts = quad.getVertices();
                int stride = verts.length / 4;
                if (stride < 3) {
                    continue;
                }
                for (int i = 0; i < 4; i++) {
                    float x = Float.intBitsToFloat(verts[i * stride]);
                    float y = Float.intBitsToFloat(verts[i * stride + 1]);
                    float z = Float.intBitsToFloat(verts[i * stride + 2]);
                    if (Float.isFinite(x) && Float.isFinite(y) && Float.isFinite(z)) {
                        if (x < minX) minX = x;
                        if (x > maxX) maxX = x;
                        if (y < minY) minY = y;
                        if (y > maxY) maxY = y;
                        if (z < minZ) minZ = z;
                        if (z > maxZ) maxZ = z;
                        count++;
                    }
                }
            }
        }
        if (count >= 3 && maxX > minX && maxY > minY && maxZ > minZ) {
            return new TrophyEntityRenderer.MeasuredBounds(minX, maxX, minY, maxY, minZ, maxZ);
        }
        return new TrophyEntityRenderer.MeasuredBounds(0.05f, 0.95f, 0.25f, 0.75f, 0.35f, 0.65f);
    }

    @Override
    public ResourceLocation getTextureLocation(SpecimenMountEntity entity) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}
