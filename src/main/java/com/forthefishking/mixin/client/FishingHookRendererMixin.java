package com.forthefishking.mixin.client;

import com.forthefishking.client.reeling.ClientReelingState;
import com.forthefishking.client.reeling.DynamicFishingRodRenderer;
import com.forthefishking.client.reeling.FirstPersonRodKinematics;
import com.forthefishking.client.reeling.RodVector;
import com.forthefishking.fishing.reeling.ReelingPhysics;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Matrix4f;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.FishingHookRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Locale;

/**
 * Upgrades 3D fishing line rendering to match the Delta Force reference visuals:
 * <ol>
 *   <li>Pixel-locks the first-person line origin directly to the live flexed tip of {@link DynamicFishingRodRenderer}.</li>
 *   <li>Replaces vanilla's jagged 1px black line with a crisp, camera-facing 3D ribbon line:
 *       translucent fine white slack nylon when idle, snapping taut into bright white / amber yellow / pulsing red
 *       with high-frequency string tremor during a fight.</li>
 *   <li>Renders a subtle Delta-Force-style floating white dot + live distance label right above the hooked fish splash.</li>
 * </ol>
 */
@Mixin(FishingHookRenderer.class)
public abstract class FishingHookRendererMixin extends EntityRenderer<FishingHook> {
    protected FishingHookRendererMixin(EntityRendererProvider.Context context) {
        super(context);
    }

    @Unique
    private FishingHook forthefishking$activeHook;

    @Unique
    private MultiBufferSource forthefishking$activeBuffer;

    @Unique
    private int forthefishking$activeLight;

    @Unique
    private float forthefishking$partialTick;

    @Unique
    private ClientReelingState.HookVisual forthefishking$activeVisual;

    @Unique
    private boolean forthefishking$drewRibbonThisFrame;

    @org.spongepowered.asm.mixin.Shadow
    private static void stringVertex(float x, float y, float z, VertexConsumer consumer, PoseStack.Pose pose,
                                     float t, float next) {
        throw new AssertionError();
    }

