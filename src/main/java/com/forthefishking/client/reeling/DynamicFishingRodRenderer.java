package com.forthefishking.client.reeling;

import com.forthefishking.ForTheFishKing;
import com.forthefishking.client.reeling.RodVector;
import com.forthefishking.config.ModClientConfig;
import com.forthefishking.fishing.reeling.ReelingPhysics;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.common.ToolActions;

import javax.annotation.Nullable;

import java.util.List;

/**
 * Plan A — Native Sprite-Bending First-Person Fishing Rod Renderer.
 * <p>
 * Instead of replacing the player's wooden/modded rod with an unrelated custom model on cast,
 * this renderer extracts the live {@link TextureAtlasSprite} of whatever rod the player is holding
 * (vanilla, any resource pack, or modded rods like Aquaculture 2 / Tide), slices its 16x16+ UV square
 * cleanly along the handle-to-tip diagonal with mathematically zero atlas bleed, and bends those
 * layered pixel slices dynamically along the 12-segment cantilever beam skeleton (including enchantment glint!).
 */
public final class DynamicFishingRodRenderer {
    public static final ResourceLocation WHITE_TEX = ForTheFishKing.id("textures/misc/line_white.png");

    /** 5 tightly stacked layers emulate solid 1-pixel vanilla item thickness even under steep side angles. */
    private static final float[] LAYER_THICKNESS_OFFSETS = {-0.015f, -0.0075f, 0.0f, 0.0075f, 0.015f};
    private static final int[] LAYER_SHADE_TINTS = {0xFFE4E4E4, 0xFFEDEDED, 0xFFF4F4F4, 0xFFFAFAFA, 0xFFFFFFFF};

    public static boolean useDynamicRod(Player player) {
        if (player == null || !ModClientConfig.DYNAMIC_ROD.get()) return false;
        ItemStack rod = player.getMainHandItem().canPerformAction(ToolActions.FISHING_ROD_CAST)
                ? player.getMainHandItem() : player.getOffhandItem();
        return rod.is(Items.FISHING_ROD) || (ModClientConfig.DYNAMIC_MODDED_RODS.get()
                && rod.canPerformAction(ToolActions.FISHING_ROD_CAST));
    }

    private DynamicFishingRodRenderer() {}

    public static void renderFirstPersonCastRod(
            AbstractClientPlayer player,
            ItemStack rodStack,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight
    ) {
        if (!(player instanceof LocalPlayer localPlayer)) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        TextureAtlasSprite sprite = resolveRodSprite(mc, localPlayer, rodStack);
        if (sprite == null) {
            return;
        }

        Camera camera = mc.gameRenderer.getMainCamera();
        FishingHook hook = localPlayer.fishing;
        FirstPersonRodKinematics.RodSkeleton skel =
                FirstPersonRodKinematics.computeSkeleton(localPlayer, hook, partialTick, camera);

        poseStack.pushPose();
        PoseStack.Pose pose = poseStack.last();

        // CutoutNoCull cleanly trims transparent pixels while ItemRenderer.getFoilBufferDirect preserves enchantment glint!
        RenderType renderType = RenderType.entityCutoutNoCull(net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS);
        VertexConsumer consumer = ItemRenderer.getFoilBufferDirect(bufferSource, renderType, true, rodStack.hasFoil());

        RodVector[] joints = skel.joints();
        RodVector[] tangents = skel.tangents();
        RodVector[] normals = skel.bendNormals();
        float totalLen = skel.totalLength();

        float u0 = sprite.getU0();
        float u1 = sprite.getU1();
        float v0 = sprite.getV0();
        float v1 = sprite.getV1();

        // Precompute side-thickness axes perpendicular to the bending plane
        RodVector[] sideAxes = new RodVector[FirstPersonRodKinematics.SEGMENTS + 1];
        for (int i = 0; i <= FirstPersonRodKinematics.SEGMENTS; i++) {
            RodVector side = new RodVector(tangents[i]).cross(normals[i]);
            if (side.lengthSquared() < 1.0e-6f) {
                side.set(1.0f, 0.0f, 0.0f);
            } else {
                side.normalize();
            }
            sideAxes[i] = side;
        }

        // Render layered diagonal slices along s in [0, 1].
        // Because SEGMENTS=12 is even, s=0.5 lands cleanly on joint[6], so every slice [sA, sB]
        // intersects the [0,1]^2 sprite texture in an exact convex quad with ZERO UV bleed!
        for (int layer = 0; layer < LAYER_THICKNESS_OFFSETS.length; layer++) {
            float thickOffset = LAYER_THICKNESS_OFFSETS[layer];
            int color = LAYER_SHADE_TINTS[layer];

            for (int i = 0; i < FirstPersonRodKinematics.SEGMENTS; i++) {
                float sA = (float) i / (float) FirstPersonRodKinematics.SEGMENTS;
                float sB = (float) (i + 1) / (float) FirstPersonRodKinematics.SEGMENTS;

                float tMaxA = Math.min(sA, 1.0f - sA);
                float tMaxB = Math.min(sB, 1.0f - sB);

                // Exact normalized UV coordinates strictly inside [0, 1]^2:
                //   u = s + t,  v = (1 - s) + t
                //   t = -tMax -> upper-left rod spine edge
                //   t = +tMax -> lower-right reel/water underside edge
                float uA_top = Mth.lerp(sA - tMaxA, u0, u1);
                float vA_top = Mth.lerp((1.0f - sA) - tMaxA, v0, v1);
                float uA_bot = Mth.lerp(sA + tMaxA, u0, u1);
                float vA_bot = Mth.lerp((1.0f - sA) + tMaxA, v0, v1);

                float uB_top = Mth.lerp(sB - tMaxB, u0, u1);
                float vB_top = Mth.lerp((1.0f - sB) - tMaxB, v0, v1);
                float uB_bot = Mth.lerp(sB + tMaxB, u0, u1);
                float vB_bot = Mth.lerp((1.0f - sB) + tMaxB, v0, v1);

                // Equal Jacobian (|d/ds| = |d/dt| = sqrt(2)) guarantees 1:1 square pixels with zero stretching
                float wA = tMaxA * totalLen;
                float wB = tMaxB * totalLen;

                RodVector pA_top = new RodVector(joints[i])
                        .fma(-wA, normals[i])
                        .fma(thickOffset, sideAxes[i]);
                RodVector pA_bot = new RodVector(joints[i])
                        .fma(wA, normals[i])
                        .fma(thickOffset, sideAxes[i]);
                RodVector pB_bot = new RodVector(joints[i + 1])
                        .fma(wB, normals[i + 1])
                        .fma(thickOffset, sideAxes[i + 1]);
                RodVector pB_top = new RodVector(joints[i + 1])
                        .fma(-wB, normals[i + 1])
                        .fma(thickOffset, sideAxes[i + 1]);

                RodVector normal = sideAxes[i];
                emitTexturedQuad(
                        consumer, pose, packedLight, color, normal,
                        pA_top, uA_top, vA_top,
                        pA_bot, uA_bot, vA_bot,
                        pB_bot, uB_bot, vB_bot,
                        pB_top, uB_top, vB_top
                );
            }
        }

        poseStack.popPose();
    }

