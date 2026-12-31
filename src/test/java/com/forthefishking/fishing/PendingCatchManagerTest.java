package com.forthefishking.fishing;

import com.forthefishking.core.FishTier;
import com.forthefishking.core.SpecimenData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PendingCatchManagerTest {

    private static SpecimenData sampleSpecimen() {
        return new SpecimenData(
                ResourceLocation.withDefaultNamespace("cod"),
                118.5f, 17450.0f, FishTier.FISH_KING, "LeosVitran", 10L,
                ResourceLocation.withDefaultNamespace("ocean"), true
        );
    }

    @Test
    void consumeMatchingPreventsDoubleSubmissionAndSpoofing() {
        PendingCatchManager manager = new PendingCatchManager();
        UUID playerA = UUID.randomUUID();
        UUID playerB = UUID.randomUUID();
        UUID catchId = UUID.randomUUID();

        PendingCatch pending = new PendingCatch(catchId, playerA, ItemStack.EMPTY, sampleSpecimen(), 100L, 260L, 160);
        assertNull(manager.putPending(pending));

        // Wrong player UUID cannot steal/consume Player A's catch
        assertTrue(manager.consumeMatching(playerB, catchId).isEmpty());
        assertTrue(manager.hasPending(playerA));

        // Wrong catchId is rejected without removing active record
        assertTrue(manager.consumeMatching(playerA, UUID.randomUUID()).isEmpty());
        assertTrue(manager.hasPending(playerA));

        // Valid one-time token consumes atomically
        Optional<PendingCatch> first = manager.consumeMatching(playerA, catchId);
        assertTrue(first.isPresent());
        assertEquals(catchId, first.get().catchId());
        assertFalse(manager.hasPending(playerA));

        // Duplicate replay packet is rejected
        assertTrue(manager.consumeMatching(playerA, catchId).isEmpty());
    }

    @Test
    void drainExpiredRespectsExactExpirationTick() {
        PendingCatchManager manager = new PendingCatchManager();
        UUID player = UUID.randomUUID();
        PendingCatch pending = new PendingCatch(UUID.randomUUID(), player, ItemStack.EMPTY, sampleSpecimen(), 100L, 260L, 160);
        manager.putPending(pending);

        assertTrue(manager.drainExpired(259L).isEmpty());
        assertTrue(manager.hasPending(player));

        List<PendingCatch> expired = manager.drainExpired(260L);
        assertEquals(1, expired.size());
        assertEquals(pending.catchId(), expired.getFirst().catchId());
        assertFalse(manager.hasPending(player));
    }

    @Test
    void overwritingPendingCatchReturnsPreviousForFallbackDelivery() {
        PendingCatchManager manager = new PendingCatchManager();
        UUID player = UUID.randomUUID();
        PendingCatch first = new PendingCatch(UUID.randomUUID(), player, ItemStack.EMPTY, sampleSpecimen(), 10L, 170L, 160);
        PendingCatch second = new PendingCatch(UUID.randomUUID(), player, ItemStack.EMPTY, sampleSpecimen(), 50L, 210L, 160);

        assertNull(manager.putPending(first));
        PendingCatch replaced = manager.putPending(second);
        assertNotNull(replaced);
        assertEquals(first.catchId(), replaced.catchId());

        // First catchId is now invalidated; only second is active
        assertTrue(manager.consumeMatching(player, first.catchId()).isEmpty());
        assertTrue(manager.consumeMatching(player, second.catchId()).isPresent());
    }

    @Test
    void biteHintTrackerConsumesOncePerHook() {
        BiteHintTracker tracker = new BiteHintTracker();
        CatchRoll first = tracker.getOrCreate(77, null, 2);
        assertSame(first, tracker.getOrCreate(77, null, 0));
        assertSame(first, tracker.take(77, null));
        assertNotSame(first, tracker.take(77, null));

        CatchRoll discarded = tracker.getOrCreate(88, null, 0);
        tracker.clearForHook(88);
        assertNotSame(discarded, tracker.take(88, null));
    }
}
