package com.forthefishking.client.reeling;

import com.forthefishking.client.reeling.RodVector;
import com.forthefishking.fishing.reeling.FishBehaviorState;
import com.mojang.math.Matrix4f;
import com.mojang.math.Quaternion;
import com.mojang.math.Vector4f;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ToolActions;

import javax.annotation.Nullable;

/**
 * Shared first-person flexible fishing rod kinematics used by BOTH:
 * <ol>
 *   <li>{@link DynamicFishingRodRenderer} (bends the player's actual vanilla/resource-pack/modded rod sprite
 *       along a 12-segment cantilever beam skeleton), and</li>
 *   <li>{@code FishingHookRendererMixin} (projects the exact bent rod tip pixel at {@code s = 0.91} through
 *       the 70 deg hand projection into world space so the 3D fishing line is pixel-locked to the flexed tip).</li>
 * </ol>
 */
public final class FirstPersonRodKinematics {
    /** Must remain even so s = 0.5 falls on an exact joint, keeping every diagonal sprite slice convex & in-bounds. */
    public static final int SEGMENTS = 12;
    public static final float HAND_FOV_DEGREES = 70.0f;
    /** Exact diagonal parameter along vanilla fishing_rod_cast.png where the top wooden rod tip pixel sits (x=14.5, y=1.5). */
    public static final float SPRITE_TIP_PARAM = 0.91f;

    public record RodSkeleton(
            RodVector[] joints,         // length SEGMENTS + 1, in camera view space (+X right, +Y up, -Z forward)
            RodVector[] tangents,       // length SEGMENTS + 1, unit tangent along rod toward tip
            RodVector[] bendNormals,    // length SEGMENTS + 1, unit normal pointing toward the reel/water underside (+t)
            float totalLength,         // physical diagonal length of the sprite in View Space
            float armSign,             // +1 right arm, -1 left arm
            float bendAmount,          // 0.0 (straight idle) .. 1.0+ (deep C / inverted-U bend)
            float tension,             // 0.0 .. 1.0
            float overstressRatio,
            float animTime,
            boolean isReeling
    ) {
        /**
         * Returns the exact View-Space coordinate of the visible rod tip pixel ({@code s = 0.91}),
         * avoiding any 1-2px gap at the transparent top-right corner of the 16x16 sprite.
         */
        public RodVector tipPos() {
            float scaled = Mth.clamp(SPRITE_TIP_PARAM, 0.0f, 1.0f) * SEGMENTS;
            int idx = Math.min(SEGMENTS - 1, (int) scaled);
            float frac = scaled - idx;
            return new RodVector(joints[idx]).lerp(joints[idx + 1], frac);
        }
    }

    private FirstPersonRodKinematics() {}

    public static float resolveRodArmSign(LocalPlayer player) {
        int armSign = player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
        if (!player.getMainHandItem().canPerformAction(ToolActions.FISHING_ROD_CAST)) {
            armSign = -armSign;
        }
        return armSign;
    }

