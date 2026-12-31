package com.forthefishking.aquarium;

import com.forthefishking.core.FishHabitat;
import com.forthefishking.data.FishSpec;
import com.forthefishking.data.ModTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractGlassBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/**
 * Pure multiblock aquarium geometry detector, fluid habitat classifier,
 * natural aquascaping decor scorer, and anti-clipping fish capacity validator.
 */
public final class AquariumGeometry {

    public enum ValidationFailure {
        NONE("none"),
        NO_FLUID_FOUND("no_fluid"),
        UNLOADED("unloaded"),
        MIXED_FLUID("mixed_fluid"),
        EXCEEDS_MAX_SIDE("exceeds_max_side"),
        EXCEEDS_MAX_VOLUME("exceeds_max_volume"),
        NOT_RECTANGULAR("not_rectangular"),
        UNSEALED_FLOOR("unsealed_floor"),
        UNSEALED_WALL("unsealed_wall");

        private final String key;

        ValidationFailure(String key) {
            this.key = key;
        }

        public String translationKey() {
            return "aquarium.forthefishking.error." + key;
        }
    }

    /**
     * Minimal world-sampling interface so {@link AquariumGeometry} can be exhaustively unit-tested
     * without launching a full Minecraft server.
     */
    public interface CellSampler {
        @Nullable FishHabitat fluidHabitatAt(BlockPos pos);

        boolean isShellBlock(BlockPos pos);

        default int decorPointsAt(BlockPos pos, FishHabitat habitat) {
            return 0;
        }
    }

    public record Result(
            boolean valid,
            ValidationFailure failure,
            BlockPos minInterior,
            BlockPos maxInterior,
            BlockPos minShell,
            BlockPos maxShell,
            FishHabitat habitat,
            int interiorVolume,
            int decorScore,
            @Nullable BlockPos problemPos
    ) {
        public static Result invalid(ValidationFailure failure, @Nullable BlockPos problemPos, BlockPos controllerPos) {
            return new Result(
                    false, failure,
                    controllerPos, controllerPos,
                    controllerPos, controllerPos,
                    FishHabitat.WATER, 0, 0, problemPos
            );
        }

        public int sizeX() {
            return valid ? (maxInterior.getX() - minInterior.getX() + 1) : 0;
        }

        public int sizeY() {
            return valid ? (maxInterior.getY() - minInterior.getY() + 1) : 0;
        }

        public int sizeZ() {
            return valid ? (maxInterior.getZ() - minInterior.getZ() + 1) : 0;
        }

        public int maxHorizontalSpan() {
            return Math.max(sizeX(), sizeZ());
        }

        public AABB interiorAabb() {
            return new AABB(
                    minInterior.getX(), minInterior.getY(), minInterior.getZ(),
                    maxInterior.getX() + 1.0, maxInterior.getY() + 1.0, maxInterior.getZ() + 1.0
            );
        }

        public AABB shellAabb() {
            return new AABB(
                    minShell.getX(), minShell.getY(), minShell.getZ(),
                    maxShell.getX() + 1.0, maxShell.getY() + 1.0, maxShell.getZ() + 1.0
            );
        }

        public boolean isOnShell(BlockPos pos) {
            if (!valid || pos == null) {
                return false;
            }
            int x = pos.getX();
            int y = pos.getY();
            int z = pos.getZ();
            boolean inShellBox = x >= minShell.getX() && x <= maxShell.getX()
                    && y >= minShell.getY() && y <= maxShell.getY()
                    && z >= minShell.getZ() && z <= maxShell.getZ();
            if (!inShellBox) {
                return false;
            }
            // Only faces touch the interior. A decorative corner can belong to several tanks.
            int outside = (x < minInterior.getX() || x > maxInterior.getX() ? 1 : 0)
                    + (y < minInterior.getY() || y > maxInterior.getY() ? 1 : 0)
                    + (z < minInterior.getZ() || z > maxInterior.getZ() ? 1 : 0);
            return outside == 1;
        }

        /**
         * Anti-clipping hard constraint based on unified metric fish length ({@code 100 cm = 1.0 block}):
         * requires horizontal span >= 1.6x fish length and height >= max(1.0, 0.55x fish length).
         */
        public boolean canFitFish(float lengthCm) {
            return canFitBlocks(FishSpec.computeMetricLengthBlocks(lengthCm));
        }

        public boolean canFitBlocks(float fishBlocks) {
            if (!valid) {
                return false;
            }
            return maxHorizontalSpan() >= requiredHorizontalSpan(fishBlocks)
                    && Math.min(sizeX(), sizeZ()) >= requiredTurningSpan(fishBlocks)
                    && sizeY() >= requiredHeight(fishBlocks);
        }

        public int maxFishCapacity(int configMaxFish) {
            if (!valid || interiorVolume <= 0) {
                return 0;
            }
            int byVolume = Math.max(1, interiorVolume / 2);
            return Math.min(Math.max(1, configMaxFish), byVolume);
        }
    }

