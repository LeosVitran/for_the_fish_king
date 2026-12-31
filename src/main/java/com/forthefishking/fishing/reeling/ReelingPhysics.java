package com.forthefishking.fishing.reeling;

import java.util.Random;

/**
 * Pure, deterministic-steppable 3D line-tension physics engine.
 * <p>
 * Key gameplay dynamics:
 * <ul>
 *   <li>Smooth, readable tension inertia so players can genuinely feather right-click in the yellow zone
 *       and react cleanly to red-line surges instead of instant binary spikes.</li>
 *   <li>Stamina-gated reeling on Large+ fish: while the fish still has stamina, pulling/thrashing strongly
 *       resists incoming line (and thrashing strips line back out), rewarding directional counter-pulling
 *       and yellow-zone stamina attrition before landing.</li>
 *   <li>Near-shore dash: energetic big fish refuse to be dragged straight onto shore early and bolt back
 *       toward deeper water if pulled close while still fresh.</li>
 * </ul>
 */
public final class ReelingPhysics {
    public static final float DT = 0.05f; // 20 TPS

    public static final float YELLOW_THRESHOLD = 0.50f;
    public static final float RED_THRESHOLD = 0.80f;
    public static final float OVERSTRESS_THRESHOLD = 0.95f;
    public static final float OVERSTRESS_RECOVERY_THRESHOLD = 0.86f;

    private ReelingPhysics() {}

    public static final class State {
        public float tension;
        public float stamina;
        public float distance;
        public int overstressTicks;
        public FishBehaviorState behavior;
        public int stateTimerTicks;
        /** World horizontal swim direction angle in radians (0 = +X, pi/2 = +Z). */
        public float swimAngleRad;
        /** -1 = swimming left relative to player->hook axis, +1 = right, 0 = straight/resting. */
        public int lateralSign;
        public boolean usedFinalRun;
        public int nearShoreDashCooldown;
        public float lastCounterBonus;
        public int elapsedTicks;
        /** True on the exact tick a fish transitions into THRASHING (for sound/splash triggers). */
        public boolean enteredThrashThisTick;

        public static State initial(ReelingProfile profile, float initialHookAngleRad, Random rng) {
            State s = new State();
            s.tension = profile.hasOpeningBurst() ? 0.44f : (profile.isSmallWhiteLineFish() ? 0.14f : 0.24f);
            s.stamina = profile.maxStamina();
            s.distance = profile.initialDistance();
            s.overstressTicks = 0;
            s.lateralSign = rng.nextBoolean() ? 1 : -1;
            s.usedFinalRun = false;
            s.nearShoreDashCooldown = 0;
            s.elapsedTicks = 0;

            if (profile.hasOpeningBurst()) {
                // Fish King opens with a dramatic initial surge to immediately announce itself
                s.behavior = FishBehaviorState.THRASHING;
                s.stateTimerTicks = 32;
                s.enteredThrashThisTick = true;
            } else if (profile.isSmallWhiteLineFish()) {
                s.behavior = FishBehaviorState.RESTING;
                s.stateTimerTicks = 120;
            } else {
                s.behavior = FishBehaviorState.PULLING;
                s.stateTimerTicks = randomRange(rng, profile.minPullTicks(), profile.maxPullTicks());
            }

            s.swimAngleRad = computeSwimAngle(initialHookAngleRad, s.behavior, s.lateralSign);
            return s;
        }
    }

    public record Input(
            boolean reelingHeld,
            float playerYawDeg,
            double hookDx,
            double hookDz
    ) {}

    public enum StepResult {
        ONGOING,
        CAUGHT,
        SNAPPED,
        ESCAPED
    }