    /**
     * Computes the 12-segment cantilever-beam skeleton of the first-person fishing rod in camera View Space.
     * Idle cast framing intentionally mirrors vanilla's held fishing rod silhouette so casting feels seamless.
     */
    public static RodSkeleton computeSkeleton(
            LocalPlayer player,
            @Nullable FishingHook hook,
            float partialTick,
            Camera camera
    ) {
        float armSign = resolveRodArmSign(player);
        ClientReelingState.RodAnimPose pose = ClientReelingState.getFirstPersonRodPose(partialTick);

        boolean reeling = ClientReelingState.isLocalPlayerReeling();
        float lift = pose != null ? pose.lift() : 0.0f;
        float whip = pose != null ? pose.hookSetWhip() : 0.0f;
        float tilt = pose != null ? pose.tilt() : 0.0f;
        float tension = pose != null ? pose.tension() : 0.0f;
        float overstress = pose != null ? pose.overstressRatio() : 0.0f;
        float crankPhase = pose != null ? pose.crankPhase() : 0.0f;
        float animTime = pose != null ? pose.animTime() : (player.tickCount + partialTick);

        // Compute bobber direction in Camera View Space so the rod ALWAYS bends truthfully toward the hooked fish
        RodVector pullDirView = computeHookDirectionInViewSpace(hook, camera, partialTick);
        float hookDist = reeling
                ? ClientReelingState.getDisplayDistance()
                : (hook != null ? (float) hook.position().distanceTo(camera.getPosition()) : 12.0f);

        // Near-shore fights bend the rod tip deeper downward
        float nearShoreBonus = reeling ? Mth.clamp((9.0f - hookDist) / 6.5f, 0.0f, 1.0f) * 0.25f : 0.0f;

        // Idle cast stays completely faithful & straight like vanilla; biting/reeling smoothly flexes into a C/U bow
        float bendAmount;
        if (reeling) {
            float baseFightBend = 0.34f + 0.56f * tension + 0.20f * lift + nearShoreBonus;
            if (ClientReelingState.getBehaviorState() == FishBehaviorState.THRASHING) {
                baseFightBend += 0.14f;
            }
            bendAmount = Mth.clamp(baseFightBend, 0.26f, 1.15f);
        } else if (lift > 0.01f || whip > 0.01f) {
            bendAmount = Mth.clamp(0.02f + 0.28f * tension + 0.16f * lift, 0.0f, 0.65f);
        } else {
            bendAmount = 0.015f; // Virtually straight like vanilla cast rod while waiting
        }

        // High-frequency strain tremor in yellow/red zones
        float tremorX = 0.0f;
        float tremorY = 0.0f;
        if (reeling && tension > 0.45f) {
            float strain = (tension - 0.45f) / 0.55f;
            float amp = strain * (0.009f + 0.020f * overstress);
            tremorX = Mth.sin(animTime * 4.2f) * amp;
            tremorY = Mth.cos(animTime * 5.1f) * amp;
        }

        // Subtle reeling wrist cadence while holding right-click
        float crankIntensity = pose != null ? pose.crankIntensity() : 0.0f;
        float crankBobX = Mth.cos(crankPhase) * 0.007f * crankIntensity * armSign;
        float crankBobY = Mth.sin(crankPhase) * 0.010f * crankIntensity;

        // 1. Handle grip anchor aligned closely to vanilla first-person handheld_rod framing when idle,
        //    then lifting inward & leaning smoothly left/right during active reeling fights.
        float handleX = (0.50f - 0.10f * lift) * armSign + 0.22f * tilt + crankBobX + tremorX * 0.45f;
        float handleY = -0.56f + 0.11f * lift + 0.06f * whip + crankBobY + tremorY * 0.45f;
        float handleZ = -0.54f + 0.05f * lift + 0.03f * whip;
        RodVector handleOrigin = new RodVector(handleX, handleY, handleZ);

        // 2. Straight rod shaft direction: matches vanilla's forward-upward slant at idle,
        //    sweeping decisively left/right during directional counter-pulling!
        float yawLean = -0.10f * armSign + 0.68f * tilt;
        float pitchUp = 0.72f + 0.20f * lift + 0.22f * whip - 0.14f * Math.abs(tilt);
        float forwardZ = -0.68f + 0.14f * lift + 0.10f * whip;
        RodVector baseUpAxis = new RodVector(yawLean, pitchUp, forwardZ).normalize();

        // 3. Construct cantilever-beam curved rod skeleton (total diagonal length ~1.06 matches vanilla scale 0.68*sqrt(2) + slight presence)
        float totalLength = Mth.lerp(lift, 1.02f, 1.14f);
        float segLen = totalLength / SEGMENTS;

        RodVector[] joints = new RodVector[SEGMENTS + 1];
        RodVector[] tangents = new RodVector[SEGMENTS + 1];
        RodVector[] bendNormals = new RodVector[SEGMENTS + 1];

        // Target bend pull direction blends real bobber view-space vector with downward water gravity
        RodVector bendTargetDir = new RodVector(pullDirView);
        bendTargetDir.y -= 0.45f + 0.32f * nearShoreBonus;
        bendTargetDir.x -= tilt * 0.52f;
        if (bendTargetDir.lengthSquared() < 1.0e-5f) {
            bendTargetDir.set(0.0f, -0.7f, -0.7f);
        } else {
            bendTargetDir.normalize();
        }

        // At idle, keep the sprite's reel underside (+t) pointing cleanly downward/forward just like vanilla handheld_rod
        RodVector vanillaUndersideRef = new RodVector(0.0f, -0.65f, -0.76f).normalize();
        RodVector blendedUndersideDir = new RodVector(vanillaUndersideRef).lerp(bendTargetDir, Mth.clamp(bendAmount * 1.4f, 0.0f, 1.0f));
        if (blendedUndersideDir.lengthSquared() < 1.0e-5f) {
            blendedUndersideDir.set(vanillaUndersideRef);
        } else {
            blendedUndersideDir.normalize();
        }

        float maxBendRad = bendAmount * 1.52f;

        RodVector bendRotAxis = new RodVector(baseUpAxis).cross(blendedUndersideDir);
        if (bendRotAxis.lengthSquared() < 1.0e-5f) {
            bendRotAxis.set(1.0f, 0.0f, 0.0f);
        } else {
            bendRotAxis.normalize();
        }

        float tipFlutterAngle = 0.0f;
        if (reeling && tension > 0.42f) {
            float strain = (tension - 0.42f) / 0.58f;
            tipFlutterAngle = Mth.sin(animTime * 4.8f) * (0.042f + 0.090f * overstress) * strain;
        }

        RodVector curPos = new RodVector(handleOrigin);

        for (int i = 0; i <= SEGMENTS; i++) {
            float u = (float) i / (float) SEGMENTS;
            // Stiff wooden/carbon butt (u < 0.35), progressive C-bend through upper shaft & tip (u^1.75)
            float flexFactor = (float) Math.pow(u, 1.75);
            float angle = maxBendRad * flexFactor + tipFlutterAngle * (u * u);

            Quaternion rot = new Quaternion(bendRotAxis.toMinecraft(), angle, false);
            RodVector tangent = new RodVector(baseUpAxis).rotate(rot).normalize();

            // Underside (+t) normal lies in the bending plane and faces toward the water / reel underside
            RodVector undersideNormal = new RodVector(bendRotAxis).cross(tangent).normalize();
            if (undersideNormal.dot(blendedUndersideDir) < 0.0f) {
                undersideNormal.negate();
            }

            joints[i] = new RodVector(curPos);
            tangents[i] = tangent;
            bendNormals[i] = undersideNormal;

            if (i < SEGMENTS) {
                curPos = new RodVector(curPos).fma(segLen, tangent);
            }
        }

        return new RodSkeleton(
                joints,
                tangents,
                bendNormals,
                totalLength,
                armSign,
                bendAmount,
                tension,
                overstress,
                animTime,
                reeling
        );
    }

