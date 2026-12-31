package com.forthefishking.client.aquarium;

import com.forthefishking.aquarium.AquariumBlockEntity;
import com.forthefishking.aquarium.AquariumFishEntry;
import com.forthefishking.aquarium.AquariumGeometry;
import com.forthefishking.core.FishVariant;
import com.forthefishking.core.VariantParticleHelper;
import com.forthefishking.item.LiveFishBagItem;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Pure client-side smooth 3D swimming simulator for ornamental aquarium fish.
 * Automatically shrinks the swimming envelope by half the fish's physical metric length
 * so large fish never clip their head or tail through aquarium glass.
 */
public final class AquariumSwimSimulator {
    public static final long FEED_RESPONSE_TICKS = 110L; // ~5.5 seconds of lively flocking

    private static final Map<BlockPos, TankSim> TANKS = new ConcurrentHashMap<>();

    private AquariumSwimSimulator() {}

    public static final class FishSwimState {
        public final UUID entryId;
        public final int swimSeed;
        public final float fishLengthBlocks;
        public final float hitRadius;

        public Vec3 prevPos;
        public Vec3 pos;
        public Vec3 velocity;
        public Vec3 targetPos;
        public float prevYaw;
        public float yaw;
        public float prevPitch;
        public float pitch;
        public float tailPhase;
        public int retargetTicks;
        public long lastTickedGameTime = -1L;

        public FishSwimState(UUID entryId, int swimSeed, float fishLengthBlocks, Vec3 startPos) {
            this.entryId = entryId;
            this.swimSeed = swimSeed;
            this.fishLengthBlocks = fishLengthBlocks;
            this.hitRadius = Mth.clamp(fishLengthBlocks * 0.42f, 0.24f, 0.95f);
            this.pos = startPos;
            this.prevPos = startPos;
            float angle = ((swimSeed * 73) & 359) * Mth.DEG_TO_RAD;
            this.velocity = new Vec3(Math.cos(angle) * 0.025, 0.0, Math.sin(angle) * 0.025);
            this.targetPos = startPos;
            this.yaw = computeYawDegrees(velocity.x, velocity.z);
            this.prevYaw = this.yaw;
            this.pitch = 0.0f;
            this.prevPitch = 0.0f;
            this.tailPhase = (swimSeed & 255) * 0.1f;
            this.retargetTicks = 10 + Math.abs(swimSeed % 40);
        }

        public Vec3 interpolatedPos(float partialTick) {
            return new Vec3(
                    Mth.lerp(partialTick, prevPos.x, pos.x),
                    Mth.lerp(partialTick, prevPos.y, pos.y),
                    Mth.lerp(partialTick, prevPos.z, pos.z)
            );
        }

        public float interpolatedYaw(float partialTick) {
            return Mth.rotLerp(partialTick, prevYaw, yaw);
        }

        public float interpolatedPitch(float partialTick) {
            return Mth.lerp(partialTick, prevPitch, pitch);
        }
    }

    private static final class TankSim {
        final Map<UUID, FishSwimState> states = new HashMap<>();
        long lastTouchedTick = Long.MIN_VALUE;
        List<AquariumFishEntry> roster;
        final Map<UUID, AABB> bounds = new HashMap<>();
    }

    public static void clearAll() {
        TANKS.clear();
    }

    public static void removeAquarium(BlockPos controllerPos) {
        if (controllerPos != null) {
            TANKS.remove(controllerPos);
        }
    }

    /**
     * Periodically cleans up stale tank simulations whose chunks unloaded.
     */
    public static void onClientTick(@Nullable Level level) {
        if (level == null || TANKS.isEmpty()) {
            return;
        }
        long now = level.getGameTime();
        if (now % 100L == 0L) {
            TANKS.entrySet().removeIf(entry -> (now - entry.getValue().lastTouchedTick) > 200L);
        }
    }

