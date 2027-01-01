package com.forthefishking.client.render;

import com.forthefishking.core.FishVariant;
import com.forthefishking.core.SpecimenData;
import com.forthefishking.data.FishSpec;
import com.forthefishking.data.FishSpecManager;
import com.forthefishking.item.FishSpecimenItem;
import com.forthefishking.item.LiveFishBagItem;
import com.forthefishking.registry.ModItems;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.client.model.data.ModelData;

import java.util.Optional;

/**
 * Custom BEWLR shared by {@code forthefishking:fish_specimen} and {@code forthefishking:live_fish_bag}.
 * <ul>
 *   <li>In inventory/GUI/ground: renders a clear oak plaque (or transport bag) icon so specimens never get confused with raw food.</li>
 *   <li>When held in hand (1st-person or 3rd-person): renders the actual 3D fish specimen (via our 4-level
 *       universal Entity/GeckoLib/Blockbench pipeline) scaled to real physical size so players visibly hold
 *       and showcase giant Fish Kings in both first-person and multiplayer third-person!</li>
 * </ul>
 */
public class SpecimenItemRenderer extends BlockEntityWithoutLevelRenderer {
    private static final ItemStack FALLBACK_FISH = new ItemStack(Items.COD);

    public SpecimenItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(
            ItemStack stack,
            ItemDisplayContext displayContext,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight,
            int packedOverlay
    ) {
        Minecraft mc = Minecraft.getInstance();
        boolean isLiveBag = stack.getItem() instanceof LiveFishBagItem;

        // First-person / third-person handheld Fish Specimen -> render the true 3D fish body directly!
        if (!isLiveBag && isHandheldContext(displayContext)) {
            Optional<SpecimenData> dataOpt = FishSpecimenItem.getSpecimenData(stack);
            if (dataOpt.isPresent() && mc.level != null) {
                renderFirstOrFallbackHandheldFish(mc, stack, dataOpt.get(), displayContext, poseStack, bufferSource, packedLight);
                return;
            }
        }

        // Inventory / Ground / Fixed / Live Fish Bag -> plaque or bag framed icon
        renderIconBadge(mc, stack, isLiveBag, poseStack, bufferSource, packedLight, packedOverlay);
    }

    /** Render in model space before the vanilla hand layer applies any arm rotations. */
    public static void renderThirdPersonHeldFish(
            LivingEntity entity,
            ItemStack stack,
            HumanoidArm arm,
            ModelPart torso,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight
    ) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        Optional<SpecimenData> dataOpt = FishSpecimenItem.getSpecimenData(stack);
        if (dataOpt.isEmpty()) {
            return;
        }
        SpecimenData data = dataOpt.get();
        FishSpec spec = FishSpecManager.INSTANCE.resolve(data.sourceItem());

        float targetBlocks = FishSpec.computeMetricLengthBlocks(data.lengthCm()) * spec.renderScaleMultiplier();
        float partialTick = mc.getTimer().getGameTimeDeltaPartialTick(true);
        float animTime = (mc.level.getGameTime() % 24000L) + partialTick;
        float side = arm == HumanoidArm.RIGHT ? -1.0f : 1.0f;

