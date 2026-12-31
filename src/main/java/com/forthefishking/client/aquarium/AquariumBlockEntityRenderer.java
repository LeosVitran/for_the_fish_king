package com.forthefishking.client.aquarium;

import com.forthefishking.aquarium.AquariumBlockEntity;
import com.forthefishking.aquarium.AquariumFishEntry;
import com.forthefishking.aquarium.AquariumGeometry;
import com.forthefishking.client.render.SpecimenModelRegistry;
import com.forthefishking.client.render.SpecimenMountRenderer;
import com.forthefishking.client.render.TintedMultiBufferSource;
import com.forthefishking.client.render.TrophyEntityRenderer;
import com.forthefishking.config.ModClientConfig;
import com.forthefishking.core.FishVariant;
import com.forthefishking.core.SpecimenData;
import com.forthefishking.data.FishSpec;
import com.forthefishking.data.FishSpecManager;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.model.data.ModelData;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Renders all ornamental live fish swimming inside a multiblock aquarium with true physical
 * metric scaling ({@code 100 cm = 1.0 block}), 17-variant coloration/emissive tinting, LOD fallback,
 * and an expanded render bounding box covering the entire multiblock structure.
 */
public class AquariumBlockEntityRenderer implements BlockEntityRenderer<AquariumBlockEntity> {
    private final ItemRenderer itemRenderer;