    /**
     * Advances simulation for all fish inside an aquarium at most once per client game tick.
     */
    public static Map<UUID, FishSwimState> ensureUpdated(Level level, AquariumBlockEntity aquarium) {
        BlockPos controllerPos = aquarium.getBlockPos();
        AquariumGeometry.Result geom = aquarium.getGeometry();
        if (!geom.valid()) {
            TANKS.remove(controllerPos);
            return Map.of();
        }

        TankSim tank = TANKS.computeIfAbsent(controllerPos.immutable(), k -> new TankSim());
        long now = level.getGameTime();
        List<AquariumFishEntry> entries = aquarium.getSwimmingFish();
        if (tank.roster != entries) {
            // The immutable roster changes when the tank, specs or occupants change.
            tank.bounds.clear();
            AABB interior = geom.interiorAabb();
            for (AquariumFishEntry entry : entries) {
                float length = LiveFishBagItem.displayLength(entry.liveFish());
                AABB box = computeSafeBounds(interior, length);
                UUID id = entry.entryId();
                tank.bounds.put(id, box);
                FishSwimState state = tank.states.get(id);
                if (state == null || state.fishLengthBlocks != length || !isInsideOrOnBox(state.pos, box)) {
                    Random rng = new Random(entry.swimSeed() * 341873128712L ^ id.getLeastSignificantBits());
                    tank.states.put(id, new FishSwimState(id, entry.swimSeed(), length, randomPointInBox(box, rng)));
                }
            }
            tank.states.keySet().retainAll(tank.bounds.keySet());
            tank.roster = entries;
        }
        if (tank.lastTouchedTick == now) return tank.states;
        tank.lastTouchedTick = now;

        boolean feedingActive = (now - aquarium.getLastFeedGameTime()) >= 0L
                && (now - aquarium.getLastFeedGameTime()) <= FEED_RESPONSE_TICKS;
        Vec3 feedPos = aquarium.getLastFeedPos();

        for (AquariumFishEntry entry : entries) {
            UUID id = entry.entryId();
            AABB safeBox = tank.bounds.get(id);
            FishSwimState state = tank.states.get(id);
            if (state.lastTickedGameTime != now) {
                stepFish(state, safeBox, feedingActive, feedPos, now);
                state.lastTickedGameTime = now;

                // Subtle variant shimmer particles while swimming
                FishVariant variant = entry.liveFish().specimen().variant();
                if (variant.hasAmbientParticles()) {
                    int interval = VariantParticleHelper.ambientIntervalTicks(variant);
                    if (Math.floorMod(now + entry.swimSeed(), interval) == 0L) {
                        float chance = variant.isFantasy() ? 0.80f : (variant.isRealistic() ? 0.65f : 0.50f);
                        if (level.random.nextFloat() < chance) {
                            spawnSwimmingVariantParticle(level, state.pos, variant);
                        }
                    }
                }
            }
        }

        return tank.states;
    }

    /**
     * Computes an inward-shrunk safe swimming box for a fish of {@code fishLengthBlocks} nose-to-tail length
     * so its head and tail remain strictly inside the glass walls.
     */
    public static AABB computeSafeBounds(AABB interior, float fishLengthBlocks) {
        double halfX = interior.getXsize() * 0.5;
        double halfY = interior.getYsize() * 0.5;
        double halfZ = interior.getZsize() * 0.5;

        double halfLen = fishLengthBlocks * 0.5;
        double marginX = Math.min(Math.max(0.05, halfX - 0.05), Math.max(0.20, halfLen + 0.06));
        double marginZ = Math.min(Math.max(0.05, halfZ - 0.05), Math.max(0.20, halfLen + 0.06));
        double marginY = Math.min(Math.max(0.05, halfY - 0.05), Math.max(0.20, fishLengthBlocks * 0.24));

        double minX = interior.minX + marginX;
        double maxX = interior.maxX - marginX;
        double minY = interior.minY + marginY;
        double maxY = interior.maxY - marginY;
        double minZ = interior.minZ + marginZ;
        double maxZ = interior.maxZ - marginZ;

        if (minX > maxX) {
            double mid = (interior.minX + interior.maxX) * 0.5;
            minX = mid;
            maxX = mid;
        }
        if (minY > maxY) {
            double mid = (interior.minY + interior.maxY) * 0.5;
            minY = mid;
            maxY = mid;
        }
        if (minZ > maxZ) {
            double mid = (interior.minZ + interior.maxZ) * 0.5;
            minZ = mid;
            maxZ = mid;
        }
        return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
    }