        // Counter PlayerRenderer's scale for both hand-held and belt-mounted specimens.
        float scale = entity instanceof Player ? 1.0f / 0.9375f : 1.0f;
        poseStack.pushPose();
        if (entity instanceof Player && arm != entity.getMainArm()) {
            if (torso != null) {
                torso.translateAndRotate(poseStack);
            }
            // Keep the clip on the belt and let thicker fish sit farther out from the hip.
            float length = targetBlocks * scale;
            float hip = 0.30f + length * 0.10f;
            poseStack.pushPose();
            poseStack.translate(side * 0.285f, 0.72f, 0.0f);
            poseStack.scale(0.14f, 0.15f, 0.075f);
            poseStack.translate(-0.5f, -0.5f, -0.5f);
            mc.getBlockRenderer().renderSingleBlock(Blocks.GOLD_BLOCK.defaultBlockState(), poseStack,
                    bufferSource, packedLight, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
            poseStack.popPose();

            // Run lengthwise along the waist with the head forward and the tail behind the player.
            float sway = Mth.sin(entity.walkAnimation.position(partialTick)) * entity.walkAnimation.speed(partialTick);
            poseStack.translate(side * hip, 0.80f, 0.0f);
            poseStack.mulPose(Axis.XP.rotationDegrees(3.0f * sway));
            poseStack.translate(0.0f, 0.0f, length * 0.22f);
            poseStack.mulPose(Axis.YP.rotationDegrees(side * 90.0f));
            poseStack.scale(scale, -scale, -scale);
        } else {
            boolean both = SpecimenPose.usesBothArms(entity, data);
            float lift = SpecimenPose.lift(entity, partialTick);
            float extra = Math.max(0.0f, targetBlocks - 1.20f);
            float bob = Mth.sin((entity.tickCount + partialTick) * 0.14f) * 0.018f;
            float idleZ = both ? -0.52f - Math.min(0.36f, extra * 0.10f) : -0.44f;
            float raisedY = (both ? -0.62f : -0.37f - Mth.clamp(targetBlocks - 0.35f, 0.0f, 0.85f) * 0.29f)
                    - Math.min(0.85f, extra * 0.235f);
            float raisedZ = both ? -0.35f - Math.min(0.18f, extra * 0.05f) : -0.50f;
            poseStack.translate(
                    both ? 0.0f : side * Mth.lerp(lift, 0.34f, 0.47f),
                    Mth.lerp(lift, both ? 0.34f : 0.44f, raisedY + bob),
                    Mth.lerp(lift, idleZ, raisedZ) - 0.16f * Mth.sin(lift * Mth.PI)
            );
            poseStack.scale(-scale, -scale, scale);
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0f + (both ? 0.0f : 25.0f * side * (1.0f - lift))));
            poseStack.mulPose(Axis.XP.rotationDegrees(-8.0f * lift));
            poseStack.mulPose(Axis.ZP.rotationDegrees((both ? 6.0f : -14.0f * side) * (1.0f - lift)));
        }

        renderUniversal3DFishCentered(
                mc, stack, data, spec, targetBlocks,
                arm == HumanoidArm.LEFT, animTime,
                poseStack, bufferSource, packedLight
        );

        poseStack.popPose();
    }

    /**
     * First-person main-hand poses share the grip and lift timing with the player model.
     * <ul>
     *   <li><b>Hold right-click showcase</b>: smoothly brings the fish dead-center in the middle of the screen
     *       at full physical proportions with gentle showcase sway & bobbing.</li>
     *   <li><b>Two-handed big fish carry</b>: held horizontally near lower foreground without obscuring crosshair.</li>
     *   <li><b>One-handed small fish carry</b>: presented cleanly on the active hand side.</li>
     * </ul>
     */
    public static void renderFirstPersonHeldFish(
            AbstractClientPlayer player,
            ItemStack stack,
            float equippedProgress,
            float swingProgress,
            float partialTicks,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight
    ) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        Optional<SpecimenData> dataOpt = FishSpecimenItem.getSpecimenData(stack);
        if (dataOpt.isEmpty()) {
            return;
        }
        SpecimenData data = dataOpt.get();
        FishSpec spec = FishSpecManager.INSTANCE.resolve(data.sourceItem());

        HumanoidArm arm = player.getMainArm();
        float armSign = (arm == HumanoidArm.RIGHT) ? 1.0f : -1.0f;
        boolean twoHanded = SpecimenPose.usesBothArms(player, data);
        float smooth = SpecimenPose.lift(player, partialTicks);
        float useTicks = player.getTicksUsingItem() + partialTicks;

        // Exact 1:1 metric scale matching wall mounts & third-person holding (no size cap!)
        float targetBlocks = FishSpec.computeMetricLengthBlocks(data.lengthCm()) * spec.renderScaleMultiplier();

        float equipDrop = -equippedProgress * 0.48f * (1.0f - smooth);
        float swingSin = Mth.sin(Mth.sqrt(swingProgress) * Mth.PI);
        float swingDip = -swingSin * 0.12f * (1.0f - smooth);

        // Idle framing matches 3rd-person carry style; dynamically steps back for giant fish so they stay clear of the near plane
        float idleX = (twoHanded ? 0.22f : 0.44f) * armSign;
        float idleY = (twoHanded
                ? -0.34f - Mth.clamp((targetBlocks - 1.0f) * 0.10f, 0.0f, 0.36f)
                : -0.30f) + equipDrop + swingDip;
        float idleZ = twoHanded
                ? -Mth.clamp(0.76f + targetBlocks * 0.50f, 0.86f, 3.05f)
                : -Mth.clamp(0.68f + targetBlocks * 0.32f, 0.76f, 1.20f);
        float idleYaw = (twoHanded ? -10.0f : -22.0f) * armSign;
        float idlePitch = 4.0f;
        float idleRoll = twoHanded ? 6.0f : (-10.0f * armSign);

        // Right-click showcase framing: dead center of screen, dynamically distanced so both 22cm and 450cm fit cleanly
        float bob = Mth.sin((player.tickCount + partialTicks) * 0.14f) * 0.018f;
        float showcaseX = 0.0f;
        float showcaseY = -0.02f + bob;
        float showcaseZ = -Mth.clamp(0.56f + targetBlocks * 0.56f, 0.72f, 3.30f);
        float showcaseYaw = Mth.sin(useTicks * 0.055f) * 14.0f;
        float showcasePitch = -8.0f;
        float showcaseRoll = 0.0f;

        float x = Mth.lerp(smooth, idleX, showcaseX);
        float y = Mth.lerp(smooth, idleY, showcaseY);
        float z = Mth.lerp(smooth, idleZ, showcaseZ);
        float yaw = Mth.lerp(smooth, idleYaw, showcaseYaw);
        float pitch = Mth.lerp(smooth, idlePitch, showcasePitch);
        float roll = Mth.lerp(smooth, idleRoll, showcaseRoll);

        float animTime = (mc.level.getGameTime() % 24000L) + partialTicks;

        poseStack.pushPose();
        poseStack.translate(x, y, z);
        // Anchor the hands below the belly, following the lift and bob but not the fish's rotation.
        if (smooth > 0.0f && !player.isInvisible()
                && mc.getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer renderer) {
            float gripX = targetBlocks * (twoHanded ? 0.205f : 0.065f);
            float gripY = -targetBlocks * 0.105f + z * (0.035f + (1.0f - smooth) * 0.65f);
            renderSupportingArm(renderer, player, arm, gripX, gripY, -z, poseStack, bufferSource, packedLight);
            if (twoHanded) {
                renderSupportingArm(renderer, player, arm.getOpposite(), gripX, gripY, -z, poseStack, bufferSource, packedLight);
            }
        }
        poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
        poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
        poseStack.mulPose(Axis.ZP.rotationDegrees(roll));

        renderUniversal3DFishCentered(
                mc, stack, data, spec, targetBlocks,
                arm == HumanoidArm.LEFT, animTime,
                poseStack, bufferSource, packedLight
        );

        poseStack.popPose();
    }

    /**
     * Align the vanilla hand tip (model Y = 12 pixels) with the grip. Scale along the arm
     * separately so the sleeve reaches past the bottom edge at every showcase distance.
     */
    private static void renderSupportingArm(PlayerRenderer renderer, AbstractClientPlayer player,
                                            HumanoidArm arm, float gripX, float gripY, float distance,
                                            PoseStack poses, MultiBufferSource buffers, int light) {
        float side = arm == HumanoidArm.RIGHT ? 1.0f : -1.0f;
        float scale = distance * 0.68f;
        poses.pushPose();
        try {
            poses.translate(side * gripX, gripY, -distance * 0.05f);
            poses.mulPose(Axis.ZP.rotationDegrees(side * 30.0f));
            poses.mulPose(Axis.XP.rotationDegrees(-36.0f));
            poses.mulPose(Axis.YP.rotationDegrees(180.0f));
            poses.scale(scale, distance * 1.09f, scale);
            poses.translate(side * 5.25f / 16.0f, -12.0f / 16.0f, 0.0f);
            if (arm == HumanoidArm.RIGHT) {
                renderer.renderRightHand(poses, buffers, light, player);
            } else {
                renderer.renderLeftHand(poses, buffers, light, player);
            }
        } finally {
            poses.popPose();
        }
    }

    private void renderFirstOrFallbackHandheldFish(
            Minecraft mc,
            ItemStack stack,
            SpecimenData data,
            ItemDisplayContext displayContext,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight
    ) {
        FishSpec spec = FishSpecManager.INSTANCE.resolve(data.sourceItem());
        float rawBlocks = FishSpec.computeMetricLengthBlocks(data.lengthCm()) * spec.renderScaleMultiplier();
        boolean isFirstPerson = displayContext == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                || displayContext == ItemDisplayContext.FIRST_PERSON_LEFT_HAND;
        boolean isLeft = displayContext == ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                || displayContext == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        float handSign = isLeft ? -1.0f : 1.0f;

        // Use exact wall-mount metric scale for fallback holders (armor stands, mobs, etc.)
        float targetBlocks = rawBlocks;

        float animTime = mc.level != null ? (mc.level.getGameTime() % 24000L) : 0.0f;

        poseStack.pushPose();
        // BEWLR origin is [0..1] item corner; center at (0.5, 0.5, 0.5)
        poseStack.translate(0.5, 0.5, 0.5);

        if (isFirstPerson) {
            // Angle the 3D fish gracefully toward the player's eyes so its full flank, fins, and morph shine clearly
            poseStack.translate(-0.08 * handSign, 0.06, -0.05);
            poseStack.mulPose(Axis.YP.rotationDegrees(-22.0f * handSign));
            poseStack.mulPose(Axis.XP.rotationDegrees(6.0f));
            poseStack.mulPose(Axis.ZP.rotationDegrees(-8.0f * handSign));
        } else {
            // Fallback for non-player third-person holders (armor stands / mobs)
            poseStack.translate(0.0, 0.08, -0.08);
            poseStack.mulPose(Axis.YP.rotationDegrees(90.0f * handSign));
        }

        renderUniversal3DFishCentered(
                mc, stack, data, spec, targetBlocks,
                isLeft, animTime,
                poseStack, bufferSource, packedLight
        );

        poseStack.popPose();
    }

    /**
     * 4-Level Universal 3D Fish Rendering Pipeline centered at {@code (0, 0, 0)} with unified metric length:
     * Entity/GeckoLib -> Blockbench 3D JSON -> External Display Item -> 2D Extruded Item.
     */
    private static void renderUniversal3DFishCentered(
            Minecraft mc,
            ItemStack specimenStack,
            SpecimenData data,
            FishSpec spec,
            float targetBlocks,
            boolean flipped,
            float animTime,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight
    ) {
        // Level 1: Living 3D Entity (Vanilla + GeckoLib modded fish)
        if (TrophyEntityRenderer.tryRenderForHandheld(
                mc.level, data, spec, targetBlocks, flipped, animTime, poseStack, bufferSource, packedLight)) {
            return;
        }

        FishVariant variant = data.variant();
        MultiBufferSource variantBuffer = TintedMultiBufferSource.wrapIfNeeded(bufferSource, variant, animTime);
        int fishLight = TintedMultiBufferSource.adjustPackedLight(packedLight, variant);

        // Level 2: Dedicated or template Blockbench 3D JSON model
        if (spec.model().isPresent()) {
            ResourceLocation modelId = spec.model().get();
            BakedModel fishModel = SpecimenModelRegistry.getBakedModel(modelId);
            if (fishModel != null) {
                TrophyEntityRenderer.MeasuredBounds bounds = SpecimenMountRenderer.getOrMeasureBakedModelBounds(modelId, fishModel);
                float modelSpanX = Math.max(0.20f, bounds.spanX());
                float scale = Mth.clamp(targetBlocks / modelSpanX, 0.15f, 5.5f);
                RenderType renderType = RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS);
                VertexConsumer consumer = variantBuffer.getBuffer(renderType);
                ModelBlockRenderer blockRenderer = mc.getBlockRenderer().getModelRenderer();

                poseStack.pushPose();
                if (flipped) {
                    poseStack.mulPose(Axis.YP.rotationDegrees(180.0f));
                }
                if (spec.yawOffset() != 0.0f) {
                    poseStack.mulPose(Axis.YP.rotationDegrees(spec.yawOffset()));
                }
                if (spec.pitchOffset() != 0.0f) {
                    poseStack.mulPose(Axis.XP.rotationDegrees(spec.pitchOffset()));
                }
                poseStack.scale(scale, scale * variant.heightScale(), Math.min(scale * variant.thicknessScale(), 2.35f));
                poseStack.translate(-bounds.centerX(), -bounds.centerY(), -bounds.centerZ());
                blockRenderer.renderModel(
                        poseStack.last(), consumer, null, fishModel,
                        1.0f, 1.0f, 1.0f, fishLight, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, renderType
                );
                poseStack.popPose();
                return;
            }
        }

        // Level 3: External 3D display item override
        ItemRenderer itemRenderer = mc.getItemRenderer();
        if (spec.displayItem().isPresent()) {
            Optional<ItemStack> dispOpt = BuiltInRegistries.ITEM.getOptional(spec.displayItem().get()).map(ItemStack::new);
            if (dispOpt.isPresent() && !dispOpt.get().isEmpty()) {
                poseStack.pushPose();
                if (flipped) {
                    poseStack.mulPose(Axis.YP.rotationDegrees(180.0f));
                }
                poseStack.scale(targetBlocks, targetBlocks * variant.heightScale(), targetBlocks);
                itemRenderer.renderStatic(
                        dispOpt.get(), ItemDisplayContext.FIXED, fishLight, OverlayTexture.NO_OVERLAY,
                        poseStack, variantBuffer, mc.level, 0
                );
                poseStack.popPose();
                return;
            }
        }

        // Level 4: Universal 2D extruded item fallback
        ItemStack sourceFish = FishSpecimenItem.getSourceItemStack(specimenStack);
        if (sourceFish.isEmpty()) {
            sourceFish = FALLBACK_FISH;
        }
        poseStack.pushPose();
        if (flipped) {
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0f));
        }
        poseStack.mulPose(Axis.ZP.rotationDegrees(-45.0f));
        poseStack.scale(targetBlocks, targetBlocks * variant.heightScale(), 1.15f);
        itemRenderer.renderStatic(
                sourceFish, ItemDisplayContext.FIXED, fishLight, OverlayTexture.NO_OVERLAY,
                poseStack, variantBuffer, mc.level, 0
        );
        poseStack.popPose();
    }

    private void renderIconBadge(
            Minecraft mc,
            ItemStack stack,
            boolean isLiveBag,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight,
            int packedOverlay
    ) {
        ItemRenderer itemRenderer = mc.getItemRenderer();
        ModelBlockRenderer blockRenderer = mc.getBlockRenderer().getModelRenderer();

        poseStack.pushPose();
        poseStack.translate(0.5, 0.5, 0.5);

        if (isLiveBag) {
            if (ModItems.EMPTY_LIVE_FISH_BAG.isBound()) {
                ItemStack bagBackdrop = new ItemStack(ModItems.EMPTY_LIVE_FISH_BAG.get());
                poseStack.pushPose();
                poseStack.translate(0.0, 0.0, -0.05);
                poseStack.scale(1.02f, 1.02f, 0.85f);
                itemRenderer.renderStatic(
                        bagBackdrop, ItemDisplayContext.FIXED, packedLight, OverlayTexture.NO_OVERLAY,
                        poseStack, bufferSource, mc.level, 0
                );
                poseStack.popPose();
            }
        } else {
            BakedModel plaqueModel = SpecimenModelRegistry.getBakedModel(SpecimenModelRegistry.OAK_MOUNT_MODEL);
            if (plaqueModel != null) {
                RenderType renderType = RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS);
                VertexConsumer consumer = bufferSource.getBuffer(renderType);

                poseStack.pushPose();
                poseStack.translate(0.0, 0.0, -0.06);
                poseStack.scale(0.95f, 0.95f, 0.85f);
                poseStack.translate(-0.5, -0.5, -0.46875);
                blockRenderer.renderModel(
                        poseStack.last(), consumer, null, plaqueModel,
                        1.0f, 1.0f, 1.0f, packedLight, packedOverlay, ModelData.EMPTY, renderType
                );
                poseStack.popPose();
            }
        }

        ItemStack sourceFish = isLiveBag
                ? LiveFishBagItem.getSourceItemStack(stack)
                : FishSpecimenItem.getSourceItemStack(stack);
        if (sourceFish.isEmpty()) {
            sourceFish = FALLBACK_FISH;
        }

        Optional<SpecimenData> dataOpt = isLiveBag
                ? LiveFishBagItem.getSpecimenData(stack)
                : FishSpecimenItem.getSpecimenData(stack);
        FishVariant variant = dataOpt.map(SpecimenData::variant).orElse(FishVariant.NORMAL);
        float baseScale = isLiveBag ? 0.68f : 0.76f;
        float fishScale = dataOpt.map(d -> d.tier().isFishKing() ? baseScale + 0.08f : baseScale).orElse(baseScale);
        float animTime = mc.level != null ? (mc.level.getGameTime() % 24000L) : 0.0f;
        MultiBufferSource fishBuffer = TintedMultiBufferSource.wrapIfNeeded(bufferSource, variant, animTime);
        int fishLight = TintedMultiBufferSource.adjustPackedLight(packedLight, variant);

        poseStack.pushPose();
        poseStack.translate(0.0, isLiveBag ? -0.04 : 0.01, 0.06);
        poseStack.scale(fishScale, fishScale * variant.heightScale(), 0.85f);
        itemRenderer.renderStatic(
                sourceFish, ItemDisplayContext.FIXED, fishLight, OverlayTexture.NO_OVERLAY,
                poseStack, fishBuffer, mc.level, 0
        );
        poseStack.popPose();

        poseStack.popPose();
    }

    private static boolean isHandheldContext(ItemDisplayContext ctx) {
        return ctx == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                || ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                || ctx == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
    }
}
