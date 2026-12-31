package com.forthefishking.client.render;

import com.forthefishking.ForTheFishKing;
import com.forthefishking.core.FishVariant;
import com.forthefishking.core.SpecimenData;
import com.forthefishking.data.FishSpec;
import com.forthefishking.mixin.EntityTrophyAccessor;
import com.forthefishking.mixin.client.EntityRenderDispatcherAccessor;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Universal 3D Living-Entity Trophy Renderer.
 * <p>
 * Instantiates and caches a lightweight frozen client-side dummy {@link Entity} for any vanilla or modded
 * fish (including GeckoLib rigs such as BetterVannilaFishes, Hybrid Aquatic, Nether Depths Upgrade,
 * Aquamirae, Naturalist, Tide, etc.), probes its true 3D rendered mesh bounds once per species,
 * normalizes its visual nose-to-tail length to the unified metric scale ({@code 100 cm = 1.0 block}),
 * and renders it dead-centered in side-profile mounted flush against the wall plaque.
 */
public final class TrophyEntityRenderer {
    private static final Map<ResourceLocation, Entity> ENTITY_CACHE = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, MeasuredBounds> BOUNDS_CACHE = new ConcurrentHashMap<>();
    private static final Set<ResourceLocation> FAILED_ENTITIES = ConcurrentHashMap.newKeySet();
    private static Level cachedLevel;

    private TrophyEntityRenderer() {}

    /**
     * Exact entity-space visual bounding box measured from actual rendered vertices.
     */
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

        /**
         * Visual nose-to-tail length along the fish's horizontal major axis.
         */
        public float noseToTailLength() {
            return Math.max(0.12f, Math.max(spanZ(), spanX()));
        }

        /**
         * Half thickness perpendicular to the wall once the fish is turned into side profile.
         */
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

    /**
     * Rendered footprint in plaque-local space (+Z outward from wall, +Y upward from plaque center),
     * used to position dynamic crown ornaments cleanly above even giant Fish Kings.
     */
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