    /**
     * Advances a single fish one simulation tick (pure math, unit-testable).
     */
    public static void stepFish(
            FishSwimState state,
            AABB safeBox,
            boolean feedingActive,
            Vec3 feedPos,
            long gameTime
    ) {
        state.prevPos = state.pos;
        state.prevYaw = state.yaw;
        state.prevPitch = state.pitch;

        Random rng = new Random((state.swimSeed * 31L) ^ (gameTime * 1315423911L));

        Vec3 desiredTarget;
        double targetSpeed;
        if (feedingActive) {
            // Each fish orbits a slight radial offset near the food spot so they cluster lively without overlapping
            double angle = (state.swimSeed & 31) * (Math.PI * 2.0 / 32.0) + gameTime * 0.06;
            double offsetR = 0.18 + ((state.swimSeed >> 5) & 7) * 0.05;
            double tx = Mth.clamp(feedPos.x + Math.cos(angle) * offsetR, safeBox.minX, safeBox.maxX);
            double ty = Mth.clamp(feedPos.y - 0.15 + Math.sin(gameTime * 0.18 + state.swimSeed) * 0.08, safeBox.minY, safeBox.maxY);
            double tz = Mth.clamp(feedPos.z + Math.sin(angle) * offsetR, safeBox.minZ, safeBox.maxZ);
            desiredTarget = new Vec3(tx, ty, tz);
            targetSpeed = 0.052;
        } else {
            state.retargetTicks--;
            boolean arrived = state.pos.distanceToSqr(state.targetPos) < 0.08;
            if (state.retargetTicks <= 0 || arrived || !isInsideOrOnBox(state.targetPos, safeBox)) {
                state.targetPos = randomPointInBox(safeBox, rng);
                state.retargetTicks = 65 + rng.nextInt(85);
            }
            desiredTarget = state.targetPos;
            // Larger fish glide slightly slower & more majestically
            targetSpeed = Mth.clamp(0.036 - (state.fishLengthBlocks * 0.005), 0.018, 0.038);
        }

        Vec3 toTarget = desiredTarget.subtract(state.pos);
        double dist = toTarget.length();
        Vec3 desiredVel = dist > 1e-4 ? toTarget.scale(targetSpeed / dist) : state.velocity;

        // Soft boundary repulsion near safe box edges for organic turns
        double repX = computeSoftRepulsion(state.pos.x, safeBox.minX, safeBox.maxX);
        double repY = computeSoftRepulsion(state.pos.y, safeBox.minY, safeBox.maxY);
        double repZ = computeSoftRepulsion(state.pos.z, safeBox.minZ, safeBox.maxZ);
        desiredVel = desiredVel.add(repX, repY, repZ);

        // Smooth velocity steering
        double turnBlend = feedingActive ? 0.16 : 0.08;
        Vec3 newVel = new Vec3(
                Mth.lerp(turnBlend, state.velocity.x, desiredVel.x),
                Mth.lerp(turnBlend, state.velocity.y, desiredVel.y),
                Mth.lerp(turnBlend, state.velocity.z, desiredVel.z)
        );

        double speed = newVel.length();
        double maxSpeed = feedingActive ? 0.068 : 0.044;
        if (speed > maxSpeed) {
            newVel = newVel.scale(maxSpeed / speed);
            speed = maxSpeed;
        }

        Vec3 nextPos = state.pos.add(newVel);
        // Hard clamp inside safe bounds to guarantee zero clipping through glass
        double cx = Mth.clamp(nextPos.x, safeBox.minX, safeBox.maxX);
        double cy = Mth.clamp(nextPos.y, safeBox.minY, safeBox.maxY);
        double cz = Mth.clamp(nextPos.z, safeBox.minZ, safeBox.maxZ);

        // If a boundary was clamped, softly reflect that velocity component inward
        double vx = (cx != nextPos.x) ? -newVel.x * 0.45 : newVel.x;
        double vy = (cy != nextPos.y) ? -newVel.y * 0.45 : newVel.y;
        double vz = (cz != nextPos.z) ? -newVel.z * 0.45 : newVel.z;

        state.pos = new Vec3(cx, cy, cz);
        state.velocity = new Vec3(vx, vy, vz);

        // Update smooth yaw & pitch toward movement direction (entity forward is -Z)
        double horizSpeed = Math.sqrt(vx * vx + vz * vz);
        if (horizSpeed > 0.002) {
            float targetYaw = computeYawDegrees(vx, vz);
            state.yaw = Mth.rotLerp(0.18f, state.yaw, targetYaw);
            float targetPitch = (float) Mth.clamp(Math.toDegrees(Math.atan2(vy, horizSpeed)), -24.0, 24.0);
            state.pitch = Mth.lerp(0.16f, state.pitch, targetPitch);
        } else {
            state.pitch = Mth.lerp(0.10f, state.pitch, 0.0f);
        }

        state.tailPhase += (float) (0.28 + speed * 8.5);
    }