    public AquariumBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
        this.itemRenderer = Minecraft.getInstance().getItemRenderer();
    }

    @Override
    public AABB getRenderBoundingBox(AquariumBlockEntity blockEntity) {
        AquariumGeometry.Result geom = blockEntity.getGeometry();
        if (geom != null && geom.valid()) {
            return geom.shellAabb().inflate(1.0);
        }
        return new AABB(blockEntity.getBlockPos()).inflate(1.0);
    }

    @Override
    public int getViewDistance() {
        int lod = 32;
        try {
            lod = ModClientConfig.ENTITY_TROPHY_LOD_DISTANCE.get();
        } catch (IllegalStateException ignored) {
            // Early init fallback
        }
        return Math.max(64, lod + 32);
    }

    @Override
    public void render(
            AquariumBlockEntity blockEntity,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight,
            int packedOverlay
    ) {
        Level level = blockEntity.getLevel();
        if (level == null) {
            return;
        }
        AquariumGeometry.Result geom = blockEntity.getGeometry();
        List<AquariumFishEntry> entries = blockEntity.getFishList();
        if (!geom.valid() || entries.isEmpty()) {
            return;
        }

        Map<UUID, AquariumSwimSimulator.FishSwimState> states = AquariumSwimSimulator.ensureUpdated(level, blockEntity);
        if (states.isEmpty()) {
            return;
        }

        BlockPos origin = blockEntity.getBlockPos();
        Vec3 camPos = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        int lodDist = ModClientConfig.ENTITY_TROPHY_LOD_DISTANCE.get();
        double lodDistSqr = (double) lodDist * (double) lodDist;
        float animTime = (level.getGameTime() % 24000L) + partialTick;
        ModelBlockRenderer blockRenderer = Minecraft.getInstance().getBlockRenderer().getModelRenderer();

        for (AquariumFishEntry entry : entries) {
            AquariumSwimSimulator.FishSwimState state = states.get(entry.entryId());
            if (state == null) {
                continue;
            }

            Vec3 worldPos = state.interpolatedPos(partialTick);
            float yaw = state.interpolatedYaw(partialTick);
            float pitch = state.interpolatedPitch(partialTick);
            float wagAngle = Mth.sin(state.tailPhase + partialTick * 0.25f) * 6.5f;

            SpecimenData data = entry.liveFish().specimen();
            FishSpec spec = FishSpecManager.INSTANCE.resolve(data.sourceItem());
            FishVariant variant = data.variant();

            int fishLight = LevelRenderer.getLightColor(level, BlockPos.containing(worldPos));
            double camDistSqr = worldPos.distanceToSqr(camPos);

            poseStack.pushPose();
            poseStack.translate(
                    worldPos.x - origin.getX(),
                    worldPos.y - origin.getY(),
                    worldPos.z - origin.getZ()
            );

            boolean rendered = false;

            // Tier 1: Pooled 3D living entity with smooth animation (within LOD distance)
            if (camDistSqr <= lodDistSqr) {
                rendered = AquariumEntityPool.tryRender(
                        level, data, spec, entry.phaseSlot(),
                        yaw, pitch, partialTick,
                        poseStack, bufferSource, fishLight
                );
            }

            // Tier 2: Blockbench 3D specimen model + lightweight sinusoidal tail sway
            if (!rendered && spec.model().isPresent()) {
                ResourceLocation modelId = spec.model().get();
                BakedModel baked = SpecimenModelRegistry.getBakedModel(modelId);
                if (baked != null) {
                    renderBakedFishModel(
                            poseStack, blockRenderer, bufferSource, modelId, baked,
                            data, spec, variant, yaw, pitch, wagAngle, animTime, fishLight
                    );
                    rendered = true;
                }
            }

            // Tier 3: Extruded item model fallback + gentle sinusoidal sway
            if (!rendered) {
                renderItemFallback(
                        level, poseStack, bufferSource, data, spec, variant,
                        yaw, pitch, wagAngle, animTime, fishLight, entry.swimSeed()
                );
            }

            poseStack.popPose();
        }
    }

    private static void renderBakedFishModel(
            PoseStack poseStack,
            ModelBlockRenderer blockRenderer,
            MultiBufferSource bufferSource,
            ResourceLocation modelId,
            BakedModel baked,
            SpecimenData data,
            FishSpec spec,
            FishVariant variant,
            float yaw,
            float pitch,
            float wagAngle,
            float animTime,
            int packedLight
    ) {
        TrophyEntityRenderer.MeasuredBounds bounds = SpecimenMountRenderer.getOrMeasureBakedModelBounds(modelId, baked);
        float targetBlocks = FishSpec.computeMetricLengthBlocks(data.lengthCm()) * spec.renderScaleMultiplier();
        float modelSpanX = Math.max(0.20f, bounds.spanX());
        float finalScale = Mth.clamp(targetBlocks / modelSpanX, 0.15f, 5.0f);
        float scaleY = finalScale * variant.heightScale();
        float scaleThick = Math.min(finalScale * variant.thicknessScale(), 2.35f);

        RenderType renderType = RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS);
        MultiBufferSource tinted = TintedMultiBufferSource.wrapIfNeeded(bufferSource, variant, animTime);
        int renderLight = TintedMultiBufferSource.adjustPackedLight(packedLight, variant);

        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(yaw + spec.swimYawOffset() + wagAngle));
        float totalPitch = pitch + spec.swimPitchOffset();
        if (Math.abs(totalPitch) > 0.01f) {
            poseStack.mulPose(Axis.XP.rotationDegrees(totalPitch));
        }
        // Baked wall models lie along +X/-X; rotate 90 deg so head faces -Z swim direction
        poseStack.mulPose(Axis.YP.rotationDegrees(90.0f));
        poseStack.scale(finalScale, scaleY, scaleThick);
        poseStack.translate(-bounds.centerX(), -bounds.centerY(), -bounds.centerZ());

        blockRenderer.renderModel(
                poseStack.last(),
                tinted.getBuffer(renderType),
                null,
                baked,
                1.0f, 1.0f, 1.0f,
                renderLight,
                OverlayTexture.NO_OVERLAY,
                ModelData.EMPTY,
                renderType
        );
        poseStack.popPose();
    }

    private void renderItemFallback(
            Level level,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            SpecimenData data,
            FishSpec spec,
            FishVariant variant,
            float yaw,
            float pitch,
            float wagAngle,
            float animTime,
            int packedLight,
            int seed
    ) {
        ItemStack sourceItem = BuiltInRegistries.ITEM.getOptional(data.sourceItem())
                .map(ItemStack::new)
                .orElse(ItemStack.EMPTY);
        if (sourceItem.isEmpty()) {
            return;
        }
        float targetBlocks = Mth.clamp(
                FishSpec.computeMetricLengthBlocks(data.lengthCm()) * spec.renderScaleMultiplier(),
                0.22f, 4.5f
        );
        MultiBufferSource tinted = TintedMultiBufferSource.wrapIfNeeded(bufferSource, variant, animTime);
        int renderLight = TintedMultiBufferSource.adjustPackedLight(packedLight, variant);

        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(yaw + spec.swimYawOffset() + wagAngle));
        float totalPitch = pitch + spec.swimPitchOffset();
        if (Math.abs(totalPitch) > 0.01f) {
            poseStack.mulPose(Axis.XP.rotationDegrees(totalPitch));
        }
        // Align flat 2D fish item side-on along the swim axis
        poseStack.mulPose(Axis.YP.rotationDegrees(90.0f));
        poseStack.mulPose(Axis.ZP.rotationDegrees(-45.0f));
        poseStack.scale(targetBlocks, targetBlocks * variant.heightScale(), Mth.clamp(0.55f + targetBlocks * 0.2f, 0.55f, 1.35f));

        itemRenderer.renderStatic(
                sourceItem,
                ItemDisplayContext.FIXED,
                renderLight,
                OverlayTexture.NO_OVERLAY,
                poseStack,
                tinted,
                level,
                seed
        );
        poseStack.popPose();
    }
}
