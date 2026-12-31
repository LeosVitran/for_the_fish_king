package com.forthefishking.fishing.reeling;

import com.forthefishking.config.ModClientConfig;
import com.forthefishking.config.ModServerConfig;
import com.forthefishking.core.FishTier;
import com.forthefishking.core.FishVariant;
import com.forthefishking.network.C2SReelingInputPayload;
import com.forthefishking.network.S2CReelingOutcomePayload;
import com.forthefishking.network.S2CReelingStatePayload;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.world.InteractionHand;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ReelingPhysicsTest {

    @Test
    void smallAndCommonFishStayInWhiteLineAndLandQuicklyWhenHoldingRightClick() {
        for (FishTier tier : new FishTier[]{FishTier.TINY, FishTier.COMMON}) {
            ReelingProfile profile = ReelingProfile.create(
                    tier, 850.0f, FishVariant.NORMAL, 10.0,
                    0, 0, 0, 40.0, 1.0
            );
            assertTrue(profile.isSmallWhiteLineFish(), tier + " should be white-line only");

            Random rng = new Random(12345L + tier.ordinal());
            ReelingPhysics.State state = ReelingPhysics.State.initial(profile, 0.0f, rng);

            ReelingPhysics.StepResult result = ReelingPhysics.StepResult.ONGOING;
            float peakTension = 0.0f;
            int ticks = 0;

            while (result == ReelingPhysics.StepResult.ONGOING && ticks < 200) {
                result = ReelingPhysics.step(state, new ReelingPhysics.Input(true, 0.0f, 0.0, 10.0), profile, rng);
                peakTension = Math.max(peakTension, state.tension);
                ticks++;
            }

            assertEquals(ReelingPhysics.StepResult.CAUGHT, result, tier + " must land cleanly");
            assertTrue(peakTension < ReelingPhysics.YELLOW_THRESHOLD,
                    tier + " must stay strictly in white-line zone, peak=" + peakTension);
            assertTrue(ticks >= 20 && ticks <= 85,
                    tier + " should land swiftly (1.0s-4.25s), got ticks=" + ticks);
        }
    }

    @Test
    void blindlyHoldingRightClickOnLargeOrKingFishSnapsInsteadOfEasyLanding() {
        for (FishTier tier : new FishTier[]{FishTier.LARGE, FishTier.GIANT, FishTier.FISH_KING}) {
            ReelingProfile profile = ReelingProfile.create(
                    tier, tier == FishTier.LARGE ? 6500.0f : 32000.0f, FishVariant.NORMAL, 18.0,
                    0, 0, 0, 40.0, 1.0
            );
            Random rng = new Random(31415L + tier.ordinal());
            ReelingPhysics.State state = ReelingPhysics.State.initial(profile, 0.0f, rng);

            ReelingPhysics.StepResult result = ReelingPhysics.StepResult.ONGOING;
            int ticks = 0;
            while (result == ReelingPhysics.StepResult.ONGOING && ticks < 400) {
                result = ReelingPhysics.step(state, new ReelingPhysics.Input(true, 0.0f, 0.0, 18.0), profile, rng);
                ticks++;
            }

            assertEquals(ReelingPhysics.StepResult.SNAPPED, result,
                    "Blindly holding right-click on " + tier + " must snap instead of letting player cheese it");
        }
    }

    @Test
    void unbreakingExtendsRedLineOverstressBuffer() {
        ReelingProfile unenchanted = ReelingProfile.create(
                FishTier.FISH_KING, 42000.0f, FishVariant.NORMAL, 22.0,
                0, 0, 0, 40.0, 1.0
        );
        ReelingProfile unbreaking3 = ReelingProfile.create(
                FishTier.FISH_KING, 42000.0f, FishVariant.NORMAL, 22.0,
                3, 0, 0, 40.0, 1.0
        );
        assertTrue(unbreaking3.maxOverstressTicks() > unenchanted.maxOverstressTicks(),
                "Unbreaking III must grant a longer red-line overstress buffer");
    }

    @Test
    void releasingRightClickDrainsTensionSmoothlyEvenDuringThrashing() {
        ReelingProfile king = ReelingProfile.create(
                FishTier.FISH_KING, 45000.0f, FishVariant.CELESTIAL, 20.0,
                0, 0, 0, 40.0, 1.0
        );
        Random rng = new Random(77L);
        ReelingPhysics.State state = ReelingPhysics.State.initial(king, 0.0f, rng);
        state.behavior = FishBehaviorState.THRASHING;
        state.stateTimerTicks = 60;
        state.tension = 0.94f;

        for (int i = 0; i < 20; i++) {
            ReelingPhysics.StepResult res = ReelingPhysics.step(
                    state, new ReelingPhysics.Input(false, 0.0f, 0.0, 20.0), king, rng);
            assertNotEquals(ReelingPhysics.StepResult.SNAPPED, res, "Releasing reel must never snap line");
        }
        assertTrue(state.tension < 0.65f && state.tension > 0.45f,
                "Tension should drain smoothly over 1.0s (not instant cliff), got " + state.tension);
    }

    @Test
    void energeticBigFishTriggersNearShoreDashInsteadOfInstantCheese() {
        ReelingProfile large = ReelingProfile.create(
                FishTier.LARGE, 5500.0f, FishVariant.NORMAL, 15.0,
                0, 0, 0, 40.0, 1.0
        );
        Random rng = new Random(888L);
        ReelingPhysics.State state = ReelingPhysics.State.initial(large, 0.0f, rng);
        state.behavior = FishBehaviorState.RESTING;
        state.stateTimerTicks = 40;
        state.distance = 4.5f; // Close to shore while still fresh (>24% stamina)
        state.stamina = large.maxStamina() * 0.70f;

        ReelingPhysics.step(state, new ReelingPhysics.Input(true, 0.0f, 0.0, 5.0), large, rng);
        assertEquals(FishBehaviorState.THRASHING, state.behavior,
                "Fresh big fish dragged close to shore must panic and dash back out");
        assertTrue(state.enteredThrashThisTick);
    }

    @Test
    void directionalCounterPullGeometryGivesLeverageOnOppositeSideOnly() {
        float counterLeft = ReelingPhysics.computeCounterBonus(0.0, 10.0, -40.0f, +1);
        float sameSideRight = ReelingPhysics.computeCounterBonus(0.0, 10.0, +40.0f, +1);
        float straightAhead = ReelingPhysics.computeCounterBonus(0.0, 10.0, 0.0f, +1);

        assertTrue(counterLeft > 0.75f, "Aiming opposite to fish pull must yield strong counter bonus, got " + counterLeft);
        assertEquals(0.0f, sameSideRight, 1.0e-5f, "Pulling in the same direction as fish must yield 0 bonus");
        assertEquals(0.0f, straightAhead, 1.0e-5f, "Looking straight at bobber must yield 0 lateral bonus");

        float counterRight = ReelingPhysics.computeCounterBonus(0.0, 10.0, +40.0f, -1);
        assertTrue(counterRight > 0.75f, "Aiming right against left-pulling fish must yield strong bonus");
    }

    @Test
    void lettingFishRunBeyondMaxDistanceTriggersEscape() {
        ReelingProfile giant = ReelingProfile.create(
                FishTier.GIANT, 25000.0f, FishVariant.NORMAL, 22.0,
                0, 0, 0, 30.0, 1.0
        );
        Random rng = new Random(55L);
        ReelingPhysics.State state = ReelingPhysics.State.initial(giant, 0.0f, rng);
        state.behavior = FishBehaviorState.THRASHING;
        state.stateTimerTicks = 400;
        state.distance = 27.0f;

        ReelingPhysics.StepResult result = ReelingPhysics.StepResult.ONGOING;
        for (int i = 0; i < 120 && result == ReelingPhysics.StepResult.ONGOING; i++) {
            result = ReelingPhysics.step(state, new ReelingPhysics.Input(false, 0.0f, 0.0, 20.0), giant, rng);
        }
        assertEquals(ReelingPhysics.StepResult.ESCAPED, result, "Running past maxDistance must trigger ESCAPED");
    }

    @Test
    void skilledPlayerHasSubstantialTacticalDuelForLargeGiantAndFishKing() {
        // Verify realistic tactical fight durations across all three big tiers
        int largeTicks = simulateSkilledFight(FishTier.LARGE, 5500.0f, 16.0, 0, 1001L);
        int giantTicks = simulateSkilledFight(FishTier.GIANT, 18000.0f, 20.0, 1, 2002L);
        int kingTicks = simulateSkilledFight(FishTier.FISH_KING, 38000.0f, 23.0, 1, 3003L);

        assertTrue(largeTicks >= 160 && largeTicks <= 420,
                "LARGE fish should be an engaging 8s-21s duel, got " + (largeTicks / 20.0) + "s");
        assertTrue(giantTicks >= 260 && giantTicks <= 640,
                "GIANT fish should be a 13s-32s duel, got " + (giantTicks / 20.0) + "s");
        assertTrue(kingTicks >= 400 && kingTicks <= 900,
                "FISH_KING should be an epic 20s-45s duel, got " + (kingTicks / 20.0) + "s");
        assertTrue(kingTicks > giantTicks && giantTicks > largeTicks,
                "Fight duration must clearly escalate LARGE < GIANT < FISH_KING");
    }

    private static int simulateSkilledFight(FishTier tier, float weightGrams, double castDist, int enchLevel, long seed) {
        ReelingProfile profile = ReelingProfile.create(
                tier, weightGrams, FishVariant.NORMAL, castDist,
                enchLevel, enchLevel, enchLevel, 40.0, 1.0
        );
        Random rng = new Random(seed);
        ReelingPhysics.State state = ReelingPhysics.State.initial(profile, (float) (Math.PI / 2.0), rng);

        ReelingPhysics.StepResult result = ReelingPhysics.StepResult.ONGOING;
        int ticks = 0;
        while (result == ReelingPhysics.StepResult.ONGOING && ticks < 1200) {
            // Skilled angler: feather in yellow (hold below 0.74, release above 0.78), release on red thrash, counter-aim
            boolean holdReel;
            if (state.tension >= 0.78f) {
                holdReel = false;
            } else if (state.behavior == FishBehaviorState.THRASHING && state.tension >= 0.60f) {
                holdReel = false;
            } else {
                holdReel = true;
            }
            float counterYaw = state.lateralSign > 0 ? -42.0f : (state.lateralSign < 0 ? 42.0f : 0.0f);
            result = ReelingPhysics.step(state, new ReelingPhysics.Input(holdReel, counterYaw, 0.0, 18.0), profile, rng);
            ticks++;
        }
        assertEquals(ReelingPhysics.StepResult.CAUGHT, result,
                "Skilled angler must be able to land " + tier + " reliably (ended with " + result + " at t=" + (ticks / 20.0) + "s)");
        return ticks;
    }

    @Test
    void reelingNetworkPayloadsRoundTripCleanly() {
        S2CReelingStatePayload stateIn = new S2CReelingStatePayload(
                42, true, 0.73f, 0.45f, 16.5f, 40.0f, 0.25f,
                FishBehaviorState.PULLING, -1, 0.82f, FishTier.GIANT
        );
        ByteBuf buf1 = Unpooled.buffer();
        S2CReelingStatePayload.STREAM_CODEC.encode(buf1, stateIn);
        assertEquals(stateIn, S2CReelingStatePayload.STREAM_CODEC.decode(buf1));

        S2CReelingOutcomePayload outcomeIn = new S2CReelingOutcomePayload(ReelingOutcome.SNAPPED, FishTier.FISH_KING);
        ByteBuf buf2 = Unpooled.buffer();
        S2CReelingOutcomePayload.STREAM_CODEC.encode(buf2, outcomeIn);
        assertEquals(outcomeIn, S2CReelingOutcomePayload.STREAM_CODEC.decode(buf2));

        C2SReelingInputPayload inputIn = new C2SReelingInputPayload(42, true, -37.5f, 12.25f, false);
        ByteBuf buf3 = Unpooled.buffer();
        C2SReelingInputPayload.STREAM_CODEC.encode(buf3, inputIn);
        assertEquals(inputIn, C2SReelingInputPayload.STREAM_CODEC.decode(buf3));
    }

    @Test
    void reelingConfigDefaultsMatchAgreedDesign() {
        assertEquals(ModServerConfig.ReelingMode.AUTO, ModServerConfig.REELING_MODE.getDefault());
        assertEquals(40.0, ModServerConfig.MAX_LINE_DISTANCE.getDefault());
        assertEquals(1.0, ModServerConfig.REELING_DIFFICULTY_SCALE.getDefault());
        assertFalse(ModServerConfig.SKIP_REELING_FOR_TINY_AND_COMMON.getDefault());
        assertEquals(ModClientConfig.ReelingHudStyle.MINIMAL, ModClientConfig.REELING_HUD_STYLE.getDefault());
    }

    @Test
    void postReelingRecastGuardProtectsPendingCatchFromLeftoverRightClick() {
        java.util.UUID playerId = java.util.UUID.randomUUID();
        ReelingManager.INSTANCE.clearAll();
        assertFalse(ReelingManager.INSTANCE.isInRecastGuard(playerId, 100L));

        ReelingManager.INSTANCE.markRecastGuard(playerId, 100L);
        assertTrue(ReelingManager.INSTANCE.isInRecastGuard(playerId, 100L));
        assertTrue(ReelingManager.INSTANCE.isInRecastGuard(playerId, 100L + ReelingManager.POST_REELING_RECAST_GUARD_TICKS - 1));
        assertFalse(ReelingManager.INSTANCE.isInRecastGuard(playerId, 100L + ReelingManager.POST_REELING_RECAST_GUARD_TICKS));
        ReelingManager.INSTANCE.clearAll();
    }

    @Test
    void everySupportedLineLengthLeavesRoomForFirstPull() {
        for (int cap = 20; cap <= 64; cap++) {
            for (FishVariant variant : new FishVariant[]{FishVariant.NORMAL, FishVariant.CELESTIAL}) {
                ReelingProfile profile = ReelingProfile.create(FishTier.FISH_KING, 38000,
                        variant, 32, 0, 0, 0, cap, 1);
                assertTrue(profile.initialDistance() > 0 && profile.initialDistance() < cap);
                Random random = new Random(42);
                var state = ReelingPhysics.State.initial(profile, 0, random);
                assertEquals(ReelingPhysics.StepResult.ONGOING,
                        ReelingPhysics.step(state, new ReelingPhysics.Input(true, 0, 0, 18), profile, random));
            }
        }
    }

    private static ReelingSession newSession() {
        return new ReelingSession(UUID.randomUUID(), 1, InteractionHand.MAIN_HAND, false, List.of(),
                ReelingProfile.create(FishTier.COMMON, 1000, FishVariant.NORMAL, 10, 0, 0, 0, 40, 1), 0, 0);
    }

    @Test
    void releasedInputHeartbeatsStillExpireAndReelingResetsCounter() {
        var session = newSession();
        for (int i = 0; i < 599; i++) {
            session.updateInput(false, 0, 0, false);
            assertFalse(session.advanceInput(0, 600));
        }
        session.updateInput(true, 0, 0, false);
        assertFalse(session.advanceInput(0, 600));
        for (int i = 1; i <= 600; i++) {
            session.updateInput(false, 0, 0, false);
            assertEquals(i == 600, session.advanceInput(0, 600));
        }
    }

    @Test
    void lostOrInvalidInputStopsHoldingThenTimesOut() {
        var session = newSession();
        for (int i = 1; i <= 110; i++) {
            session.updateInput(true, Float.NaN, 0, true);
            session.updateInput(true, 0, Float.POSITIVE_INFINITY, true);
            assertFalse(session.isAbortRequested());
            assertEquals(i == 110, session.advanceInput(0, 100));
        }
    }
}
