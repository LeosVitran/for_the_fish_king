package com.forthefishking.client.reeling;

import com.forthefishking.core.FishTier;
import com.forthefishking.fishing.reeling.FishBehaviorState;
import com.forthefishking.fishing.reeling.ReelingOutcome;
import com.forthefishking.network.C2SReelingInputPayload;
import com.forthefishking.network.S2CReelingOutcomePayload;
import com.forthefishking.network.S2CReelingStatePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;

/**
 * Client-side interpolated state, first-person rod animation kinematics, and input sampler
 * for the active 3D line-tension reeling session.
 */
public final class ClientReelingState {
    public record HookVisual(
            float tension,
            float overstressRatio,
            FishBehaviorState behaviorState,
            int ageTicks
    ) {}

    /**
     * Smoothly interpolated first-person fishing rod pose parameters sampled at render FPS.
     */
    public record RodAnimPose(
            float lift,
            float hookSetWhip,
            float tilt,
            float tension,
            float overstressRatio,
            float crankPhase,
            float crankIntensity,
            float animTime
    ) {}

    private static boolean active;
    private static int hookEntityId = -1;
    private static float targetTension;
    private static float displayTension;
    private static float prevDisplayTension;
    private static float targetStaminaRatio;
    private static float displayStaminaRatio;
    private static float targetDistance;
    private static float displayDistance;
    private static float maxDistance = 40.0f;
    private static float overstressRatio;
    private static FishBehaviorState behaviorState = FishBehaviorState.RESTING;
    private static int lateralSign;
    private static float counterBonus;
    private static FishTier tier = FishTier.COMMON;
    private static int activeTicks;
    private static int ticksWithoutSync;
    private static int ticksWithoutHook;

    // First-person rod animation state (smoothed across ticks for silky 144Hz rendering + release ease-out)
    private static float rodLift;
    private static float prevRodLift;
    private static float rodTilt;
    private static float prevRodTilt;
    private static float crankPhase;
    private static float prevCrankPhase;
    private static float crankIntensity;
    private static float prevCrankIntensity;
    private static int hookSetWhipTicks;
    private static float animClock;

    // Input tracking
    private static boolean lastSentReelingHeld;
    private static int inputSyncCooldown;
    /** Prevents leftover right-click hold after landing/snapping from instantly recasting & auto-filleting the catch! */
    private static boolean waitingForRightClickRelease;

    // Outcome notice banner (snap / escape)
    @Nullable
    private static ReelingOutcome lastOutcome;
    @Nullable
    private static FishTier lastOutcomeTier;
    private static int outcomeBannerTicks;

    private ClientReelingState() {}

    public static void onStatePayload(S2CReelingStatePayload payload) {
        if (!payload.active()) {
            if (hookEntityId == payload.hookEntityId()) {
                waitingForRightClickRelease = true;
                resetActiveKeepPoseEaseOut();
            }
            return;
        }

        boolean newlyStarted = !active || hookEntityId != payload.hookEntityId();
        ticksWithoutSync = 0;
        if (newlyStarted) ticksWithoutHook = 0;
        active = true;
        waitingForRightClickRelease = false;
        hookEntityId = payload.hookEntityId();
        targetTension = Mth.clamp(payload.tension(), 0.0f, 1.0f);
        targetStaminaRatio = Mth.clamp(payload.staminaRatio(), 0.0f, 1.0f);
        targetDistance = Math.max(0.0f, payload.distance());
        maxDistance = Math.max(10.0f, payload.maxDistance());
        overstressRatio = Mth.clamp(payload.overstressRatio(), 0.0f, 1.0f);
        behaviorState = payload.behaviorState();
        lateralSign = payload.lateralSign();
        counterBonus = Mth.clamp(payload.counterBonus(), 0.0f, 1.0f);
        tier = payload.tier();

        if (newlyStarted) {
            displayTension = targetTension;
            prevDisplayTension = targetTension;
            displayStaminaRatio = targetStaminaRatio;
            displayDistance = targetDistance;
            activeTicks = 0;
            hookSetWhipTicks = 8; // Crisp 0.40s upward hook-set whip on strike
            inputSyncCooldown = 0;
            lastSentReelingHeld = true;
            outcomeBannerTicks = 0;
        }
    }

    public static void onOutcomePayload(S2CReelingOutcomePayload payload) {
        waitingForRightClickRelease = true;
        resetActiveKeepPoseEaseOut();
        if (payload.outcome() == ReelingOutcome.SNAPPED || payload.outcome() == ReelingOutcome.ESCAPED) {
            lastOutcome = payload.outcome();
            lastOutcomeTier = payload.tier();
            outcomeBannerTicks = 55; // ~2.75 seconds
        }
    }