    /**
     * Advances the reeling simulation by one server tick (0.05s).
     */
    public static StepResult step(State state, Input input, ReelingProfile profile, Random rng) {
        state.elapsedTicks++;
        state.enteredThrashThisTick = false;
        if (state.nearShoreDashCooldown > 0) {
            state.nearShoreDashCooldown--;
        }

        float hookAngleRad = (float) Math.atan2(input.hookDz(), input.hookDx());

        // 1. Update behavior phase transitions (including near-shore dash & final run)
        updateBehaviorPhase(state, profile, hookAngleRad, rng);

        // 2. Compute directional counter-pull bonus [0.0, 1.0]
        float counterBonus = computeCounterBonus(
                input.hookDx(), input.hookDz(),
                input.playerYawDeg(),
                state.behavior == FishBehaviorState.RESTING || state.behavior == FishBehaviorState.EXHAUSTED
                        ? 0 : state.lateralSign
        );
        state.lastCounterBonus = counterBonus;

        // 3. Effective fish pull force for current state
        float fishForce = computeFishPullForce(state.behavior, profile);
        float staminaRatio = profile.maxStamina() > 0.0f ? clamp(state.stamina / profile.maxStamina(), 0.0f, 1.0f) : 0.0f;

        // 4. Smooth, readable tension dynamics (slower ramp -> wider yellow-zone tactical window)
        if (profile.isSmallWhiteLineFish()) {
            // Guaranteed white-line safe zone for TINY / COMMON fish so holding right-click always reels cleanly
            if (input.reelingHeld()) {
                float targetTension = 0.24f + 0.14f * (state.behavior == FishBehaviorState.PULLING ? 1.0f : 0.3f);
                state.tension += (targetTension - state.tension) * 0.20f;
            } else {
                state.tension = Math.max(0.0f, state.tension - 0.65f * DT);
            }
            state.tension = clamp(state.tension, 0.0f, 0.44f);
            state.overstressTicks = 0;
        } else {
            if (input.reelingHeld()) {
                float tensionDeltaPerSec = switch (state.behavior) {
                    case EXHAUSTED -> (0.30f - state.tension) * 1.6f; // Gently settles in white line
                    case RESTING -> state.tension < 0.42f ? 0.11f : (0.42f - state.tension) * 1.4f;
                    case PULLING -> (0.14f + 0.36f * fishForce) * (1.0f - 0.34f * counterBonus);
                    case THRASHING -> (0.28f + 0.56f * fishForce) * (1.0f - 0.26f * counterBonus);
                };
                state.tension += tensionDeltaPerSec * DT;
            } else {
                // Smooth slack release: always drains tension cleanly, even during violent red-line thrashing
                float drainPerSec = switch (state.behavior) {
                    case THRASHING -> 0.36f;
                    case PULLING -> 0.44f;
                    case RESTING, EXHAUSTED -> 0.56f;
                };
                state.tension -= drainPerSec * DT;
            }
            state.tension = clamp(state.tension, 0.0f, 1.0f);

            // Overstress snap grace buffer
            if (state.tension >= OVERSTRESS_THRESHOLD) {
                state.overstressTicks++;
                if (state.overstressTicks >= profile.maxOverstressTicks()) {
                    return StepResult.SNAPPED;
                }
            } else if (state.tension < OVERSTRESS_RECOVERY_THRESHOLD && state.overstressTicks > 0) {
                state.overstressTicks = Math.max(0, state.overstressTicks - 2);
            }
        }

        // 5. Fish stamina attrition (heavily rewards yellow-zone control + counter-pulling)
        boolean inSweetSpot = state.tension >= YELLOW_THRESHOLD && state.tension <= 0.82f;
        float staminaDrain = 0.0f;
        if (input.reelingHeld()) {
            staminaDrain += 7.2f * (1.0f + 0.48f * counterBonus) * (inSweetSpot ? 1.40f : 1.0f);
        }
        // Sprinting burns the fish's own energy, especially when countered by rod leverage
        if (state.behavior == FishBehaviorState.THRASHING) {
            staminaDrain += 5.5f + 5.5f * counterBonus;
        } else if (state.behavior == FishBehaviorState.PULLING && counterBonus > 0.15f) {
            staminaDrain += 2.6f * counterBonus;
        }
        state.stamina = Math.max(0.0f, state.stamina - staminaDrain * DT);

        // Trigger exhaustion once stamina runs dry
        if (state.stamina <= 0.0f && state.behavior != FishBehaviorState.EXHAUSTED) {
            state.behavior = FishBehaviorState.EXHAUSTED;
            state.lateralSign = 0;
            state.stateTimerTicks = 240;
        }

        // 6. Stamina-gated virtual distance dynamics
        float reelInRate = 0.0f;
        if (input.reelingHeld()) {
            if (profile.isSmallWhiteLineFish()) {
                reelInRate = profile.reelSpeedBlocksPerSec() * 0.92f;
            } else {
                // Energetic big fish strongly resist being dragged in until worn down
                float vigorFactor = 0.45f + 0.55f * staminaRatio;
                float phaseGain = switch (state.behavior) {
                    case EXHAUSTED -> 1.12f;
                    case RESTING -> 0.58f + 0.30f * (1.0f - staminaRatio);
                    case PULLING -> (0.20f + 0.30f * (1.0f - staminaRatio) + 0.18f * counterBonus) / vigorFactor * 0.72f;
                    case THRASHING -> 0.06f;
                };
                reelInRate = profile.reelSpeedBlocksPerSec() * clamp(phaseGain, 0.05f, 1.15f);
            }
        }

        float fishRunRate = computeFishRunRate(state.behavior, profile, staminaRatio, input.reelingHeld(), counterBonus);
        state.distance += (fishRunRate - reelInRate) * DT;

        if (state.distance <= ReelingProfile.LANDING_DISTANCE) {
            state.distance = ReelingProfile.LANDING_DISTANCE;
            return StepResult.CAUGHT;
        }
        if (state.distance >= profile.maxDistance()) {
            state.distance = profile.maxDistance();
            return StepResult.ESCAPED;
        }

        return StepResult.ONGOING;
    }