    private static final Direction[] DIRECTIONS = Direction.values();

    private AquariumGeometry() {}

    public static float requiredHorizontalSpan(float fishLengthBlocks) {
        return fishLengthBlocks * 1.6f;
    }

    /** Room to turn across the short side, including the swim simulator's end margins. */
    public static float requiredTurningSpan(float fishLengthBlocks) {
        return fishLengthBlocks + 0.12f;
    }

    public static float requiredHeight(float fishLengthBlocks) {
        return Math.max(1.0f, fishLengthBlocks * 0.55f);
    }

    /**
     * Minimum integer horizontal interior span (width or length, in blocks) needed to house a fish of {@code lengthCm}.
     */
    public static int minRequiredHorizontalBlocks(float lengthCm) {
        float fishBlocks = FishSpec.computeMetricLengthBlocks(lengthCm);
        return Math.max(1, (int) Math.ceil(requiredHorizontalSpan(fishBlocks)));
    }

    /**
     * Minimum integer vertical interior height (in blocks) needed to house a fish of {@code lengthCm}.
     */
    public static int minRequiredHeightBlocks(float lengthCm) {
        float fishBlocks = FishSpec.computeMetricLengthBlocks(lengthCm);
        return Math.max(1, (int) Math.ceil(requiredHeight(fishBlocks)));
    }

    public static Result detect(Level level, BlockPos controllerPos, int maxSide, int maxVolume) {
        if (level == null || controllerPos == null) {
            return Result.invalid(ValidationFailure.NO_FLUID_FOUND, controllerPos, BlockPos.ZERO);
        }
        LevelCellSampler sampler = new LevelCellSampler(level);
        Result result = detect(sampler, controllerPos, maxSide, maxVolume);
        return sampler.unloaded == null ? result : Result.invalid(ValidationFailure.UNLOADED, sampler.unloaded, controllerPos);
    }