    public static void onClientTick() {
        animClock += 1.0f;

        if (outcomeBannerTicks > 0) {
            outcomeBannerTicks--;
            if (outcomeBannerTicks == 0) {
                lastOutcome = null;
                lastOutcomeTier = null;
            }
        }

        prevRodLift = rodLift;
        prevRodTilt = rodTilt;
        prevCrankPhase = crankPhase;
        prevCrankIntensity = crankIntensity;
        prevDisplayTension = displayTension;

        if (!active) {
            Minecraft mc = Minecraft.getInstance();
            updateReleaseGuard(mc.options.keyUse.isDown());
            // Smoothly ease the first-person rod back to rest after landing/snapping
            rodLift *= 0.68f;
            if (rodLift < 0.005f) rodLift = 0.0f;
            rodTilt *= 0.68f;
            if (Math.abs(rodTilt) < 0.005f) rodTilt = 0.0f;
            crankIntensity *= 0.60f;
            if (crankIntensity < 0.005f) crankIntensity = 0.0f;
            displayTension *= 0.65f;
            if (displayTension < 0.005f) displayTension = 0.0f;
            if (hookSetWhipTicks > 0) hookSetWhipTicks--;
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            clear();
            return;
        }

        if (mc.isPaused()) return;
        if (!checkSession(player.fishing != null && player.fishing.getId() == hookEntityId)) return;
        activeTicks++;
        if (hookSetWhipTicks > 0) {
            hookSetWhipTicks--;
        }

        displayTension = Mth.lerp(0.36f, displayTension, targetTension);
        displayStaminaRatio = Mth.lerp(0.28f, displayStaminaRatio, targetStaminaRatio);
        displayDistance = Mth.lerp(0.32f, displayDistance, targetDistance);

        // If a screen (chat / inventory / pause) opens, treat right-click as released so the line never snaps unfairly
        boolean noScreenOpen = mc.screen == null;
        boolean reelingHeld = noScreenOpen && mc.options.keyUse.isDown();
        boolean abortRequested = noScreenOpen && mc.options.keyShift.isDown() && mc.options.keyAttack.isDown();

        // Update smooth first-person rod kinematics
        float targetLift = reelingHeld ? 1.0f : 0.35f;
        rodLift = Mth.lerp(reelingHeld ? 0.32f : 0.22f, rodLift, targetLift);

        // Compute expressive left/right rod sweep (mirrors Delta Force wide lateral leaning!)
        float targetTilt = 0.0f;
        if (lateralSign != 0 && (behaviorState == FishBehaviorState.PULLING || behaviorState == FishBehaviorState.THRASHING)) {
            if (counterBonus > 0.10f) {
                // Strong dramatic lean to the opposite side when counter-pulling!
                targetTilt = -lateralSign * (0.55f + 0.45f * counterBonus);
            } else {
                // Fish drags the rod lean toward its run direction
                targetTilt = lateralSign * (0.32f + 0.38f * displayTension);
            }
        } else if (player.fishing != null) {
            // Even in resting/white phases, gently follow player's relative look offset from the bobber for lively feel
            double dx = player.fishing.getX() - player.getX();
            double dz = player.fishing.getZ() - player.getZ();
            double len = Math.hypot(dx, dz);
            if (len > 0.5) {
                double hx = dx / len;
                double hz = dz / len;
                double rx = -hz;
                double rz = hx;
                double yawRad = Math.toRadians(player.getYRot());
                double lx = -Math.sin(yawRad);
                double lz = Math.cos(yawRad);
                double playerLat = lx * rx + lz * rz;
                targetTilt = (float) Mth.clamp(playerLat * 0.95, -0.75, 0.75);
            }
        }
        rodTilt = Mth.lerp(0.20f, rodTilt, targetTilt);

        boolean activeCranking = reelingHeld && behaviorState != FishBehaviorState.THRASHING;
        crankIntensity = Mth.lerp(0.28f, crankIntensity, activeCranking ? 1.0f : 0.0f);
        if (crankIntensity > 0.02f) {
            // Brisk spinning-reel crank rotation while reeling in
            float crankSpeed = 1.25f - 0.35f * displayTension;
            crankPhase += crankSpeed;
        } else if (!reelingHeld && behaviorState == FishBehaviorState.THRASHING) {
            // Spool spins backward as fish strips line during a violent surge!
            crankPhase -= 0.75f;
        }

        boolean stateChanged = (reelingHeld != lastSentReelingHeld) || abortRequested;
        if (stateChanged || inputSyncCooldown <= 0) {
            lastSentReelingHeld = reelingHeld;
            inputSyncCooldown = 2; // 10Hz steady sync for responsive counter-pulling yaw tracking
            PacketDistributor.sendToServer(new C2SReelingInputPayload(
                    hookEntityId,
                    reelingHeld,
                    player.getYRot(),
                    player.getXRot(),
                    abortRequested
            ));
        } else {
            inputSyncCooldown--;
        }
    }

    static void updateReleaseGuard(boolean useDown) {
        if (!useDown) waitingForRightClickRelease = false;
    }