    /**
     * Attempts to render the fish specimen using its real 3D living entity model.
     *
     * @return rendered extent if drawn via 3D entity; {@code null} to fall through to Level 2/3/4
     */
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
        ResourceLocation entityId = BuiltInRegistries.ENTITY_TYPE.getKey(entityType);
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
        boolean prevShadows = ((EntityRenderDispatcherAccessor) dispatcher).forthefishking$shouldRenderShadow();
        poseStack.pushPose();
        try {
            freezeEntityPose(dummy);

            MeasuredBounds bounds = getOrMeasureBounds(entityId, dummy, dispatcher);
            FishVariant variant = data.variant();
            float visualLength = bounds.noseToTailLength();
            float finalScale = computeNormalizedScale(data.lengthCm(), visualLength, spec.renderScaleMultiplier());
            float scaleY = finalScale * variant.heightScale();
            float scaleThick = finalScale * variant.thicknessScale();

            // Position fish side-flank flush in front of the plaque bed (z = 0.156) using measured thickness
            float halfThickness = Mth.clamp(bounds.lateralHalfThickness() * scaleThick, 0.04f, 0.45f);
            float fishCenterZ = 0.160f + halfThickness + spec.zOffset();
            poseStack.translate(0.0, spec.yOffset(), fishCenterZ);

            // Align entity's forward (+Z) axis parallel to the wall so its full side profile faces outward (+Z)
            float baseSideYaw = flipped ? 90.0f : -90.0f;
            poseStack.mulPose(Axis.YP.rotationDegrees(baseSideYaw + spec.yawOffset()));
            if (spec.pitchOffset() != 0.0f) {
                poseStack.mulPose(Axis.XP.rotationDegrees(spec.pitchOffset()));
            }

            // Preserve exact metric nose-to-tail length along Z while applying subtle Plump/Slender body morphs on X/Y
            poseStack.scale(scaleThick, scaleY, finalScale);

            // Shift by exact measured visual center so even off-pivot modded fish center dead-on the plaque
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

    /**
     * Renders the fish centered dead-on at {@code (0, 0, 0)} normalized to the requested visual nose-to-tail
     * length in blocks ({@code targetLengthBlocks}) for true-scale 3D first-person and third-person holding/showcasing.
     *
     * @return {@code true} if rendered via the 3D living entity model, {@code false} to fall back to Level 2/3/4
     */
    public static boolean tryRenderForHandheld(
            Level level,
            SpecimenData data,
            FishSpec spec,
            float targetLengthBlocks,
            boolean flipped,
            float animTimeTicks,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight
    ) {
        if (level == null || !spec.preferEntityRender()) {
            return false;
        }
        Optional<EntityType<?>> entityTypeOpt = FishEntityResolver.resolve(data.sourceItem(), spec);
        if (entityTypeOpt.isEmpty()) {
            return false;
        }
        EntityType<?> entityType = entityTypeOpt.get();
        ResourceLocation entityId = BuiltInRegistries.ENTITY_TYPE.getKey(entityType);
        if (entityId == null || FAILED_ENTITIES.contains(entityId)) {
            return false;
        }
        if (cachedLevel != level) {
            ENTITY_CACHE.clear();
            BOUNDS_CACHE.clear();
            cachedLevel = level;
        }
        Entity dummy = getOrCreateDummy(level, entityId, entityType);
        if (dummy == null) {
            return false;
        }

        EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
        boolean prevShadows = ((EntityRenderDispatcherAccessor) dispatcher).forthefishking$shouldRenderShadow();
        poseStack.pushPose();
        try {
            freezeEntityPose(dummy);
            MeasuredBounds bounds = getOrMeasureBounds(entityId, dummy, dispatcher);
            FishVariant variant = data.variant();

            float visualLength = Math.max(0.12f, bounds.noseToTailLength());
            float uniformScale = Mth.clamp(targetLengthBlocks / visualLength, 0.08f, 6.0f);
            float scaleY = uniformScale * variant.heightScale();
            float scaleThick = uniformScale * variant.thicknessScale();

            float baseSideYaw = flipped ? 90.0f : -90.0f;
            poseStack.mulPose(Axis.YP.rotationDegrees(baseSideYaw + spec.yawOffset()));
            if (spec.pitchOffset() != 0.0f) {
                poseStack.mulPose(Axis.XP.rotationDegrees(spec.pitchOffset()));
            }
            poseStack.scale(scaleThick, scaleY, uniformScale);
            poseStack.translate(-bounds.centerX(), -bounds.centerY(), -bounds.centerZ());

            MultiBufferSource variantBuffer = TintedMultiBufferSource.wrapIfNeeded(bufferSource, variant, animTimeTicks);
            int renderLight = TintedMultiBufferSource.adjustPackedLight(packedLight, variant);

            dispatcher.setRenderShadow(false);
            dispatcher.render(dummy, 0.0, 0.0, 0.0, 0.0f, 0.0f, poseStack, variantBuffer, renderLight);
            return true;
        } catch (Throwable t) {
            FAILED_ENTITIES.add(entityId);
            ENTITY_CACHE.remove(entityId);
            BOUNDS_CACHE.remove(entityId);
            return false;
        } finally {
            dispatcher.setRenderShadow(prevShadows);
            poseStack.popPose();
        }
    }

    public static MeasuredBounds getOrMeasureBounds(
            ResourceLocation entityId,
            Entity dummy,
            EntityRenderDispatcher dispatcher
    ) {
        return BOUNDS_CACHE.computeIfAbsent(entityId, id -> probeVisualBounds(dummy, dispatcher));
    }

    /**
     * Runs a single zero-GPU dry render into a lightweight vertex-bounds collector to measure the entity's
     * true 3D visual nose-to-tail length, height, thickness, and center — works identically for Vanilla and GeckoLib.
     */
    private static MeasuredBounds probeVisualBounds(Entity dummy, EntityRenderDispatcher dispatcher) {
        boolean prevShadows = ((EntityRenderDispatcherAccessor) dispatcher).forthefishking$shouldRenderShadow();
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
        } finally {
            dispatcher.setRenderShadow(prevShadows);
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

    /**
     * Pure unified metric scale normalization (unit-testable):
     * guarantees that ANY two fish of the same caught length (e.g. 100 cm) render at the exact same
     * physical nose-to-tail length on the wall ({@code 100 cm = 1.0 block}), regardless of species or native model size.
     */
    public static float computeNormalizedScale(float actualLengthCm, float visualModelLengthBlocks, float multiplier) {
        float safeModelLength = Math.max(0.12f, visualModelLengthBlocks);
        float safeMult = (multiplier > 0.05f && Float.isFinite(multiplier)) ? multiplier : 1.0f;
        float targetBlocks = FishSpec.computeMetricLengthBlocks(actualLengthCm) * safeMult;
        return Mth.clamp(targetBlocks / safeModelLength, 0.08f, 6.0f);
    }

    /**
     * Compatibility helper for hitbox-based scale tests.
     */
    public static float computeEntityScale(SpecimenData data, FishSpec spec, float bbWidth, float bbHeight) {
        float entitySpan = Math.max(0.22f, Math.max(bbWidth, bbHeight));
        return computeNormalizedScale(data.lengthCm(), entitySpan, spec.renderScaleMultiplier());
    }

    /**
     * Lightweight {@link MultiBufferSource} that records vertex coordinates without uploading to the GPU.
     */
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
