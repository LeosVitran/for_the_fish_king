package com.forthefishking.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;

/**
 * Pure wall-aligned bounding box calculations for {@link SpecimenMountEntity}.
 * Expands width & height along the wall plane according to real fish length while locking
 * perpendicular depth to 0.15..0.25 blocks so giant fish remain easy to inspect without obstructing movement.
 */
public final class SpecimenMountBounds {
    public static final double PLAQUE_WIDTH = 0.875;   // 14 px
    public static final double PLAQUE_HEIGHT = 0.625;  // 10 px
    public static final double PLAQUE_DEPTH = 0.125;   // 2 px

    public static final double BASE_FISH_SPAN_BLOCKS = 0.90;
    public static final double BASE_FISH_HEIGHT_BLOCKS = 0.46;

    public static final double MIN_FISH_DEPTH = 0.15;
    public static final double MAX_FISH_DEPTH = 0.25;
    public static final double MAX_WALL_WIDTH = 4.20;
    public static final double MAX_WALL_HEIGHT = 2.00;
    public static final double CULLING_INFLATE = 0.65;

    private SpecimenMountBounds() {}

    /**
     * Computes the world-space AABB for a mount attached to {@code pos} facing {@code facing}.
     *
     * @param pos        the air block in front of the supporting wall block
     * @param facing     horizontal outward direction away from the wall
     * @param fishScale  {@code <= 0} when empty; otherwise {@code FishSpec.computeWallScale(lengthCm)}
     */
    public static AABB computeWallBox(BlockPos pos, Direction facing, float fishScale) {
        Direction dir = facing.getAxis().isHorizontal() ? facing : Direction.NORTH;

        double width;
        double height;
        double depth;
        if (fishScale <= 0.0f) {
            width = PLAQUE_WIDTH;
            height = PLAQUE_HEIGHT;
            depth = PLAQUE_DEPTH;
        } else {
            width = clamp(Math.max(PLAQUE_WIDTH, BASE_FISH_SPAN_BLOCKS * fishScale), PLAQUE_WIDTH, MAX_WALL_WIDTH);
            height = clamp(Math.max(PLAQUE_HEIGHT, BASE_FISH_HEIGHT_BLOCKS * fishScale), PLAQUE_HEIGHT, MAX_WALL_HEIGHT);
            depth = clamp(0.16 + 0.03 * fishScale, MIN_FISH_DEPTH, MAX_FISH_DEPTH);
        }

        double centerY = pos.getY() + 0.5;
        double halfW = width * 0.5;
        double halfH = height * 0.5;

        return switch (dir) {
            case SOUTH -> {
                double cx = pos.getX() + 0.5;
                double wallZ = pos.getZ();
                yield new AABB(cx - halfW, centerY - halfH, wallZ, cx + halfW, centerY + halfH, wallZ + depth);
            }
            case NORTH -> {
                double cx = pos.getX() + 0.5;
                double wallZ = pos.getZ() + 1.0;
                yield new AABB(cx - halfW, centerY - halfH, wallZ - depth, cx + halfW, centerY + halfH, wallZ);
            }
            case EAST -> {
                double wallX = pos.getX();
                double cz = pos.getZ() + 0.5;
                yield new AABB(wallX, centerY - halfH, cz - halfW, wallX + depth, centerY + halfH, cz + halfW);
            }
            case WEST -> {
                double wallX = pos.getX() + 1.0;
                double cz = pos.getZ() + 0.5;
                yield new AABB(wallX - depth, centerY - halfH, cz - halfW, wallX, centerY + halfH, cz + halfW);
            }
            default -> new AABB(pos);
        };
    }

    public static AABB computeCullingBox(AABB interactionBox) {
        return interactionBox.inflate(CULLING_INFLATE);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
