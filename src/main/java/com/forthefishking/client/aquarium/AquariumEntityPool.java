package com.forthefishking.client.aquarium;

import com.forthefishking.ForTheFishKing;
import com.forthefishking.client.render.FishEntityResolver;
import com.forthefishking.client.render.TintedMultiBufferSource;
import com.forthefishking.client.render.TrophyEntityRenderer;
import com.forthefishking.core.FishVariant;
import com.forthefishking.core.SpecimenData;
import com.forthefishking.data.FishSpec;
import com.forthefishking.mixin.EntityTrophyAccessor;
import com.forthefishking.mixin.client.EntityRenderDispatcherAccessor;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 4-slot per-species client dummy entity pool ({@code (fishItemId, phaseSlot 0..3)})
 * exclusively for live swimming aquarium fish.
 * <p>
 * Completely isolated from {@link TrophyEntityRenderer}'s frozen wall-mount cache:
 * keeps {@code wasTouchingWater = true}, NEVER calls {@code freezeEntityPose},
 * and advances each pooled dummy's {@code tickCount} smoothly at most once per client tick
 * so GeckoLib & vanilla swimming animations stay fluid even with 4+ identical fish in one tank.
 */
public final class AquariumEntityPool {
    private static final int PHASE_SLOTS = 4;

    private record PoolKey(ResourceLocation fishItemId, int phaseSlot) {}

    private static final class PooledDummy {
        final Entity entity;
        final ResourceLocation entityTypeId;
        long lastAdvancedGameTime = Long.MIN_VALUE;

        PooledDummy(Entity entity, ResourceLocation entityTypeId, int phaseSlot) {
            this.entity = entity;
            this.entityTypeId = entityTypeId;
            // Offset each slot's animation clock so identical fish swim naturally out of phase
            this.entity.tickCount = phaseSlot * 17;
        }
    }

    private static final Map<PoolKey, PooledDummy> POOL = new ConcurrentHashMap<>();
    private static final Set<ResourceLocation> FAILED_SPECIES = ConcurrentHashMap.newKeySet();
    private static Level cachedLevel;

    private AquariumEntityPool() {}

    public static void clearCache() {
        POOL.clear();
        FAILED_SPECIES.clear();
        cachedLevel = null;
    }

    /**
     * Attempts to render a live swimming fish using its pooled 3D living-entity model.
     *
     * @return {@code true} if rendered via 3D entity; {@code false} to fall back to baked model / item renderer
     */
    public static boolean tryRender(
            Level level,
            SpecimenData data,
            FishSpec spec,
            int phaseSlot,
            float yawDeg,
            float pitchDeg,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight
    ) {
        if (level == null || !spec.preferEntityRender()) {
            return false;
        }
        ResourceLocation sourceItem = data.sourceItem();
        if (sourceItem == null || FAILED_SPECIES.contains(sourceItem)) {
            return false;
        }

        if (cachedLevel != level) {
            POOL.clear();
            cachedLevel = level;
        }

        Optional<EntityType<?>> entityTypeOpt = FishEntityResolver.resolve(sourceItem, spec);
        if (entityTypeOpt.isEmpty()) {
            return false;
        }

        EntityType<?> entityType = entityTypeOpt.get();
        ResourceLocation entityTypeId = BuiltInRegistries.ENTITY_TYPE.getKey(entityType);
        if (entityTypeId == null) {
            return false;
        }

        int slot = Math.floorMod(phaseSlot, PHASE_SLOTS);
        PoolKey key = new PoolKey(sourceItem, slot);
        PooledDummy pooled = POOL.computeIfAbsent(key, k -> createDummy(level, sourceItem, entityTypeId, entityType, slot));
        if (pooled == null) {
            return false;
        }

        Entity dummy = pooled.entity;
        EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
        boolean prevShadows = ((EntityRenderDispatcherAccessor) dispatcher).forthefishking$shouldRenderShadow();
        poseStack.pushPose();
        try {
            advanceSwimmingState(pooled, level.getGameTime());

            TrophyEntityRenderer.MeasuredBounds bounds =
                    TrophyEntityRenderer.getOrMeasureBounds(entityTypeId, dummy, dispatcher);
            FishVariant variant = data.variant();
            float visualLength = bounds.noseToTailLength();
            float finalScale = TrophyEntityRenderer.computeNormalizedScale(
                    data.lengthCm(), visualLength, spec.renderScaleMultiplier()
            );
            float scaleY = finalScale * variant.heightScale();
            float scaleThick = finalScale * variant.thicknessScale();

            // Orient fish along its live 3D velocity vector (local -Z = head) + optional spec swim offsets
            poseStack.mulPose(Axis.YP.rotationDegrees(yawDeg + spec.swimYawOffset()));
            float totalPitch = pitchDeg + spec.swimPitchOffset();
            if (Math.abs(totalPitch) > 0.01f) {
                poseStack.mulPose(Axis.XP.rotationDegrees(totalPitch));
            }

            // Preserve exact metric nose-to-tail length while applying Plump/Slender morphs on thickness/height
            poseStack.scale(scaleThick, scaleY, finalScale);

            // Center visual mesh on swimming origin
            poseStack.translate(-bounds.centerX(), -bounds.centerY(), -bounds.centerZ());

            float animTime = (level.getGameTime() % 24000L) + partialTick;
            MultiBufferSource variantBuffer = TintedMultiBufferSource.wrapIfNeeded(bufferSource, variant, animTime);
            int renderLight = TintedMultiBufferSource.adjustPackedLight(packedLight, variant);

            dispatcher.setRenderShadow(false);
            dispatcher.render(dummy, 0.0, 0.0, 0.0, 0.0f, partialTick, poseStack, variantBuffer, renderLight);
            return true;
        } catch (Throwable t) {
            FAILED_SPECIES.add(sourceItem);
            POOL.remove(key);
            ForTheFishKing.LOGGER.warn("Falling back from 3D aquarium entity render for {} due to error: {}",
                    sourceItem, t.toString());
            return false;
        } finally {
            dispatcher.setRenderShadow(prevShadows);
            poseStack.popPose();
        }
    }

    private static PooledDummy createDummy(
            Level level,
            ResourceLocation sourceItem,
            ResourceLocation entityTypeId,
            EntityType<?> entityType,
            int phaseSlot
    ) {
        try {
            Entity created = entityType.create(level);
            if (created == null) {
                return null;
            }
            prepareLiveSwimmingFlags(created);
            return new PooledDummy(created, entityTypeId, phaseSlot);
        } catch (Throwable t) {
            FAILED_SPECIES.add(sourceItem);
            ForTheFishKing.LOGGER.warn("Failed to instantiate aquarium dummy entity {}: {}", entityTypeId, t.toString());
            return null;
        }
    }

    private static void advanceSwimmingState(PooledDummy pooled, long currentGameTime) {
        Entity entity = pooled.entity;
        prepareLiveSwimmingFlags(entity);
        if (pooled.lastAdvancedGameTime != currentGameTime) {
            entity.tickCount++;
            pooled.lastAdvancedGameTime = currentGameTime;
        }
    }

    /**
     * Marks the dummy as submerged in water and neutralizes its internal rotations so the BER PoseStack
     * controls swimming yaw/pitch cleanly, while intentionally NOT resetting {@code tickCount} or freezing animations.
     */
    private static void prepareLiveSwimmingFlags(Entity entity) {
        ((EntityTrophyAccessor) entity).forthefishking$setWasTouchingWater(true);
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
}
