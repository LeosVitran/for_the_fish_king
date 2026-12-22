package com.forthefishking.fishing;

import com.forthefishking.client.render.TrophyEntityRenderer;
import com.forthefishking.config.ModClientConfig;
import com.forthefishking.core.FishTier;
import com.forthefishking.core.FishVariant;
import com.forthefishking.core.MountMaterial;
import com.forthefishking.core.SpecimenData;
import com.forthefishking.data.FishSpec;
import com.forthefishking.entity.SpecimenMountBounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Phase 4 stress & multiplayer anti-duplication audit suite.
 */
class Phase4StressAndSecurityTest {

    @Test
    void concurrentReplayAndExpirationNeverDuplicatesOrDropsPendingCatches() throws Exception {
        PendingCatchManager manager = new PendingCatchManager();
        int playerCount = 64;
        ExecutorService pool = Executors.newFixedThreadPool(8);

        try {
            for (int p = 0; p < playerCount; p++) {
                UUID playerId = UUID.randomUUID();
                UUID catchId = UUID.randomUUID();
                SpecimenData data = new SpecimenData(
                        ResourceLocation.withDefaultNamespace("cod"),
                        120.0f, 18500.0f, FishTier.FISH_KING, "Angler" + p, 1L,
                        ResourceLocation.withDefaultNamespace("ocean"), true, FishVariant.STARLIGHT
                );
                manager.putPending(new PendingCatch(catchId, playerId, ItemStack.EMPTY, data, 100L, 260L, 160));

                AtomicInteger deliveries = new AtomicInteger(0);
                CountDownLatch startGate = new CountDownLatch(1);
                List<Callable<Void>> racers = new ArrayList<>();

                // 6 racing duplicate decision packets + 2 racing server expiration sweeps
                for (int i = 0; i < 6; i++) {
                    racers.add(() -> {
                        startGate.await();
                        if (manager.consumeMatching(playerId, catchId).isPresent()) {
                            deliveries.incrementAndGet();
                        }
                        return null;
                    });
                }
                for (int i = 0; i < 2; i++) {
                    racers.add(() -> {
                        startGate.await();
                        List<PendingCatch> expired = manager.drainExpired(260L);
                        for (PendingCatch e : expired) {
                            if (e.playerUuid().equals(playerId)) {
                                deliveries.incrementAndGet();
                            }
                        }
                        return null;
                    });
                }

                List<Future<Void>> futures = new ArrayList<>();
                for (Callable<Void> task : racers) {
                    futures.add(pool.submit(task));
                }
                startGate.countDown();
                for (Future<Void> f : futures) {
                    f.get();
                }

                assertEquals(1, deliveries.get(),
                        "Exactly 1 delivery must occur under concurrent replay + expiration for player " + p);
                assertFalse(manager.hasPending(playerId));
            }
            assertEquals(0, manager.activePendingCount());
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void trophyHallSixtyMountWallComputesFastAndStaysWithinBounds() {
        Random rng = new Random(12345L);
        Direction[] dirs = {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};
        int mountCount = 60;
        int frames = 1000;

        float[] lengths = new float[mountCount];
        float[] modelSpans = new float[mountCount];
        BlockPos[] positions = new BlockPos[mountCount];
        Direction[] facings = new Direction[mountCount];

        for (int i = 0; i < mountCount; i++) {
            lengths[i] = 15.0f + rng.nextFloat() * 285.0f;
            modelSpans[i] = 0.30f + rng.nextFloat() * 2.10f;
            positions[i] = new BlockPos(i % 15, 65 + (i / 15) * 2, 0);
            facings[i] = dirs[i % dirs.length];
        }

        long startNs = System.nanoTime();
        double checksum = 0.0;
        for (int f = 0; f < frames; f++) {
            for (int i = 0; i < mountCount; i++) {
                float metricBlocks = FishSpec.computeMetricLengthBlocks(lengths[i]);
                float entityScale = TrophyEntityRenderer.computeNormalizedScale(lengths[i], modelSpans[i], 1.0f);
                AABB box = SpecimenMountBounds.computeWallBox(positions[i], facings[i], metricBlocks);
                AABB cull = SpecimenMountBounds.computeCullingBox(box);
                checksum += entityScale + cull.getXsize();
            }
        }
        long elapsedMs = (System.nanoTime() - startNs) / 1_000_000L;

        assertTrue(checksum > 0.0);
        // 60,000 mount evaluations should complete well under 500 ms on any modern CPU
        assertTrue(elapsedMs < 500, "60-mount 1000-frame benchmark took too long: " + elapsedMs + " ms");
    }

    @Test
    void lodConfigAndPrecachedMountLocationsAreValid() {
        assertEquals(32, ModClientConfig.ENTITY_TROPHY_LOD_DISTANCE.getDefault());
        for (MountMaterial mat : MountMaterial.values()) {
            assertNotNull(mat.modelLocation());
            assertEquals(mat.modelPath(), mat.modelLocation().toString());
        }
    }
}