    /**
     * Projects the exact bent first-person rod tip from Hand View Space (70 deg FOV) to screen NDC,
     * then unprojects onto the World Camera near plane so the 3D fishing line attaches to the EXACT
     * screen pixel of the flexing rod tip regardless of world FOV or bend angle!
     */
    public static Vec3 computeFirstPersonTipWorldPos(
            LocalPlayer player,
            FishingHook hook,
            float partialTick,
            Camera camera
    ) {
        RodSkeleton skeleton = computeSkeleton(player, hook, partialTick, camera);
        RodVector tipView = skeleton.tipPos();

        Minecraft mc = Minecraft.getInstance();
        Matrix4f handProj = mc.gameRenderer.getProjectionMatrix(HAND_FOV_DEGREES);
        Vector4f clip = new Vector4f(tipView.x, tipView.y, tipView.z, 1.0f);
        clip.transform(handProj);

        if (clip.w() <= 1.0e-4f) {
            return player.getEyePosition(partialTick);
        }

        float ndcX = Mth.clamp(clip.x() / clip.w(), -1.6f, 1.6f);
        float ndcY = Mth.clamp(clip.y() / clip.w(), -1.6f, 1.6f);

        Vec3 nearOffset = camera.getNearPlane().getPointOnPlane(ndcX, ndcY);
        return camera.getPosition().add(nearOffset.scale(16.0));
    }

    private static RodVector computeHookDirectionInViewSpace(@Nullable FishingHook hook, Camera camera, float partialTick) {
        if (hook == null) {
            return new RodVector(0.0f, -0.35f, -0.94f);
        }
        Vec3 hookPos = hook.getPosition(partialTick).add(0.0, 0.20, 0.0);
        Vec3 deltaWorld = hookPos.subtract(camera.getPosition());
        if (deltaWorld.lengthSqr() < 1.0e-5) {
            return new RodVector(0.0f, -0.35f, -0.94f);
        }
        Quaternion invCam = new Quaternion(camera.rotation());
        invCam.conj();
        RodVector dir = new RodVector((float) deltaWorld.x, (float) deltaWorld.y, (float) deltaWorld.z);
        dir.rotate(invCam);
        if (dir.lengthSquared() < 1.0e-5f) {
            return new RodVector(0.0f, -0.35f, -0.94f);
        }
        return dir.normalize();
    }
}