    /**
     * Computes directional counter-pull alignment bonus in [0.0, 1.0].
     * When the fish pulls laterally left (-1) or right (+1) relative to the player->hook line,
     * aiming the camera / rod toward the opposite horizontal side grants counter-leverage.
     */
    public static float computeCounterBonus(double hookDx, double hookDz, float playerYawDeg, int fishLateralSign) {
        if (fishLateralSign == 0) {
            return 0.0f;
        }
        double horizLen = Math.hypot(hookDx, hookDz);
        if (horizLen < 1.0e-4) {
            return 0.0f;
        }

        double hx = hookDx / horizLen;
        double hz = hookDz / horizLen;

        // Horizontal right vector R = H x (0, 1, 0) = (-hz, hx) in Minecraft XZ coordinates
        double rx = -hz;
        double rz = hx;

        // Minecraft player look direction from yaw: lx = -sin(yaw), lz = cos(yaw)
        double yawRad = Math.toRadians(playerYawDeg);
        double lx = -Math.sin(yawRad);
        double lz = Math.cos(yawRad);

        double playerLat = lx * rx + lz * rz;
        if (playerLat * fishLateralSign >= 0.0) {
            return 0.0f;
        }

        double absLat = Math.abs(playerLat);
        if (absLat < 0.14) {
            return 0.0f;
        }
        return (float) clamp((absLat - 0.14) / 0.50, 0.0, 1.0);
    }