    @Inject(
            method = "render(Lnet/minecraft/world/entity/projectile/FishingHook;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD")
    )
    private void forthefishking$captureRenderContext(
            FishingHook entity,
            float entityYaw,
            float partialTicks,
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight,
            CallbackInfo ci
    ) {
        if (!DynamicFishingRodRenderer.useDynamicRod(entity.getPlayerOwner())) {
            this.forthefishking$activeHook = null;
            this.forthefishking$activeVisual = null;
            return;
        }
        this.forthefishking$activeHook = entity;
        this.forthefishking$activeBuffer = buffer;
        this.forthefishking$activeLight = packedLight;
        this.forthefishking$partialTick = partialTicks;
        this.forthefishking$activeVisual = ClientReelingState.getHookVisual(entity.getId(), partialTicks);
        this.forthefishking$drewRibbonThisFrame = false;
    }

    @Inject(
            method = "render(Lnet/minecraft/world/entity/projectile/FishingHook;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("RETURN")
    )
    private void forthefishking$renderWorldDistanceMarkerAndCleanup(
            FishingHook entity,
            float entityYaw,
            float partialTicks,
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight,
            CallbackInfo ci
    ) {
        if (this.forthefishking$activeVisual != null) {
            forthefishking$renderFloatingDistanceMarker(entity, poseStack, buffer);
        }
        this.forthefishking$activeHook = null;
        this.forthefishking$activeBuffer = null;
        this.forthefishking$activeVisual = null;
        this.forthefishking$drewRibbonThisFrame = false;
    }

    @org.spongepowered.asm.mixin.injection.Redirect(
            method = "render(Lnet/minecraft/world/entity/projectile/FishingHook;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/entity/FishingHookRenderer;stringVertex(FFFLcom/mojang/blaze3d/vertex/VertexConsumer;Lcom/mojang/blaze3d/vertex/PoseStack$Pose;FF)V"
            )
    )
    private void forthefishking$renderRibbonLine(
            float dx,
            float dy,
            float dz,
            VertexConsumer ignoredLineStrip,
            PoseStack.Pose pose,
            float t,
            float nextT
    ) {
        if (this.forthefishking$activeBuffer == null || this.forthefishking$activeHook == null) {
            stringVertex(dx, dy, dz, ignoredLineStrip, pose, t, nextT);
            return;
        }
        if (this.forthefishking$drewRibbonThisFrame) {
            return;
        }
        this.forthefishking$drewRibbonThisFrame = true;

        ClientReelingState.HookVisual visual = this.forthefishking$activeVisual;
        boolean isReeling = visual != null;
        float tension = isReeling ? Mth.clamp(visual.tension(), 0.0f, 1.0f) : 0.0f;
        float overstress = isReeling ? visual.overstressRatio() : 0.0f;
        float time = this.forthefishking$activeHook.tickCount + this.forthefishking$partialTick;

        // Idle cast: graceful slight slack arc. Hooked & reeling: snaps near-perfectly taut straight!
        float sagFactor = isReeling ? Mth.clamp(0.16f * (1.0f - tension), 0.0f, 0.16f) : 0.72f;

        int argb = DynamicFishingRodRenderer.computeLineColor(isReeling, tension, overstress, time);
        int light = (isReeling && tension >= ReelingPhysics.YELLOW_THRESHOLD)
                ? LightTexture.FULL_BRIGHT
                : this.forthefishking$activeLight;

        // Fine, razor-crisp visual line half-width in world blocks (slim nylon look, never bulky)
        float halfWidth = isReeling
                ? (tension >= ReelingPhysics.RED_THRESHOLD ? 0.0115f : (tension >= ReelingPhysics.YELLOW_THRESHOLD ? 0.0098f : 0.0082f))
                : 0.0064f;

        // Camera position relative to the FishingHook's local PoseStack origin
        Vec3 camPos = this.entityRenderDispatcher.camera.getPosition();
        Vec3 hookPos = this.forthefishking$activeHook.getPosition(this.forthefishking$partialTick);
        Player owner = this.forthefishking$activeHook.getPlayerOwner();
        Minecraft mc = Minecraft.getInstance();
        if (owner == mc.player && owner instanceof LocalPlayer local && mc.options.getCameraType().isFirstPerson()) {
            Vec3 tip = FirstPersonRodKinematics.computeFirstPersonTipWorldPos(
                    local, this.forthefishking$activeHook, this.forthefishking$partialTick, this.entityRenderDispatcher.camera);
            dx = (float) (tip.x - hookPos.x);
            dy = (float) (tip.y - hookPos.y) - 0.25f;
            dz = (float) (tip.z - hookPos.z);
        }
        RodVector camLocal = new RodVector(
                (float) (camPos.x - hookPos.x),
                (float) (camPos.y - hookPos.y),
                (float) (camPos.z - hookPos.z)
        );

        VertexConsumer ribbon = this.forthefishking$activeBuffer.getBuffer(
                RenderType.entityTranslucent(DynamicFishingRodRenderer.WHITE_TEX)
        );

        final int steps = 18;
        RodVector[] pts = new RodVector[steps + 1];
        for (int i = 0; i <= steps; i++) {
            float u = (float) i / (float) steps;
            pts[i] = forthefishking$evalLinePoint(dx, dy, dz, u, sagFactor, isReeling, tension, time);
        }

        // Core crisp fishing line ribbon
        forthefishking$emitRibbonPolyline(ribbon, pose, light, camLocal, pts, halfWidth, argb);

        // Subtle luminous halo ribbon in yellow/red zones for unmistakable danger readability against bright water
        if (isReeling && tension >= ReelingPhysics.YELLOW_THRESHOLD) {
            int glowAlpha = tension >= ReelingPhysics.RED_THRESHOLD ? 115 : 70;
            int glowArgb = FastColor.ARGB32.color(
                    glowAlpha,
                    FastColor.ARGB32.red(argb),
                    FastColor.ARGB32.green(argb),
                    FastColor.ARGB32.blue(argb)
            );
            forthefishking$emitRibbonPolyline(ribbon, pose, LightTexture.FULL_BRIGHT, camLocal, pts, halfWidth * 2.15f, glowArgb);
        }
    }

    @Unique
    private void forthefishking$renderFloatingDistanceMarker(
            FishingHook hook,
            PoseStack poseStack,
            MultiBufferSource buffer
    ) {
        float dist = ClientReelingState.getDisplayDistance();
        float maxDist = ClientReelingState.getMaxDistance();
        boolean nearEscape = dist >= maxDist * 0.80f;
        int ticks = ClientReelingState.getActiveTicks();

        String label = String.format(Locale.ROOT, "%.0fm", Math.max(1.0f, dist));
        int textColor = nearEscape
                ? ((ticks % 6 < 3) ? 0xFFFF4444 : 0xFFFFD8D8)
                : 0xFFF2F8FF;

        poseStack.pushPose();
        poseStack.translate(0.0, 0.56, 0.0);
        poseStack.mulPose(this.entityRenderDispatcher.cameraOrientation());

        // Scale slightly with distance so the marker remains legible both at 5m and 30m
        double camDist = Math.max(4.0, Math.sqrt(this.entityRenderDispatcher.distanceToSqr(hook)));
        float scale = (float) Mth.clamp(0.017 * (camDist / 10.0), 0.014, 0.042);
        poseStack.scale(scale, -scale, scale);

        // Tiny crisp white anchor dot right below the distance number (Delta Force water marker style)
        VertexConsumer dotBuf = buffer.getBuffer(RenderType.entityTranslucent(DynamicFishingRodRenderer.WHITE_TEX));
        PoseStack.Pose dotPose = poseStack.last();
        int dotColor = nearEscape ? 0xFFFF4444 : 0xEEFFFFFF;
        float r = 1.65f;
        float dotY = 11.5f;
        dotBuf.vertex(dotPose.pose(), -r, dotY - r, 0.0f).color(dotColor).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(dotPose.normal(), 0, 0, 1).endVertex();
        dotBuf.vertex(dotPose.pose(), r, dotY - r, 0.0f).color(dotColor).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(dotPose.normal(), 0, 0, 1).endVertex();
        dotBuf.vertex(dotPose.pose(), r, dotY + r, 0.0f).color(dotColor).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(dotPose.normal(), 0, 0, 1).endVertex();
        dotBuf.vertex(dotPose.pose(), -r, dotY + r, 0.0f).color(dotColor).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(dotPose.normal(), 0, 0, 1).endVertex();

        Font font = this.getFont();
        float xOffset = -font.width(label) / 2.0f;
        Matrix4f mat = poseStack.last().pose();
        font.drawInBatch(
                label, xOffset, 0.0f, textColor, true,
                mat, buffer, false, 0x00000000, LightTexture.FULL_BRIGHT
        );

        poseStack.popPose();
    }

    @Unique
    private static RodVector forthefishking$evalLinePoint(
            float dx,
            float dy,
            float dz,
            float t,
            float sagFactor,
            boolean isReeling,
            float tension,
            float time
    ) {
        float x = dx * t;
        float z = dz * t;
        float vanillaY = dy * (t * t + t) * 0.5f + 0.25f;
        float tautY = dy * t + 0.25f;
        // Slight extra catenary droop when idle, straightening cleanly when taut
        float catenaryDip = -sagFactor * 0.35f * t * (1.0f - t);
        float y = Mth.lerp(1.0f - sagFactor, vanillaY, tautY) + catenaryDip;

        if (isReeling && tension > 0.45f) {
            float env = Mth.sin(t * Mth.PI); // Strictly anchored at both bobber (t=0) and rod tip (t=1)
            float strain = (tension - 0.45f) / 0.55f;
            float horiz = Mth.sqrt(dx * dx + dz * dz);
            if (horiz > 1.0e-4f) {
                float perpX = -dz / horiz;
                float perpZ = dx / horiz;
                float amp = (0.012f + 0.052f * strain) * env;
                float wave = Mth.cos(time * 3.2f + t * 18.0f);
                x += perpX * wave * amp;
                z += perpZ * wave * amp;
            }
            y += Mth.sin(time * 2.8f + t * 15.0f) * (0.008f + 0.036f * strain) * env;
        }
        return new RodVector(x, y, z);
    }

    @Unique
    private static void forthefishking$emitRibbonPolyline(
            VertexConsumer consumer,
            PoseStack.Pose pose,
            int light,
            RodVector camLocal,
            RodVector[] pts,
            float halfWidth,
            int argb
    ) {
        int count = pts.length;
        RodVector[] leftEdge = new RodVector[count];
        RodVector[] rightEdge = new RodVector[count];

        for (int i = 0; i < count; i++) {
            RodVector p = pts[i];
            RodVector tangent;
            if (i == 0) {
                tangent = new RodVector(pts[1]).sub(pts[0]);
            } else if (i == count - 1) {
                tangent = new RodVector(pts[count - 1]).sub(pts[count - 2]);
            } else {
                tangent = new RodVector(pts[i + 1]).sub(pts[i - 1]);
            }
            if (tangent.lengthSquared() < 1.0e-7f) {
                tangent.set(0.0f, 1.0f, 0.0f);
            } else {
                tangent.normalize();
            }

            RodVector toCam = new RodVector(camLocal).sub(p);
            RodVector side = new RodVector(tangent).cross(toCam);
            if (side.lengthSquared() < 1.0e-7f) {
                side.set(1.0f, 0.0f, 0.0f);
            } else {
                // Slightly scale width down near camera (rod tip) so perspective looks uniformly slender end-to-end
                float distToCam = Math.max(0.8f, toCam.length());
                float adaptiveHalfW = halfWidth * Mth.clamp(distToCam / 6.0f, 0.42f, 1.65f);
                side.normalize().mul(adaptiveHalfW);
            }

            leftEdge[i] = new RodVector(p).sub(side);
            rightEdge[i] = new RodVector(p).add(side);
        }

        for (int i = 0; i < count - 1; i++) {
            RodVector l0 = leftEdge[i];
            RodVector r0 = rightEdge[i];
            RodVector r1 = rightEdge[i + 1];
            RodVector l1 = leftEdge[i + 1];

            // Front face
            consumer.vertex(pose.pose(), l0.x, l0.y, l0.z).color(argb).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(pose.normal(), 0, 1, 0).endVertex();
            consumer.vertex(pose.pose(), r0.x, r0.y, r0.z).color(argb).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(pose.normal(), 0, 1, 0).endVertex();
            consumer.vertex(pose.pose(), r1.x, r1.y, r1.z).color(argb).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(pose.normal(), 0, 1, 0).endVertex();
            consumer.vertex(pose.pose(), l1.x, l1.y, l1.z).color(argb).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(pose.normal(), 0, 1, 0).endVertex();

            // Back face (double-sided for reliability under all shader/cull modes)
            consumer.vertex(pose.pose(), l1.x, l1.y, l1.z).color(argb).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(pose.normal(), 0, 1, 0).endVertex();
            consumer.vertex(pose.pose(), r1.x, r1.y, r1.z).color(argb).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(pose.normal(), 0, 1, 0).endVertex();
            consumer.vertex(pose.pose(), r0.x, r0.y, r0.z).color(argb).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(pose.normal(), 0, 1, 0).endVertex();
            consumer.vertex(pose.pose(), l0.x, l0.y, l0.z).color(argb).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(pose.normal(), 0, 1, 0).endVertex();
        }
    }
}
