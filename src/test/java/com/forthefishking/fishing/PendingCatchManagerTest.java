package com.forthefishking.fishing;

import com.forthefishking.core.FishTier;
import com.forthefishking.core.SpecimenData;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PendingCatchManagerTest {

    private static SpecimenData sampleSpecimen() {
        return new SpecimenData(
                new ResourceLocation("minecraft", "cod"),
                118.5f, 17450.0f, FishTier.FISH_KING, "LeosVitran", 10L,
                new ResourceLocation("minecraft", "ocean"), true
        );
    }

    @Test
    void consumeMatchingPreventsDoubleSubmissionAndSpoofing() {
        PendingCatchManager manager = new PendingCatchManager();
        UUID playerA = UUID.randomUUID();
        UUID playerB = UUID.randomUUID();
        UUID catchId = UUID.randomUUID();

        PendingCatch pending = new PendingCatch(catchId, playerA, null, sampleSpecimen(), 100L, 260L, 160);
        assertNull(manager.putPending(pending));

        assertTrue(manager.consumeMatching(playerB, catchId).isEmpty());
        assertTrue(manager.hasPending(playerA));

        assertTrue(manager.consumeMatching(playerA, UUID.randomUUID()).isEmpty());
        assertTrue(manager.hasPending(playerA));

        Optional<PendingCatch> first = manager.consumeMatching(playerA, catchId);
        assertTrue(first.isPresent());
        assertEquals(catchId, first.get().catchId());
        assertFalse(manager.hasPending(playerA));

        assertTrue(manager.consumeMatching(playerA, catchId).isEmpty());
    }

    @Test
    void drainExpiredRespectsExactExpirationTick() {
        PendingCatchManager manager = new PendingCatchManager();
        UUID player = UUID.randomUUID();
        PendingCatch pending = new PendingCatch(UUID.randomUUID(), player, null, sampleSpecimen(), 100L, 260L, 160);
        manager.putPending(pending);

        assertTrue(manager.drainExpired(259L).isEmpty());
        assertTrue(manager.hasPending(player));

        List<PendingCatch> expired = manager.drainExpired(260L);
        assertEquals(1, expired.size());
        assertEquals(pending.catchId(), expired.get(0).catchId());
        assertFalse(manager.hasPending(player));
    }

    @Test
    void overwritingPendingCatchReturnsPreviousForFallbackDelivery() {
        PendingCatchManager manager = new PendingCatchManager();
        UUID player = UUID.randomUUID();
        PendingCatch first = new PendingCatch(UUID.randomUUID(), player, null, sampleSpecimen(), 10L, 170L, 160);
        PendingCatch second = new PendingCatch(UUID.randomUUID(), player, null, sampleSpecimen(), 50L, 210L, 160);

        assertNull(manager.putPending(first));
        PendingCatch replaced = manager.putPending(second);
        assertNotNull(replaced);
        assertEquals(first.catchId(), replaced.catchId());

        assertTrue(manager.consumeMatching(player, first.catchId()).isEmpty());
        assertTrue(manager.consumeMatching(player, second.catchId()).isPresent());
    }

    @Test
    void biteHintTrackerConsumesOncePerHook() {
        BiteHintTracker tracker = new BiteHintTracker();
        tracker.recordPreRoll(77, 0.992, FishTier.FISH_KING, 1000L);

        OptionalDouble first = tracker.consumePercentileForHook(77);
        assertTrue(first.isPresent());
        assertEquals(0.992, first.getAsDouble(), 1e-6);

        assertTrue(tracker.consumePercentileForHook(77).isEmpty());

        tracker.recordPreRoll(88, 0.85, FishTier.LARGE, 1020L);
        tracker.clearForHook(88);
        assertTrue(tracker.consumePercentileForHook(88).isEmpty());
    }
}
