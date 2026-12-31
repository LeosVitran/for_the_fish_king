package com.forthefishking.aquarium;

import com.forthefishking.core.FishHabitat;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class AquariumGeometryTest {

    private static final class MockWorld implements AquariumGeometry.CellSampler {
        final Map<BlockPos, FishHabitat> fluids = new HashMap<>();
        final Set<BlockPos> shells = new HashSet<>();
        final Map<BlockPos, Integer> decor = new HashMap<>();

        void buildBoxTank(int widthX, int heightY, int depthZ, FishHabitat habitat, boolean sealedTop) {
            // Interior at [0..widthX-1, 0..heightY-1, 0..depthZ-1]
            for (int x = 0; x < widthX; x++) {
                for (int y = 0; y < heightY; y++) {
                    for (int z = 0; z < depthZ; z++) {
                        fluids.put(new BlockPos(x, y, z), habitat);
                    }
                }
            }
            // Floor
            for (int x = -1; x <= widthX; x++) {
                for (int z = -1; z <= depthZ; z++) {
                    shells.add(new BlockPos(x, -1, z));
                }
            }
            // Side walls
            for (int y = 0; y < heightY; y++) {
                for (int x = -1; x <= widthX; x++) {
                    shells.add(new BlockPos(x, y, -1));
                    shells.add(new BlockPos(x, y, depthZ));
                }
                for (int z = -1; z <= depthZ; z++) {
                    shells.add(new BlockPos(-1, y, z));
                    shells.add(new BlockPos(widthX, y, z));
                }
            }
            if (sealedTop) {
                for (int x = -1; x <= widthX; x++) {
                    for (int z = -1; z <= depthZ; z++) {
                        shells.add(new BlockPos(x, heightY, z));
                    }
                }
            }
        }

        @Override
        public @Nullable FishHabitat fluidHabitatAt(BlockPos pos) {
            return fluids.get(pos);
        }

        @Override
        public boolean isShellBlock(BlockPos pos) {
            return shells.contains(pos);
        }

        @Override
        public int decorPointsAt(BlockPos pos, FishHabitat habitat) {
            return decor.getOrDefault(pos, 0);
        }
    }

    @Test
    void detectsValidWaterAndLavaTanksWithOpenOrClosedTop() {
        MockWorld waterWorld = new MockWorld();
        waterWorld.buildBoxTank(5, 3, 3, FishHabitat.WATER, false);
        BlockPos controller = new BlockPos(2, 0, -1);

        AquariumGeometry.Result res = AquariumGeometry.detect(waterWorld, controller, 11, 400);
        assertTrue(res.valid(), "Open-top 5x3x3 water tank should be valid");
        assertEquals(FishHabitat.WATER, res.habitat());
        assertEquals(5, res.sizeX());
        assertEquals(3, res.sizeY());
        assertEquals(3, res.sizeZ());
        assertEquals(45, res.interiorVolume());
        assertTrue(res.isOnShell(new BlockPos(0, 1, -1)));
        assertFalse(res.isOnShell(new BlockPos(2, 1, 1)));

        MockWorld lavaWorld = new MockWorld();
        lavaWorld.buildBoxTank(4, 2, 4, FishHabitat.LAVA, true);
        BlockPos cornerController = new BlockPos(-1, 0, -1); // Corner placement works too!
        AquariumGeometry.Result lavaRes = AquariumGeometry.detect(lavaWorld, cornerController, 11, 400);
        assertTrue(lavaRes.valid(), "Corner-placed closed-top lava tank should be valid");
        assertEquals(FishHabitat.LAVA, lavaRes.habitat());
        assertEquals(32, lavaRes.interiorVolume());
    }

    @Test
    void rejectsUnsealedWallsFloorMixedFluidsAndNonRectangularHoles() {
        // Unsealed wall
        MockWorld unsealedWall = new MockWorld();
        unsealedWall.buildBoxTank(3, 2, 3, FishHabitat.WATER, false);
        unsealedWall.shells.remove(new BlockPos(1, 1, 3));
        AquariumGeometry.Result rWall = AquariumGeometry.detect(unsealedWall, new BlockPos(1, 0, -1), 11, 400);
        assertFalse(rWall.valid());
        assertEquals(AquariumGeometry.ValidationFailure.UNSEALED_WALL, rWall.failure());
        assertEquals(new BlockPos(1, 1, 3), rWall.problemPos());

        // Unsealed floor
        MockWorld unsealedFloor = new MockWorld();
        unsealedFloor.buildBoxTank(3, 2, 3, FishHabitat.WATER, false);
        unsealedFloor.shells.remove(new BlockPos(1, -1, 1));
        AquariumGeometry.Result rFloor = AquariumGeometry.detect(unsealedFloor, new BlockPos(1, 0, -1), 11, 400);
        assertFalse(rFloor.valid());
        assertEquals(AquariumGeometry.ValidationFailure.UNSEALED_FLOOR, rFloor.failure());

        // Mixed fluid
        MockWorld mixed = new MockWorld();
        mixed.buildBoxTank(3, 2, 3, FishHabitat.WATER, false);
        mixed.fluids.put(new BlockPos(1, 1, 1), FishHabitat.LAVA);
        AquariumGeometry.Result rMix = AquariumGeometry.detect(mixed, new BlockPos(1, 0, -1), 11, 400);
        assertFalse(rMix.valid());
        assertEquals(AquariumGeometry.ValidationFailure.MIXED_FLUID, rMix.failure());

        // Non-rectangular hole (air pocket in fluid)
        MockWorld hole = new MockWorld();
        hole.buildBoxTank(3, 2, 3, FishHabitat.WATER, false);
        hole.fluids.remove(new BlockPos(2, 1, 2));
        AquariumGeometry.Result rHole = AquariumGeometry.detect(hole, new BlockPos(1, 0, -1), 11, 400);
        assertFalse(rHole.valid());
        assertEquals(AquariumGeometry.ValidationFailure.NOT_RECTANGULAR, rHole.failure());
    }

    @Test
    void enforcesMaxSideVolumeAntiClippingLengthFitAndCapacity() {
        MockWorld tooWide = new MockWorld();
        tooWide.buildBoxTank(12, 2, 2, FishHabitat.WATER, false);
        AquariumGeometry.Result rSide = AquariumGeometry.detect(tooWide, new BlockPos(0, 0, -1), 11, 400);
        assertFalse(rSide.valid());
        assertEquals(AquariumGeometry.ValidationFailure.EXCEEDS_MAX_SIDE, rSide.failure());

        // 5x3x3 tank -> maxHoriz = 5, height = 3, volume = 45
        MockWorld tank = new MockWorld();
        tank.buildBoxTank(5, 3, 3, FishHabitat.WATER, false);
        tank.decor.put(new BlockPos(1, 0, 1), 6);
        tank.decor.put(new BlockPos(2, 0, 1), 6);
        tank.decor.put(new BlockPos(3, 0, 1), 6);
        AquariumGeometry.Result res = AquariumGeometry.detect(tank, new BlockPos(2, 0, -1), 11, 400);
        assertTrue(res.valid());
        assertTrue(res.decorScore() > 0 && res.decorScore() <= 100);

        // 200 cm fish = 2.0 blocks -> needs horiz >= 3.2, height >= 1.1 -> fits in 5x3x3!
        assertTrue(res.canFitFish(200.0f));
        // 350 cm fish = 3.5 blocks -> needs horiz >= 5.6 -> rejected in 5x3x3!
        assertFalse(res.canFitFish(350.0f));

        // Capacity: min(24, max(1, 45/2)) = 22
        assertEquals(22, res.maxFishCapacity(24));
        assertEquals(10, res.maxFishCapacity(10));

        // Explicit integer tank-size requirements for tooltips match anti-clipping thresholds
        assertEquals(1, AquariumGeometry.minRequiredHorizontalBlocks(50.0f));
        assertEquals(1, AquariumGeometry.minRequiredHeightBlocks(50.0f));
        assertEquals(3, AquariumGeometry.minRequiredHorizontalBlocks(150.0f));
        assertEquals(1, AquariumGeometry.minRequiredHeightBlocks(150.0f));
        assertEquals(4, AquariumGeometry.minRequiredHorizontalBlocks(220.0f));
        assertEquals(2, AquariumGeometry.minRequiredHeightBlocks(220.0f));
        assertEquals(6, AquariumGeometry.minRequiredHorizontalBlocks(350.0f));
        assertEquals(2, AquariumGeometry.minRequiredHeightBlocks(350.0f));
    }

    @Test
    void longFishNeedRoomToTurnInBothOrientations() {
        for (int width : new int[]{1, 3, 4}) {
            for (boolean rotate : new boolean[]{true, false}) {
                MockWorld world = new MockWorld();
                world.buildBoxTank(rotate ? width : 5, 2, rotate ? 5 : width, FishHabitat.WATER, false);
                var tank = AquariumGeometry.detect(world, new BlockPos(0, 0, -1), 11, 400);
                assertTrue(tank.valid());
                assertEquals(width >= 4, tank.canFitFish(300));
                assertFalse(tank.isOnShell(new BlockPos(-1, 0, -1)));
                assertTrue(tank.isOnShell(new BlockPos(0, 0, -1)));
            }
        }
    }
}