    /**
     * Converts a world movement vector (vx, vz) into Y-axis rotation degrees aligning local -Z (fish nose)
     * with the movement vector.
     */
    public static float computeYawDegrees(double vx, double vz) {
        return (float) Math.toDegrees(Math.atan2(-vx, -vz));
    }

    // Built-in baked models point along local -X. Align their nose with the simulator's -Z.
    public static final float BAKED_NOSE_YAW = -90.0f;

    private static double computeSoftRepulsion(double coord, double min, double max) {
        double span = max - min;
        if (span < 0.08) {
            return 0.0;
        }
        double margin = Math.min(0.28, span * 0.25);
        if (coord < min + margin) {
            return (min + margin - coord) * 0.06;
        }
        if (coord > max - margin) {
            return -(coord - (max - margin)) * 0.06;
        }
        return 0.0;
    }

    private static Vec3 randomPointInBox(AABB box, Random rng) {
        double x = Mth.lerp(rng.nextDouble(), box.minX, box.maxX);
        double y = Mth.lerp(rng.nextDouble(), box.minY, box.maxY);
        double z = Mth.lerp(rng.nextDouble(), box.minZ, box.maxZ);
        return new Vec3(x, y, z);
    }

    private static boolean isInsideOrOnBox(Vec3 p, AABB box) {
        return p.x >= box.minX - 1e-4 && p.x <= box.maxX + 1e-4
                && p.y >= box.minY - 1e-4 && p.y <= box.maxY + 1e-4
                && p.z >= box.minZ - 1e-4 && p.z <= box.maxZ + 1e-4;
    }

    private static void spawnSwimmingVariantParticle(Level level, Vec3 pos, FishVariant variant) {
        double ox = (level.random.nextDouble() - 0.5) * 0.30;
        double oy = (level.random.nextDouble() - 0.5) * 0.22;
        double oz = (level.random.nextDouble() - 0.5) * 0.30;
        VariantParticleHelper.spawnSubtleVariantParticle(level, variant, pos.x + ox, pos.y + oy, pos.z + oz);
    }

    /**
     * Performs a client-side eye ray-sphere intersection against all fish currently swimming in the given aquarium.
     */
    public static Optional<AquariumFishEntry> raycastFish(
            BlockPos controllerPos,
            List<AquariumFishEntry> entries,
            Vec3 rayOrigin,
            Vec3 rayDirNormalized,
            double maxDistance,
            float partialTick
    ) {
        TankSim tank = TANKS.get(controllerPos);
        if (tank == null || entries == null || entries.isEmpty()) {
            return Optional.empty();
        }
        AquariumFishEntry best = null;
        double bestDist = maxDistance;
        for (AquariumFishEntry entry : entries) {
            FishSwimState state = tank.states.get(entry.entryId());
            if (state == null) {
                continue;
            }
            Vec3 center = state.interpolatedPos(partialTick);
            double hitT = raySphereIntersect(rayOrigin, rayDirNormalized, center, state.hitRadius);
            if (hitT >= 0.0 && hitT < bestDist) {
                bestDist = hitT;
                best = entry;
            }
        }
        return Optional.ofNullable(best);
    }

    /**
     * Pure ray-sphere intersection returning the nearest non-negative hit distance {@code t}, or {@code -1.0} if missed.
     */
    public static double raySphereIntersect(Vec3 rayOrigin, Vec3 rayDir, Vec3 sphereCenter, double radius) {
        Vec3 oc = rayOrigin.subtract(sphereCenter);
        double b = oc.dot(rayDir);
        double c = oc.dot(oc) - radius * radius;
        double disc = b * b - c;
        if (disc < 0.0) {
            return -1.0;
        }
        double sqrtDisc = Math.sqrt(disc);
        double t1 = -b - sqrtDisc;
        if (t1 >= 0.0) {
            return t1;
        }
        double t2 = -b + sqrtDisc;
        return t2 >= 0.0 ? t2 : -1.0;
    }
}