    static boolean checkSession(boolean matchingHook) {
        ticksWithoutHook = matchingHook ? 0 : ticksWithoutHook + 1;
        if (++ticksWithoutSync <= 80 && ticksWithoutHook <= 10) return true;
        waitingForRightClickRelease = true;
        resetActiveKeepPoseEaseOut();
        return false;
    }

    public static boolean isLocalPlayerReeling() {
        return active;
    }

    /**
     * True while reeling OR while the player has not yet released right-click after a catch/snap/escape.
     * Prevents leftover reeling right-click holds from instantly recasting and auto-filleting the pending catch.
     */
    public static boolean shouldBlockRodRightClick() {
        return active || waitingForRightClickRelease;
    }

    @Nullable
    public static RodAnimPose getFirstPersonRodPose(float partialTick) {
        float lift = Mth.lerp(partialTick, prevRodLift, rodLift);
        float tilt = Mth.lerp(partialTick, prevRodTilt, rodTilt);
        float smoothTension = Mth.lerp(partialTick, prevDisplayTension, displayTension);
        if (!active && lift < 0.01f && Math.abs(tilt) < 0.01f && hookSetWhipTicks <= 0) {
            return null;
        }

        float whip = 0.0f;
        if (hookSetWhipTicks > 0) {
            float progress = 1.0f - Mth.clamp((hookSetWhipTicks - partialTick) / 8.0f, 0.0f, 1.0f);
            whip = Mth.sin(progress * Mth.PI) * (1.0f - progress * 0.25f);
        }

        float smoothCrankPhase = Mth.lerp(partialTick, prevCrankPhase, crankPhase);
        float smoothCrankIntensity = Mth.lerp(partialTick, prevCrankIntensity, crankIntensity);
        return new RodAnimPose(
                lift,
                whip,
                tilt,
                smoothTension,
                active ? overstressRatio : 0.0f,
                smoothCrankPhase,
                smoothCrankIntensity,
                animClock + partialTick
        );
    }

    @Nullable
    public static HookVisual getHookVisual(int entityId, float partialTick) {
        if (!active || entityId != hookEntityId) {
            return null;
        }
        float smoothTension = Mth.lerp(partialTick, prevDisplayTension, displayTension);
        return new HookVisual(smoothTension, overstressRatio, behaviorState, activeTicks);
    }

    public static float getDisplayTension(float partialTick) {
        return Mth.lerp(partialTick, prevDisplayTension, displayTension);
    }

    public static float getDisplayStaminaRatio() {
        return displayStaminaRatio;
    }

    public static float getDisplayDistance() {
        return displayDistance;
    }

    public static float getMaxDistance() {
        return maxDistance;
    }

    public static float getOverstressRatio() {
        return overstressRatio;
    }

    public static FishBehaviorState getBehaviorState() {
        return behaviorState;
    }

    public static int getLateralSign() {
        return lateralSign;
    }

    public static float getCounterBonus() {
        return counterBonus;
    }

    public static FishTier getTier() {
        return tier;
    }

    public static int getActiveTicks() {
        return activeTicks;
    }

    @Nullable
    public static ReelingOutcome getOutcomeBanner() {
        return outcomeBannerTicks > 0 ? lastOutcome : null;
    }

    @Nullable
    public static FishTier getOutcomeBannerTier() {
        return outcomeBannerTicks > 0 ? lastOutcomeTier : null;
    }

    public static float getOutcomeBannerAlpha() {
        if (outcomeBannerTicks <= 0) {
            return 0.0f;
        }
        return Math.min(1.0f, outcomeBannerTicks / 12.0f);
    }

    public static void clear() {
        resetActiveKeepPoseEaseOut();
        rodLift = 0.0f;
        prevRodLift = 0.0f;
        rodTilt = 0.0f;
        prevRodTilt = 0.0f;
        crankPhase = 0.0f;
        prevCrankPhase = 0.0f;
        crankIntensity = 0.0f;
        prevCrankIntensity = 0.0f;
        hookSetWhipTicks = 0;
        displayTension = 0.0f;
        prevDisplayTension = 0.0f;
        lastOutcome = null;
        lastOutcomeTier = null;
        outcomeBannerTicks = 0;
        waitingForRightClickRelease = false;
    }

    private static void resetActiveKeepPoseEaseOut() {
        active = false;
        hookEntityId = -1;
        targetTension = 0.0f;
        targetStaminaRatio = 0.0f;
        displayStaminaRatio = 0.0f;
        targetDistance = 0.0f;
        displayDistance = 0.0f;
        overstressRatio = 0.0f;
        behaviorState = FishBehaviorState.RESTING;
        lateralSign = 0;
        counterBonus = 0.0f;
        activeTicks = 0;
        lastSentReelingHeld = false;
        inputSyncCooldown = 0;
    }
}
