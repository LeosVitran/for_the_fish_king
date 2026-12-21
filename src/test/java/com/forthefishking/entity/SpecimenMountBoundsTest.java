package com.forthefishking.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SpecimenMountBoundsTest {

    @Test
    void emptyMountStaysFlushAgainstAllFourWallDirections() {
        BlockPos pos = new BlockPos(10, 64, 20);

        AABB south = SpecimenMountBounds.computeWallBox(pos, Direction.SOUTH, 0.0f);
        assertEquals(20.0, south.minZ, 1e-6);
        assertEquals(SpecimenMountBounds.WALL_DEPTH, south.getZsize(), 1e-6);
        assertEquals(SpecimenMountBounds.PLAQUE_WIDTH, south.getXsize(), 1e-6);
        assertEquals(SpecimenMountBounds.PLAQUE_HEIGHT, south.getYsize(), 1e-6);

        AABB north = SpecimenMountBounds.computeWallBox(pos, Direction.NORTH, 0.0f);
        assertEquals(21.0, north.maxZ, 1e-6);
        assertEquals(SpecimenMountBounds.WALL_DEPTH, north.getZsize(), 1e-6);

        AABB east = SpecimenMountBounds.computeWallBox(pos, Direction.EAST, 0.0f);
        assertEquals(10.0, east.minX, 1e-6);
        assertEquals(SpecimenMountBounds.WALL_DEPTH, east.getXsize(), 1e-6);
        assertEquals(SpecimenMountBounds.PLAQUE_WIDTH, east.getZsize(), 1e-6);

        AABB west = SpecimenMountBounds.computeWallBox(pos, Direction.WEST, 0.0f);
        assertEquals(11.0, west.maxX, 1e-6);
        assertEquals(SpecimenMountBounds.WALL_DEPTH, west.getXsize(), 1e-6);
    }

    @Test
    void mountingSpecimenNeverShiftsEntityCenterOnAnyDirection() {
        BlockPos pos = new BlockPos(10, 64, 20);
        for (Direction dir : new Direction[]{Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST}) {
            Vec3 emptyCenter = SpecimenMountBounds.computeWallBox(pos, dir, 0.0f).getCenter();
            Vec3 mountedCenter = SpecimenMountBounds.computeWallBox(pos, dir, 2.5f).getCenter();
            assertEquals(emptyCenter.x, mountedCenter.x, 1e-9, "X center shifted on " + dir);
            assertEquals(emptyCenter.y, mountedCenter.y, 1e-9, "Y center shifted on " + dir);
            assertEquals(emptyCenter.z, mountedCenter.z, 1e-9, "Z center shifted on " + dir);
        }
    }

    @Test
    void mountedGiantFishExpandsAlongWallPlaneWhileLockingThinDepth() {
        BlockPos pos = new BlockPos(0, 70, 0);

        AABB avgCod = SpecimenMountBounds.computeWallBox(pos, Direction.SOUTH, 1.0f);
        AABB kingCod = SpecimenMountBounds.computeWallBox(pos, Direction.SOUTH, 2.5f);
        AABB colossal = SpecimenMountBounds.computeWallBox(pos, Direction.EAST, 4.5f);

        assertTrue(kingCod.getXsize() > avgCod.getXsize(), "Fish King must span wider along the wall than average fish");
        assertTrue(kingCod.getYsize() > avgCod.getYsize(), "Fish King must span taller along the wall");

        // Depth perpendicular to the wall MUST remain strictly within [0.15, 0.25] blocks
        assertTrue(avgCod.getZsize() >= 0.15 && avgCod.getZsize() <= 0.25);
        assertTrue(kingCod.getZsize() >= 0.15 && kingCod.getZsize() <= 0.25);
        assertTrue(colossal.getXsize() >= 0.15 && colossal.getXsize() <= 0.25);

        // Culling box strictly encloses interaction box on every axis
        AABB culling = SpecimenMountBounds.computeCullingBox(kingCod);
        assertTrue(culling.minX < kingCod.minX && culling.maxX > kingCod.maxX);
        assertTrue(culling.minY < kingCod.minY && culling.maxY > kingCod.maxY);
        assertTrue(culling.minZ < kingCod.minZ && culling.maxZ > kingCod.maxZ);
    }
}
