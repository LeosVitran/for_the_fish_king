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
import com.mojang.math.Vector3f;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.client.model.data.ModelData;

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

    /** Specimens at or above this length (cm) or Large+ grade are cradled two-handed in third person. */
    public static final float TWO_HAND_HOLD_MIN_CM = 75.0f;

    public SpecimenItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    public static boolean shouldHoldTwoHanded(SpecimenData data) {
        return data != null && (data.lengthCm() >= TWO_HAND_HOLD_MIN_CM || data.tier().isLargeOrAbove());
    }

    @Override
    public void renderByItem(
            ItemStack stack,
            ItemTransforms.TransformType displayContext,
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

    /**
     * Renders the true-scale 3D fish specimen directly in a player's third-person model space
     * (called from {@code ItemInHandLayerMixin}), supporting:
     * <ul>
     *   <li><b>Hold right-click showcase</b>: raised proudly overhead between both hands facing forward.</li>
     *   <li><b>Two-handed big fish carry</b> ({@code >= 75cm} or {@code LARGE+}): cradled horizontally across the chest.</li>
     *   <li><b>One-handed small fish carry</b>: held cleanly in the carrying palm at the side.</li>
     * </ul>
     * Automatically synced to every multiplayer observer via vanilla {@code LivingEntity#isUsingItem()}!
     */
    public static void renderThirdPersonHeldFish(
            LivingEntity entity,
            ItemStack stack,
            HumanoidArm arm,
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

        boolean showcasing = entity.isUsingItem() && entity.getUseItem() == stack;
        boolean twoHanded = showcasing || shouldHoldTwoHanded(data);

        // Exact 1:1 world metric scale matching wall-mounted specimens (no artificial 2.4m cap!)
        float targetBlocks = FishSpec.computeMetricLengthBlocks(data.lengthCm()) * spec.renderScaleMultiplier();
        float partialTick = mc.getFrameTime();
        float animTime = (mc.level.getGameTime() % 24000L) + partialTick;

        // Vanilla PlayerRenderer applies scale(0.9375f) to player models; undo it so held fish match wall mounts 1:1.000
        float entityScaleComp = (entity instanceof Player) ? (1.0f / 0.9375f) : 1.0f;
        float giantExtra = Math.max(0.0f, targetBlocks - 1.20f);

        poseStack.pushPose();

        // Player/Humanoid model space: origin at neck/shoulders, +Y DOWN, -Z FORWARD, -X RIGHT / +X LEFT
        if (showcasing) {
            // Proudly hoisted overhead between both raised hands; lift giant fish higher so they clear the head cleanly
            float bob = Mth.sin((entity.tickCount + partialTick) * 0.14f) * 0.025f;
            float headClearance = Math.min(0.45f, giantExtra * 0.14f);
            poseStack.translate(0.0, -0.78 - headClearance + bob, -0.22 - Math.min(0.18f, giantExtra * 0.05f));
        } else if (twoHanded) {
            // Cradled horizontally across the chest; push giant fish slightly forward so dorsal/pectoral fins don't clip the torso
            float torsoClearance = Math.min(0.36f, giantExtra * 0.10f);
            poseStack.translate(0.0, 0.34, -0.52 - torsoClearance);
        } else {
            // Held cleanly in the single carrying hand
            float xSide = (arm == HumanoidArm.RIGHT) ? -0.34f : 0.34f;
            poseStack.translate(xSide, 0.44, -0.44);
        }

        // Undo LivingEntityRenderer's (-1, -1, 1) Y-inversion AND PlayerRenderer's 0.9375f scale for true 1:1 world size
        poseStack.scale(-entityScaleComp, -entityScaleComp, entityScaleComp);

        // Face full side profile toward forward viewers (+Z in restored upright space faces backward; -Z faces forward)
        // Turning Y by 180 deg puts the fish's flank cleanly parallel to the player's shoulders, facing outward in front!
        poseStack.mulPose(Vector3f.YP.rotationDegrees(180.0f));
        if (showcasing) {
            // Slight triumphant upward tilt when hoisted overhead
            poseStack.mulPose(Vector3f.XP.rotationDegrees(-8.0f));
        } else if (twoHanded) {
            // Natural slight diagonal cradle tilt
            poseStack.mulPose(Vector3f.ZP.rotationDegrees(6.0f));
        } else {
            // Small fish angled slightly forward/downward in hand
            float armSign = (arm == HumanoidArm.RIGHT) ? 1.0f : -1.0f;
            poseStack.mulPose(Vector3f.YP.rotationDegrees(-25.0f * armSign));
            poseStack.mulPose(Vector3f.ZP.rotationDegrees(14.0f * armSign));
        }

        renderUniversal3DFishCentered(
                mc, stack, data, spec, targetBlocks,
                arm == HumanoidArm.LEFT, animTime,
                poseStack, bufferSource, packedLight
        );

        poseStack.popPose();
    }

    /**
     * Renders the true-scale 3D fish specimen directly in first-person Hand View Space
     * (called at {@code HEAD} of {@code ItemInHandRenderer#renderArmWithItem}), unified with
     * {@link #renderThirdPersonHeldFish} so orientation, scale proportions, variant shimmer,
     * and showcase posing stay 100% consistent across perspectives:
     * <ul>
     *   <li><b>Hold right-click showcase</b>: smoothly brings the fish dead-center in the middle of the screen
     *       at full physical proportions with gentle showcase sway & bobbing.</li>
     *   <li><b>Two-handed big fish carry</b>: held horizontally near lower foreground without obscuring crosshair.</li>
     *   <li><b>One-handed small fish carry</b>: presented cleanly on the active hand side.</li>
     * </ul>
     */
    public static void renderFirstPersonHeldFish(
            AbstractClientPlayer player,
            InteractionHand hand,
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

        HumanoidArm arm = (hand == InteractionHand.MAIN_HAND) ? player.getMainArm() : player.getMainArm().getOpposite();
        float armSign = (arm == HumanoidArm.RIGHT) ? 1.0f : -1.0f;
        boolean showcasing = player.isUsingItem() && player.getUsedItemHand() == hand;
        boolean twoHandedIdle = shouldHoldTwoHanded(data);

        float useTicks = showcasing
                ? (stack.getUseDuration() - player.getUseItemRemainingTicks()) + partialTicks
                : 0.0f;
        float easeIn = showcasing ? Mth.clamp(useTicks / 5.0f, 0.0f, 1.0f) : 0.0f;
        float smooth = easeIn * easeIn * (3.0f - 2.0f * easeIn);

        // Exact 1:1 metric scale matching wall mounts & third-person holding (no size cap!)
        float targetBlocks = FishSpec.computeMetricLengthBlocks(data.lengthCm()) * spec.renderScaleMultiplier();

        float equipDrop = -equippedProgress * 0.48f * (1.0f - smooth);
        float swingSin = Mth.sin(Mth.sqrt(swingProgress) * Mth.PI);
        float swingDip = -swingSin * 0.12f * (1.0f - smooth);

        // Idle framing matches 3rd-person carry style; dynamically steps back for giant fish so they stay clear of the near plane
        float idleX = (twoHandedIdle ? 0.22f : 0.44f) * armSign;
        float idleY = (twoHandedIdle
                ? -0.34f - Mth.clamp((targetBlocks - 1.0f) * 0.10f, 0.0f, 0.36f)
                : -0.30f) + equipDrop + swingDip;
        float idleZ = twoHandedIdle
                ? -Mth.clamp(0.76f + targetBlocks * 0.50f, 0.86f, 3.05f)
                : -Mth.clamp(0.68f + targetBlocks * 0.32f, 0.76f, 1.20f);
        float idleYaw = (twoHandedIdle ? -10.0f : -22.0f) * armSign;
        float idlePitch = 4.0f;
        float idleRoll = twoHandedIdle ? 6.0f : (-10.0f * armSign);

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
        poseStack.mulPose(Vector3f.YP.rotationDegrees(yaw));
        poseStack.mulPose(Vector3f.XP.rotationDegrees(pitch));
        poseStack.mulPose(Vector3f.ZP.rotationDegrees(roll));

        renderUniversal3DFishCentered(
                mc, stack, data, spec, targetBlocks,
                arm == HumanoidArm.LEFT, animTime,
                poseStack, bufferSource, packedLight
        );

        poseStack.popPose();
    }

    private void renderFirstOrFallbackHandheldFish(
            Minecraft mc,
            ItemStack stack,
            SpecimenData data,
            ItemTransforms.TransformType displayContext,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight
    ) {
        FishSpec spec = FishSpecManager.INSTANCE.resolve(data.sourceItem());
        float rawBlocks = FishSpec.computeMetricLengthBlocks(data.lengthCm()) * spec.renderScaleMultiplier();
        boolean isFirstPerson = displayContext == ItemTransforms.TransformType.FIRST_PERSON_RIGHT_HAND
                || displayContext == ItemTransforms.TransformType.FIRST_PERSON_LEFT_HAND;
        boolean isLeft = displayContext == ItemTransforms.TransformType.FIRST_PERSON_LEFT_HAND
                || displayContext == ItemTransforms.TransformType.THIRD_PERSON_LEFT_HAND;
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
            poseStack.mulPose(Vector3f.YP.rotationDegrees(-22.0f * handSign));
            poseStack.mulPose(Vector3f.XP.rotationDegrees(6.0f));
            poseStack.mulPose(Vector3f.ZP.rotationDegrees(-8.0f * handSign));
        } else {
            // Fallback for non-player third-person holders (armor stands / mobs)
            poseStack.translate(0.0, 0.08, -0.08);
            poseStack.mulPose(Vector3f.YP.rotationDegrees(90.0f * handSign));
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
                    poseStack.mulPose(Vector3f.YP.rotationDegrees(180.0f));
                }
                if (spec.yawOffset() != 0.0f) {
                    poseStack.mulPose(Vector3f.YP.rotationDegrees(spec.yawOffset()));
                }
                if (spec.pitchOffset() != 0.0f) {
                    poseStack.mulPose(Vector3f.XP.rotationDegrees(spec.pitchOffset()));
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
            Optional<ItemStack> dispOpt = Registry.ITEM.getOptional(spec.displayItem().get()).map(ItemStack::new);
            if (dispOpt.isPresent() && !dispOpt.get().isEmpty()) {
                poseStack.pushPose();
                if (flipped) {
                    poseStack.mulPose(Vector3f.YP.rotationDegrees(180.0f));
                }
                poseStack.scale(targetBlocks, targetBlocks * variant.heightScale(), targetBlocks);
                itemRenderer.renderStatic(
                        dispOpt.get(), ItemTransforms.TransformType.FIXED, fishLight, OverlayTexture.NO_OVERLAY,
                        poseStack, variantBuffer, 0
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
            poseStack.mulPose(Vector3f.YP.rotationDegrees(180.0f));
        }
        poseStack.mulPose(Vector3f.ZP.rotationDegrees(-45.0f));
        poseStack.scale(targetBlocks, targetBlocks * variant.heightScale(), 1.15f);
        itemRenderer.renderStatic(
                sourceFish, ItemTransforms.TransformType.FIXED, fishLight, OverlayTexture.NO_OVERLAY,
                poseStack, variantBuffer, 0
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
            if (ModItems.EMPTY_LIVE_FISH_BAG.isPresent()) {
                ItemStack bagBackdrop = new ItemStack(ModItems.EMPTY_LIVE_FISH_BAG.get());
                poseStack.pushPose();
                poseStack.translate(0.0, 0.0, -0.05);
                poseStack.scale(1.02f, 1.02f, 0.85f);
                itemRenderer.renderStatic(
                        bagBackdrop, ItemTransforms.TransformType.FIXED, packedLight, OverlayTexture.NO_OVERLAY,
                        poseStack, bufferSource, 0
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
                sourceFish, ItemTransforms.TransformType.FIXED, fishLight, OverlayTexture.NO_OVERLAY,
                poseStack, fishBuffer, 0
        );
        poseStack.popPose();

        poseStack.popPose();
    }

    private static boolean isHandheldContext(ItemTransforms.TransformType ctx) {
        return ctx == ItemTransforms.TransformType.FIRST_PERSON_RIGHT_HAND
                || ctx == ItemTransforms.TransformType.FIRST_PERSON_LEFT_HAND
                || ctx == ItemTransforms.TransformType.THIRD_PERSON_RIGHT_HAND
                || ctx == ItemTransforms.TransformType.THIRD_PERSON_LEFT_HAND;
    }
}