    @Nullable
    private static TextureAtlasSprite resolveRodSprite(Minecraft mc, LocalPlayer player, ItemStack stack) {
        BakedModel model = mc.getItemRenderer().getModel(stack, player.level, player, 0);
        if (model == null) {
            return null;
        }
        List<BakedQuad> quads = model.getQuads(null, null, RandomSource.create(42L), ModelData.EMPTY, null);
        if (!quads.isEmpty()) {
            TextureAtlasSprite quadSprite = quads.get(0).getSprite();
            if (quadSprite != null) {
                return quadSprite;
            }
        }
        return model.getParticleIcon(ModelData.EMPTY);
    }

    /**
     * Shared Delta-Force-inspired color mapping for the 3D water fishing line.
     */
    public static int computeLineColor(boolean reeling, float tension, float overstressRatio, float time) {
        if (!reeling) {
            // Subtle translucent white nylon line while waiting for a bite
            return FastColor.ARGB32.color(185, 224, 236, 244);
        }
        if (tension < ReelingPhysics.YELLOW_THRESHOLD) {
            // Clean bright white-silver safe tension line
            float k = tension / ReelingPhysics.YELLOW_THRESHOLD;
            int r = (int) Mth.lerp(k, 238, 255);
            int g = (int) Mth.lerp(k, 248, 246);
            int b = (int) Mth.lerp(k, 255, 206);
            return FastColor.ARGB32.color(242, r, g, b);
        }
        if (tension < ReelingPhysics.RED_THRESHOLD) {
            // Crisp amber-gold yellow warning line
            float k = (tension - ReelingPhysics.YELLOW_THRESHOLD)
                    / (ReelingPhysics.RED_THRESHOLD - ReelingPhysics.YELLOW_THRESHOLD);
            int r = 255;
            int g = (int) Mth.lerp(k, 218, 120);
            int b = (int) Mth.lerp(k, 58, 24);
            return FastColor.ARGB32.color(250, r, g, b);
        }
        // High-energy crimson red critical line with warning pulse
        float pulseSpeed = 1.8f + overstressRatio * 2.6f;
        float pulse = 0.5f + 0.5f * Mth.sin(time * pulseSpeed);
        int r = 255;
        int g = (int) Mth.lerp(pulse * (0.35f + 0.55f * overstressRatio), 30, 195);
        int b = (int) Mth.lerp(pulse * (0.25f + 0.50f * overstressRatio), 30, 170);
        return FastColor.ARGB32.color(255, r, g, b);
    }

    private static void emitTexturedQuad(
            VertexConsumer consumer,
            PoseStack.Pose pose,
            int light,
            int argb,
            RodVector normal,
            RodVector p0, float u0, float v0,
            RodVector p1, float u1, float v1,
            RodVector p2, float u2, float v2,
            RodVector p3, float u3, float v3
    ) {
        consumer.vertex(pose.pose(), p0.x, p0.y, p0.z).color(argb).uv(u0, v0)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                .normal(pose.normal(), normal.x, normal.y, normal.z).endVertex();
        consumer.vertex(pose.pose(), p1.x, p1.y, p1.z).color(argb).uv(u1, v1)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                .normal(pose.normal(), normal.x, normal.y, normal.z).endVertex();
        consumer.vertex(pose.pose(), p2.x, p2.y, p2.z).color(argb).uv(u2, v2)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                .normal(pose.normal(), normal.x, normal.y, normal.z).endVertex();
        consumer.vertex(pose.pose(), p3.x, p3.y, p3.z).color(argb).uv(u3, v3)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                .normal(pose.normal(), normal.x, normal.y, normal.z).endVertex();
    }
}
