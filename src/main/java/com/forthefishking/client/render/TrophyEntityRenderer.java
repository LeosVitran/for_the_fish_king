package com.forthefishking.client.render;

import com.forthefishking.ForTheFishKing;
import com.forthefishking.core.FishVariant;
import com.forthefishking.core.SpecimenData;
import com.forthefishking.data.FishSpec;
import com.forthefishking.mixin.EntityTrophyAccessor;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Vector3f;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class TrophyEntityRenderer {
    private static final Map<ResourceLocation, Entity> ENTITY_CACHE = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, MeasuredBounds> BOUNDS_CACHE = new ConcurrentHashMap<>();
    private static final Set<ResourceLocation> FAILED_ENTITIES = ConcurrentHashMap.newKeySet();
    private static Level cachedLevel;

    private TrophyEntityRenderer() {}

    public record MeasuredBounds(
            float minX, float maxX,
            float minY, float maxY,
            float minZ, float maxZ
    ) {
        public float spanX() {
            return maxX - minX;
        }

        public float spanY() {
            return maxY - minY;
        }

        public float spanZ() {
            return maxZ - minZ;
        }

        public float centerX() {
            return (minX + maxX) * 0.5f;
        }

        public float centerY() {
            return (minY + maxY) * 0.5f;
        }

        public float centerZ() {
            return (minZ + maxZ) * 0.5f;
        }

        public float noseToTailLength() {
            return Math.max(0.12f, Math.max(spanZ(), spanX()));
        }

        public float lateralHalfThickness() {
            float thickness = spanZ() >= spanX() ? spanX() : spanZ();
            return Math.max(0.05f, thickness * 0.5f);
        }

        public boolean isValid() {
            float len = noseToTailLength();
            return Float.isFinite(minX) && Float.isFinite(maxX)
                    && Float.isFinite(minY) && Float.isFinite(maxY)
                    && Float.isFinite(minZ) && Float.isFinite(maxZ)
                    && maxX > minX && maxY > minY && maxZ > minZ
                    && len >= 0.08f && len <= 24.0f;
        }

        public static MeasuredBounds fromHitbox(float bbWidth, float bbHeight) {
            float w = Math.max(0.22f, bbWidth);
            float h = Math.max(0.22f, bbHeight);
            return new MeasuredBounds(-w * 0.5f, w * 0.5f, 0.0f, h, -w * 0.5f, w * 0.5f);
        }
    }

    public record RenderedFishExtent(
            float halfHeightBlocks,
            float frontZBlocks,
            float lengthBlocks
    ) {}

    public static void clearCache() {
        ENTITY_CACHE.clear();
        BOUNDS_CACHE.clear();
        FAILED_ENTITIES.clear();
        cachedLevel = null;
    }

    @Nullable
    public static RenderedFishExtent tryRender(
            Level level,
            SpecimenData data,
            FishSpec spec,
            boolean flipped,
            float animTimeTicks,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight
    ) {
        if (level == null || !spec.preferEntityRender()) {
            return null;
        }

        Optional<EntityType<?>> entityTypeOpt = FishEntityResolver.resolve(data.sourceItem(), spec);
        if (entityTypeOpt.isEmpty()) {
            return null;
        }

        EntityType<?> entityType = entityTypeOpt.get();
        ResourceLocation entityId = ForgeRegistries.ENTITY_TYPES.getKey(entityType);
        if (entityId == null || FAILED_ENTITIES.contains(entityId)) {
            return null;
        }

        if (cachedLevel != level) {
            ENTITY_CACHE.clear();
            BOUNDS_CACHE.clear();
            cachedLevel = level;
        }

        Entity dummy = getOrCreateDummy(level, entityId, entityType);
        if (dummy == null) {
            return null;
        }

        EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
        poseStack.pushPose();
        boolean prevShadows = true;
        try {
            freezeEntityPose(dummy);

            MeasuredBounds bounds = getOrMeasureBounds(entityId, dummy, dispatcher);
            FishVariant variant = data.variant();
            float visualLength = bounds.noseToTailLength();
            float finalScale = computeNormalizedScale(data.lengthCm(), visualLength, spec.renderScaleMultiplier());
            float scaleY = finalScale * variant.heightScale();
            float scaleThick = finalScale * variant.thicknessScale();

            float halfThickness = Mth.clamp(bounds.lateralHalfThickness() * scaleThick, 0.04f, 0.45f);
            float fishCenterZ = 0.160f + halfThickness + spec.zOffset();
            poseStack.translate(0.0, spec.yOffset(), fishCenterZ);

            float baseSideYaw = flipped ? 90.0f : -90.0f;
            poseStack.mulPose(Vector3f.YP.rotationDegrees(baseSideYaw + spec.yawOffset()));
            if (spec.pitchOffset() != 0.0f) {
                poseStack.mulPose(Vector3f.XP.rotationDegrees(spec.pitchOffset()));
            }

            poseStack.scale(scaleThick, scaleY, finalScale);
            poseStack.translate(-bounds.centerX(), -bounds.centerY(), -bounds.centerZ());

            MultiBufferSource variantBuffer = TintedMultiBufferSource.wrapIfNeeded(bufferSource, variant, animTimeTicks);
            int renderLight = TintedMultiBufferSource.adjustPackedLight(packedLight, variant);

            dispatcher.setRenderShadow(false);
            dispatcher.render(dummy, 0.0, 0.0, 0.0, 0.0f, 0.0f, poseStack, variantBuffer, renderLight);

            float renderedHalfHeight = Math.max(0.12f, bounds.spanY() * 0.5f * scaleY);
            float renderedLength = visualLength * finalScale;
            return new RenderedFishExtent(renderedHalfHeight, fishCenterZ + halfThickness, renderedLength);
        } catch (Throwable t) {
            FAILED_ENTITIES.add(entityId);
            ENTITY_CACHE.remove(entityId);
            BOUNDS_CACHE.remove(entityId);
            ForTheFishKing.LOGGER.warn("Falling back from 3D entity trophy render for {} due to error: {}",
                    entityId, t.toString());
            return null;
        } finally {
            dispatcher.setRenderShadow(prevShadows);
            poseStack.popPose();
        }
    }

    private static MeasuredBounds getOrMeasureBounds(
            ResourceLocation entityId,
            Entity dummy,
            EntityRenderDispatcher dispatcher
    ) {
        return BOUNDS_CACHE.computeIfAbsent(entityId, id -> probeVisualBounds(dummy, dispatcher));
    }

    private static MeasuredBounds probeVisualBounds(Entity dummy, EntityRenderDispatcher dispatcher) {
        MeasuredBounds fallback = MeasuredBounds.fromHitbox(dummy.getBbWidth(), dummy.getBbHeight());
        try {
            freezeEntityPose(dummy);
            PoseStack probeStack = new PoseStack();
            BoundsMeasuringBufferSource probeBuffer = new BoundsMeasuringBufferSource();
            dispatcher.setRenderShadow(false);
            dispatcher.render(dummy, 0.0, 0.0, 0.0, 0.0f, 0.0f, probeStack, probeBuffer, LightTexture.FULL_BRIGHT);
            MeasuredBounds measured = probeBuffer.toBounds();
            return (measured != null && measured.isValid()) ? measured : fallback;
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static Entity getOrCreateDummy(Level level, ResourceLocation entityId, EntityType<?> entityType) {
        return ENTITY_CACHE.computeIfAbsent(entityId, id -> {
            try {
                Entity created = entityType.create(level);
                if (created != null) {
                    freezeEntityPose(created);
                }
                return created;
            } catch (Throwable t) {
                FAILED_ENTITIES.add(entityId);
                ForTheFishKing.LOGGER.warn("Failed to instantiate trophy dummy entity {}: {}", entityId, t.toString());
                return null;
            }
        });
    }

    private static void freezeEntityPose(Entity entity) {
        ((EntityTrophyAccessor) entity).forthefishking$setWasTouchingWater(true);
        entity.tickCount = 0;
        entity.setYRot(0.0f);
        entity.yRotO = 0.0f;
        entity.setXRot(0.0f);
        entity.xRotO = 0.0f;
        if (entity instanceof LivingEntity living) {
            living.yBodyRot = 0.0f;
            living.yBodyRotO = 0.0f;
            living.yHeadRot = 0.0f;
            living.yHeadRotO = 0.0f;
            living.hurtTime = 0;
            living.deathTime = 0;
        }
    }

    public static float computeNormalizedScale(float actualLengthCm, float visualModelLengthBlocks, float multiplier) {
        float safeModelLength = Math.max(0.12f, visualModelLengthBlocks);
        float safeMult = (multiplier > 0.05f && Float.isFinite(multiplier)) ? multiplier : 1.0f;
        float targetBlocks = FishSpec.computeMetricLengthBlocks(actualLengthCm) * safeMult;
        return Mth.clamp(targetBlocks / safeModelLength, 0.08f, 6.0f);
    }

    public static float computeEntityScale(SpecimenData data, FishSpec spec, float bbWidth, float bbHeight) {
        float entitySpan = Math.max(0.22f, Math.max(bbWidth, bbHeight));
        return computeNormalizedScale(data.lengthCm(), entitySpan, spec.renderScaleMultiplier());
    }

    private static final class BoundsMeasuringBufferSource implements MultiBufferSource {
        private final MeasuringVertexConsumer consumer = new MeasuringVertexConsumer();

        @Override
        public VertexConsumer getBuffer(RenderType renderType) {
            return consumer;
        }

        @Nullable
        MeasuredBounds toBounds() {
            return consumer.toBounds();
        }
    }

    private static final class MeasuringVertexConsumer implements VertexConsumer {
        private float minX = Float.POSITIVE_INFINITY;
        private float maxX = Float.NEGATIVE_INFINITY;
        private float minY = Float.POSITIVE_INFINITY;
        private float maxY = Float.NEGATIVE_INFINITY;
        private float minZ = Float.POSITIVE_INFINITY;
        private float maxZ = Float.NEGATIVE_INFINITY;
        private int count = 0;

        @Override
        public VertexConsumer vertex(double dx, double dy, double dz) {
            float x = (float) dx;
            float y = (float) dy;
            float z = (float) dz;
            if (Float.isFinite(x) && Float.isFinite(y) && Float.isFinite(z)) {
                if (x < minX) minX = x;
                if (x > maxX) maxX = x;
                if (y < minY) minY = y;
                if (y > maxY) maxY = y;
                if (z < minZ) minZ = z;
                if (z > maxZ) maxZ = z;
                count++;
            }
            return this;
        }

        @Override
        public VertexConsumer color(int red, int green, int blue, int alpha) {
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            return this;
        }

        @Override
        public void endVertex() {
        }

        @Override
        public void defaultColor(int red, int green, int blue, int alpha) {
        }

        @Override
        public void unsetDefaultColor() {
        }

        @Nullable
        MeasuredBounds toBounds() {
            if (count < 3) {
                return null;
            }
            return new MeasuredBounds(minX, maxX, minY, maxY, minZ, maxZ);
        }
    }
}
