package com.forthefishking.mixin.client;

import com.forthefishking.client.reeling.DynamicFishingRodRenderer;
import com.forthefishking.client.render.SpecimenItemRenderer;
import com.forthefishking.item.FishSpecimenItem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.ItemAbilities;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * First-person handheld visual enhancements:
 * <ol>
 *   <li>Replaces the stiff flat cast fishing rod sprite with our flexing sprite-bending rod (Plan A) while a hook is cast.</li>
 *   <li>Renders held 3D {@link FishSpecimenItem} directly in Hand View Space unified with third-person rendering,
 *       smoothly centering the fish dead-center on screen when holding right-click.</li>
 * </ol>
 */
@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {

    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void forthefishking$renderDynamicFirstPersonItems(
            AbstractClientPlayer player,
            float partialTicks,
            float pitch,
            InteractionHand hand,
            float swingProgress,
            ItemStack stack,
            float equippedProgress,
            PoseStack poseStack,
            MultiBufferSource buffer,
            int combinedLight,
            CallbackInfo ci
    ) {
        Minecraft mc = Minecraft.getInstance();
        if (player != mc.player) {
            return;
        }

        // Offhand specimens are worn at the hip, never drawn in camera space.
        if (hand == InteractionHand.OFF_HAND && stack.getItem() instanceof FishSpecimenItem) {
            ci.cancel();
            return;
        }

        // 1. Dynamic flexing cast fishing rod (Plan A)
        if (player.fishing != null && stack.canPerformAction(ItemAbilities.FISHING_ROD_CAST)
                && DynamicFishingRodRenderer.useDynamicRod(player)) {
            if (hand == InteractionHand.OFF_HAND && player.getMainHandItem().canPerformAction(ItemAbilities.FISHING_ROD_CAST)) {
                return;
            }
            DynamicFishingRodRenderer.renderFirstPersonCastRod(player, stack, partialTicks, poseStack, buffer, combinedLight);
            ci.cancel();
            return;
        }

        // 2. Unified 3D handheld & right-click centered showcase for Fish Specimens
        if (stack.getItem() instanceof FishSpecimenItem && FishSpecimenItem.getSpecimenData(stack).isPresent()) {
            SpecimenItemRenderer.renderFirstPersonHeldFish(
                    player, stack, equippedProgress, swingProgress, partialTicks, poseStack, buffer, combinedLight
            );
            ci.cancel();
        }
    }
}
