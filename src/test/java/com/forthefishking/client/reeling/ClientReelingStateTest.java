package com.forthefishking.client.reeling;

import com.forthefishking.core.FishTier;
import com.forthefishking.fishing.reeling.FishBehaviorState;
import com.forthefishking.network.S2CReelingStatePayload;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ClientReelingStateTest {
    private static void sync(int hookId, boolean active) {
        ClientReelingState.onStatePayload(new S2CReelingStatePayload(hookId, active, 0, 1, 10,
                40, 0, FishBehaviorState.RESTING, 0, 0, FishTier.COMMON));
    }

    @AfterEach
    void reset() {
        ClientReelingState.clear();
    }

    @Test
    void heldUseStaysBlockedUntilReleaseEvenAfterServerGuardEnds() {
        sync(7, true);
        sync(8, false);
        assertTrue(ClientReelingState.isLocalPlayerReeling());
        sync(7, false);
        assertFalse(ClientReelingState.isLocalPlayerReeling());
        for (int i = 0; i < 60; i++) {
            ClientReelingState.updateReleaseGuard(true);
            assertTrue(ClientReelingState.shouldBlockRodRightClick());
        }
        ClientReelingState.updateReleaseGuard(false);
        assertFalse(ClientReelingState.shouldBlockRodRightClick());
    }

    @Test
    void missingHookEndsSessionEvenWhileHeartbeatsArrive() {
        for (int tick = 0; tick <= 10; tick++) {
            sync(7, true);
            assertEquals(tick < 10, ClientReelingState.checkSession(false));
        }
        assertFalse(ClientReelingState.isLocalPlayerReeling());
        assertTrue(ClientReelingState.shouldBlockRodRightClick());
    }

    @Test
    void lostHeartbeatEndsSessionEvenIfHookIsStillVisible() {
        sync(7, true);
        for (int i = 0; i < 80; i++) assertTrue(ClientReelingState.checkSession(true));
        assertFalse(ClientReelingState.checkSession(true));
        assertFalse(ClientReelingState.isLocalPlayerReeling());
    }
}