    private static void updateBehaviorPhase(State state, ReelingProfile profile, float hookAngleRad, Random rng) {
        if (state.behavior == FishBehaviorState.EXHAUSTED) {
            state.swimAngleRad = hookAngleRad;
            return;
        }

        float staminaRatio = profile.maxStamina() > 0.0f ? (state.stamina / profile.maxStamina()) : 0.0f;

        // Near-shore dash: an energetic big fish panics when dragged close to the bank and bolts back out
        if (!profile.isSmallWhiteLineFish()
                && state.nearShoreDashCooldown <= 0
                && state.distance <= ReelingProfile.NEAR_SHORE_DASH_DISTANCE
                && staminaRatio > 0.24f
                && state.behavior != FishBehaviorState.THRASHING) {
            state.nearShoreDashCooldown = 80; // At least 4s before another shore panic
            state.behavior = FishBehaviorState.THRASHING;
            state.lateralSign = rng.nextBoolean() ? 1 : -1;
            state.stateTimerTicks = randomRange(rng, profile.minThrashTicks(), profile.maxThrashTicks());
            state.enteredThrashThisTick = true;
            state.swimAngleRad = computeSwimAngle(hookAngleRad, state.behavior, state.lateralSign);
            return;
        }

        // Giant / Fish King "Final Run" desperate surge when dropping below 24% stamina
        if (profile.hasFinalRun()
                && !state.usedFinalRun
                && state.stamina > 0.0f
                && staminaRatio <= 0.24f
                && state.behavior != FishBehaviorState.THRASHING) {
            state.usedFinalRun = true;
            state.behavior = FishBehaviorState.THRASHING;
            state.lateralSign = rng.nextBoolean() ? 1 : -1;
            state.stateTimerTicks = randomRange(rng, profile.minThrashTicks(), profile.maxThrashTicks());
            state.enteredThrashThisTick = true;
            state.swimAngleRad = computeSwimAngle(hookAngleRad, state.behavior, state.lateralSign);
            return;
        }

        state.stateTimerTicks--;
        if (state.stateTimerTicks > 0) {
            state.swimAngleRad = computeSwimAngle(hookAngleRad, state.behavior, state.lateralSign);
            return;
        }

        if (profile.isSmallWhiteLineFish()) {
            if (state.behavior == FishBehaviorState.RESTING) {
                state.behavior = FishBehaviorState.PULLING;
                state.lateralSign = rng.nextBoolean() ? 1 : -1;
                state.stateTimerTicks = randomRange(rng, profile.minPullTicks(), profile.maxPullTicks());
            } else {
                state.behavior = FishBehaviorState.RESTING;
                state.lateralSign = 0;
                state.stateTimerTicks = randomRange(rng, profile.minRestTicks(), profile.maxRestTicks());
            }
            state.swimAngleRad = computeSwimAngle(hookAngleRad, state.behavior, state.lateralSign);
            return;
        }

        switch (state.behavior) {
            case RESTING -> {
                state.behavior = FishBehaviorState.PULLING;
                state.lateralSign = rng.nextBoolean() ? 1 : -1;
                state.stateTimerTicks = randomRange(rng, profile.minPullTicks(), profile.maxPullTicks());
            }
            case PULLING -> {
                if (profile.canThrash() && rng.nextFloat() < profile.thrashChance()) {
                    state.behavior = FishBehaviorState.THRASHING;
                    if (rng.nextFloat() < 0.65f) {
                        state.lateralSign = -state.lateralSign;
                    }
                    if (state.lateralSign == 0) {
                        state.lateralSign = rng.nextBoolean() ? 1 : -1;
                    }
                    state.stateTimerTicks = randomRange(rng, profile.minThrashTicks(), profile.maxThrashTicks());
                    state.enteredThrashThisTick = true;
                } else {
                    state.behavior = FishBehaviorState.RESTING;
                    state.lateralSign = 0;
                    state.stateTimerTicks = randomRange(rng, profile.minRestTicks(), profile.maxRestTicks());
                }
            }
            case THRASHING -> {
                // Guaranteed breathing window after a red-line burst so the angler can reclaim line
                state.behavior = FishBehaviorState.RESTING;
                state.lateralSign = 0;
                state.stateTimerTicks = randomRange(rng, profile.minRestTicks(), profile.maxRestTicks());
            }
            case EXHAUSTED -> {
                state.lateralSign = 0;
                state.stateTimerTicks = 240;
            }
        }

        state.swimAngleRad = computeSwimAngle(hookAngleRad, state.behavior, state.lateralSign);
    }

    private static float computeFishPullForce(FishBehaviorState behavior, ReelingProfile profile) {
        float effectiveBase = profile.basePullForce() * profile.luckTensionReduction();
        return switch (behavior) {
            case RESTING -> 0.14f * effectiveBase;
            case PULLING -> 0.66f * effectiveBase;
            case THRASHING -> 1.32f * effectiveBase;
            case EXHAUSTED -> 0.08f * effectiveBase;
        };
    }

    private static float computeFishRunRate(
            FishBehaviorState behavior,
            ReelingProfile profile,
            float staminaRatio,
            boolean reelingHeld,
            float counterBonus
    ) {
        if (profile.isSmallWhiteLineFish() || behavior == FishBehaviorState.RESTING || behavior == FishBehaviorState.EXHAUSTED) {
            return 0.0f;
        }
        float vigorScale = 0.65f + 0.35f * staminaRatio;
        float baseRun = switch (behavior) {
            case PULLING -> 1.45f * profile.weightMultiplier() * vigorScale;
            case THRASHING -> 3.65f * profile.weightMultiplier() * vigorScale;
            default -> 0.0f;
        };
        float counterFactor = 1.0f - 0.32f * counterBonus;
        float reelSuppression = reelingHeld ? (behavior == FishBehaviorState.PULLING ? 0.42f : 0.58f) : 1.0f;
        return baseRun * counterFactor * reelSuppression;
    }

    private static float computeSwimAngle(float hookAngleRad, FishBehaviorState behavior, int lateralSign) {
        if (lateralSign == 0 || behavior == FishBehaviorState.RESTING || behavior == FishBehaviorState.EXHAUSTED) {
            return hookAngleRad;
        }
        float lateralOffset = (behavior == FishBehaviorState.THRASHING ? 0.88f : 1.12f) * lateralSign;
        return hookAngleRad + lateralOffset;
    }

    private static int randomRange(Random rng, int min, int max) {
        if (max <= min) {
            return Math.max(1, min);
        }
        return min + rng.nextInt(max - min + 1);
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
