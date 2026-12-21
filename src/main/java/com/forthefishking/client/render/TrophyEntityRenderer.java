package com.forthefishking.client.render;

import com.forthefishking.ForTheFishKing;
import com.forthefishking.core.SpecimenData;
import com.forthefishking.data.FishSpec;
import com.forthefishking.data.FishSpecManager;
import com.forthefishking.mixin.EntityTrophyAccessor;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Universal 3D Living-Entity Trophy Renderer.
 * Instantiates and caches a lightweight frozen client-side dummy {@link Entity} for any vanilla or modded
 * fish (including GeckoLib entities such as BetterVannilaFishes, Hybrid Aquatic, Nether Depths Upgrade,
 * Aquamirae, Naturalist, Tide, etc.), normalizes its scale from its real bounding box to the caught length,
 * and renders it cleanly in side-profile mounted on the wall plaque.
 */
public final class TrophyEntityRenderer {
    private static final Map<ResourceLocation, Entity> ENTITY_CACHE = new ConcurrentHashMap<>();
    private static final Set<ResourceLocation> FAILED_ENTITIES = ConcurrentHashMap.newKeySet();
    private static Level cachedLevel;

    private TrophyEntityRenderer() {}

    public static void clearCache() {
        ENTITY_CACHE.clear();
        FAILED_ENTITIES.clear();
        cachedLevel = null;
    }

    /**
     * Attempts to render the fish specimen using its real 3D living entity model.
     *
     * @return {@code true} if rendered via 3D entity; {@code false} to fall through to Level 2/3/4
     */
    public static boolean tryRender(
            Level level,
            SpecimenData data,
            FishSpec spec,
            boolean flipped,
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
            cachedLevel = level;
        }

        Entity dummy = getOrCreateDummy(level, entityId, entityType);
        if (dummy == null) {
            return false;
        }

        EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
        poseStack.pushPose();
        boolean prevShadows = true;
        try {
            freezeEntityPose(dummy);

            float bbWidth = Math.max(0.22f, dummy.getBbWidth());
            float bbHeight = Math.max(0.22f, dummy.getBbHeight());
            float finalScale = computeEntityScale(data, spec, bbWidth, bbHeight);

            // Position fish side-flank flush in front of the oak plaque bed (z = 0.156)
            float halfBodyThickness = Math.min(0.32f, bbWidth * 0.34f * Math.min(finalScale, 1.45f));
            poseStack.translate(0.0, spec.yOffset(), 0.155 + halfBodyThickness + spec.zOffset());

            // Align entity's forward (+Z) axis parallel to the wall so its full side profile faces outward (+Z)
            float baseSideYaw = flipped ? 90.0f : -90.0f;
            poseStack.mulPose(Axis.YP.rotationDegrees(baseSideYaw + spec.yawOffset()));
            if (spec.pitchOffset() != 0.0f) {
                poseStack.mulPose(Axis.XP.rotationDegrees(spec.pitchOffset()));
            }

            // Uniform 3D scaling preserves sculpted proportions of every modded fish & GeckoLib rig
            poseStack.scale(finalScale, finalScale, finalScale);

            // Entity origin sits at its feet (minY); shift down by half bbHeight to center vertically on the plaque
            poseStack.translate(0.0, -bbHeight * 0.5, 0.0);

            dispatcher.setRenderShadow(false);
            dispatcher.render(dummy, 0.0, 0.0, 0.0, 0.0f, 0.0f, poseStack, bufferSource, packedLight);
            return true;
        } catch (Throwable t) {
            FAILED_ENTITIES.add(entityId);
            ENTITY_CACHE.remove(entityId);
            ForTheFishKing.LOGGER.warn("Falling back from 3D entity trophy render for {} due to error: {}",
                    entityId, t.toString());
            return false;
        } finally {
            dispatcher.setRenderShadow(prevShadows);
            poseStack.popPose();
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
     * Pure scale normalization formula (unit-testable): normalizes any modded entity's bounding box
     * so its rendered size reflects the actual caught length in centimeters.
     */
    public static float computeEntityScale(SpecimenData data, FishSpec spec, float bbWidth, float bbHeight) {
        float entitySpan = Math.max(0.25f, Math.max(bbWidth, bbHeight));
        boolean hasExactSpec = FishSpecManager.INSTANCE.findExact(data.sourceItem()).isPresent();

        float targetBlocks;
        if (hasExactSpec) {
            targetBlocks = Mth.clamp(0.88f * spec.computeWallScale(data.lengthCm()), 0.34f, 3.80f);
        } else {
            // Metric physical fallback: ~70 cm = 1.0 block span, smoothly clamped for tiny & colossal species
            targetBlocks = Mth.clamp(data.lengthCm() / 70.0f, 0.36f, 3.60f);
        }

        float scale = (targetBlocks / entitySpan) * spec.renderScaleMultiplier();
        return Mth.clamp(scale, 0.22f, 4.50f);
    }
}