    public static Result detect(CellSampler sampler, BlockPos controllerPos, int maxSide, int maxVolume) {
        int clampedMaxSide = Math.max(3, maxSide);
        int clampedMaxVolume = Math.max(8, maxVolume);

        // 1. Find an adjacent fluid seed (prefer orthogonal neighbors; fall back to horizontal/edge diagonals for corner controllers)
        BlockPos seedPos = null;
        FishHabitat habitat = null;

        for (Direction dir : DIRECTIONS) {
            BlockPos neighbor = controllerPos.relative(dir);
            FishHabitat found = sampler.fluidHabitatAt(neighbor);
            if (found != null) {
                seedPos = neighbor;
                habitat = found;
                break;
            }
        }

        if (seedPos == null) {
            int[][] diagOffsets = {
                    {1, 0, 1}, {1, 0, -1}, {-1, 0, 1}, {-1, 0, -1},
                    {1, 1, 0}, {-1, 1, 0}, {0, 1, 1}, {0, 1, -1},
                    {1, -1, 0}, {-1, -1, 0}, {0, -1, 1}, {0, -1, -1}
            };
            for (int[] off : diagOffsets) {
                BlockPos neighbor = controllerPos.offset(off[0], off[1], off[2]);
                FishHabitat found = sampler.fluidHabitatAt(neighbor);
                if (found != null) {
                    seedPos = neighbor;
                    habitat = found;
                    break;
                }
            }
        }

        if (seedPos == null || habitat == null) {
            return Result.invalid(ValidationFailure.NO_FLUID_FOUND, controllerPos, controllerPos);
        }

        // 2. Bounded BFS flood-fill over connected fluid interior cells
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> visited = new HashSet<>();
        queue.add(seedPos);
        visited.add(seedPos);

        int minX = seedPos.getX(), maxX = seedPos.getX();
        int minY = seedPos.getY(), maxY = seedPos.getY();
        int minZ = seedPos.getZ(), maxZ = seedPos.getZ();

        while (!queue.isEmpty()) {
            BlockPos cur = queue.poll();
            for (Direction dir : DIRECTIONS) {
                BlockPos next = cur.relative(dir);
                if (visited.contains(next)) {
                    continue;
                }
                FishHabitat nextHab = sampler.fluidHabitatAt(next);
                if (nextHab == null) {
                    continue;
                }
                if (nextHab != habitat) {
                    return Result.invalid(ValidationFailure.MIXED_FLUID, next, controllerPos);
                }

                visited.add(next);
                if (visited.size() > clampedMaxVolume) {
                    return Result.invalid(ValidationFailure.EXCEEDS_MAX_VOLUME, next, controllerPos);
                }

                if (next.getX() < minX) minX = next.getX();
                if (next.getX() > maxX) maxX = next.getX();
                if (next.getY() < minY) minY = next.getY();
                if (next.getY() > maxY) maxY = next.getY();
                if (next.getZ() < minZ) minZ = next.getZ();
                if (next.getZ() > maxZ) maxZ = next.getZ();

                if ((maxX - minX + 1) > clampedMaxSide
                        || (maxY - minY + 1) > clampedMaxSide
                        || (maxZ - minZ + 1) > clampedMaxSide) {
                    return Result.invalid(ValidationFailure.EXCEEDS_MAX_SIDE, next, controllerPos);
                }

                queue.add(next);
            }
        }

        int sizeX = maxX - minX + 1;
        int sizeY = maxY - minY + 1;
        int sizeZ = maxZ - minZ + 1;
        int volume = sizeX * sizeY * sizeZ;
        if (volume > clampedMaxVolume) {
            return Result.invalid(ValidationFailure.EXCEEDS_MAX_VOLUME, seedPos, controllerPos);
        }

        // 3. Verify complete rectangular fluid prism with zero holes or mixed fluids
        int rawDecor = 0;
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    FishHabitat cellHab = sampler.fluidHabitatAt(pos);
                    if (cellHab == null) {
                        return Result.invalid(ValidationFailure.NOT_RECTANGULAR, pos, controllerPos);
                    }
                    if (cellHab != habitat) {
                        return Result.invalid(ValidationFailure.MIXED_FLUID, pos, controllerPos);
                    }
                    rawDecor += sampler.decorPointsAt(pos, habitat);
                }
            }
        }

        // 4. Verify sealed floor (y = minY - 1) and collect floor aquascape decor points
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                BlockPos floorPos = new BlockPos(x, minY - 1, z);
                if (!sampler.isShellBlock(floorPos)) {
                    return Result.invalid(ValidationFailure.UNSEALED_FLOOR, floorPos, controllerPos);
                }
                rawDecor += sampler.decorPointsAt(floorPos, habitat);
            }
        }

        // 5. Verify 4 sealed side walls (top may remain open or be covered)
        for (int y = minY; y <= maxY; y++) {
            for (int x = minX; x <= maxX; x++) {
                BlockPos northWall = new BlockPos(x, y, minZ - 1);
                if (!sampler.isShellBlock(northWall)) {
                    return Result.invalid(ValidationFailure.UNSEALED_WALL, northWall, controllerPos);
                }
                BlockPos southWall = new BlockPos(x, y, maxZ + 1);
                if (!sampler.isShellBlock(southWall)) {
                    return Result.invalid(ValidationFailure.UNSEALED_WALL, southWall, controllerPos);
                }
            }
            for (int z = minZ; z <= maxZ; z++) {
                BlockPos westWall = new BlockPos(minX - 1, y, z);
                if (!sampler.isShellBlock(westWall)) {
                    return Result.invalid(ValidationFailure.UNSEALED_WALL, westWall, controllerPos);
                }
                BlockPos eastWall = new BlockPos(maxX + 1, y, z);
                if (!sampler.isShellBlock(eastWall)) {
                    return Result.invalid(ValidationFailure.UNSEALED_WALL, eastWall, controllerPos);
                }
            }
        }

        BlockPos minInterior = new BlockPos(minX, minY, minZ);
        BlockPos maxInterior = new BlockPos(maxX, maxY, maxZ);
        BlockPos minShell = new BlockPos(minX - 1, minY - 1, minZ - 1);
        BlockPos maxShell = new BlockPos(maxX + 1, maxY + 1, maxZ + 1);

        // Normalize decor score cleanly into 0..100 scaled gently by footprint area
        int floorArea = Math.max(1, sizeX * sizeZ);
        int decorScore = Math.min(100, (rawDecor * 100) / Math.max(12, floorArea * 4));

        return new Result(
                true, ValidationFailure.NONE,
                minInterior, maxInterior,
                minShell, maxShell,
                habitat, volume, decorScore,
                null
        );
    }

    public static boolean isGlassBlock(BlockState state) {
        if (state == null || state.isAir()) {
            return false;
        }
        return state.is(ModTags.Keys.C_GLASS_BLOCKS)
                || state.getBlock() instanceof AbstractGlassBlock
                || state.is(Blocks.GLASS)
                || state.is(Blocks.TINTED_GLASS);
    }

    public static boolean isValidShellBlock(Level level, BlockPos pos, BlockState state) {
        if (state == null || state.isAir()) {
            return false;
        }
        if (state.getBlock() instanceof AquariumControllerBlock) {
            return true;
        }
        if (isGlassBlock(state)) {
            return true;
        }
        return state.isSolidRender(level, pos) || Block.isShapeFullBlock(state.getCollisionShape(level, pos));
    }

    private static final class LevelCellSampler implements CellSampler {
        private final Level level;
        private BlockPos unloaded;

        LevelCellSampler(Level level) {
            this.level = level;
        }

        private boolean available(BlockPos pos) {
            if (level.isLoaded(pos)) return true;
            unloaded = pos;
            return false;
        }

        @Override
        public @Nullable FishHabitat fluidHabitatAt(BlockPos pos) {
            if (!available(pos)) return null;
            BlockState state = level.getBlockState(pos);
            FluidState fluid = state.getFluidState();
            if (fluid.isEmpty()) {
                return null;
            }
            // Reject full solid blocks that happen to carry fluid properties
            if (state.isCollisionShapeFullBlock(level, pos)) {
                return null;
            }
            if (fluid.is(FluidTags.WATER)) {
                return FishHabitat.WATER;
            }
            if (fluid.is(FluidTags.LAVA)) {
                return FishHabitat.LAVA;
            }
            return null;
        }

        @Override
        public boolean isShellBlock(BlockPos pos) {
            return available(pos) && isValidShellBlock(level, pos, level.getBlockState(pos));
        }

        @Override
        public int decorPointsAt(BlockPos pos, FishHabitat habitat) {
            if (!available(pos)) return 0;
            BlockState state = level.getBlockState(pos);
            if (habitat == FishHabitat.WATER) {
                if (state.is(Blocks.SEAGRASS) || state.is(Blocks.TALL_SEAGRASS)
                        || state.is(Blocks.KELP) || state.is(Blocks.KELP_PLANT)) {
                    return 4;
                }
                if (state.is(BlockTags.CORALS) || state.is(BlockTags.CORAL_PLANTS)
                        || state.is(BlockTags.CORAL_BLOCKS) || state.is(Blocks.SEA_PICKLE)) {
                    return 6;
                }
                if (state.is(Blocks.SEA_LANTERN) || state.is(Blocks.PRISMARINE)
                        || state.is(Blocks.DARK_PRISMARINE) || state.is(Blocks.PRISMARINE_BRICKS)) {
                    return 4;
                }
                if (state.is(BlockTags.SAND) || state.is(Blocks.GRAVEL) || state.is(BlockTags.LOGS)) {
                    return 2;
                }
            } else {
                if (state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.CRYING_OBSIDIAN)
                        || state.is(Blocks.GILDED_BLACKSTONE) || state.is(Blocks.SHROOMLIGHT)) {
                    return 6;
                }
                if (state.is(Blocks.BLACKSTONE) || state.is(Blocks.POLISHED_BLACKSTONE)
                        || state.is(Blocks.POLISHED_BLACKSTONE_BRICKS) || state.is(Blocks.OBSIDIAN)
                        || state.is(Blocks.BASALT) || state.is(Blocks.POLISHED_BASALT)
                        || state.is(Blocks.GLOWSTONE) || state.is(Blocks.NETHER_BRICKS)) {
                    return 3;
                }
            }
            return 0;
        }
    }
}
