package com.forthefishking.mixin.client;

import com.forthefishking.client.render.SpecimenItemRenderer;
import com.forthefishking.item.FishSpecimenItem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Intercepts third-person held {@link FishSpecimenItem} rendering so the 3D true-scale fish sits cleanly
 * in the player's palm, cradled across the chest, or hoisted proudly overhead when holding right-click —
 * instead of skewing sideways with the arm bone rotation.
 */
@Mixin(ItemInHandLayer.class)
public abstract class ItemInHandLayerMixin {

    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void forthefishking$renderThirdPersonSpecimen(
            LivingEntity livingEntity,
            ItemStack itemStack,
            ItemTransforms.TransformType displayContext,
            HumanoidArm arm,
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight,
            CallbackInfo ci
    ) {
        if (itemStack.isEmpty() || !(itemStack.getItem() instanceof FishSpecimenItem)) {
            return;
        }
        if (FishSpecimenItem.getSpecimenData(itemStack).isEmpty()) {
            return;
        }

        ModelPart torso = ((ItemInHandLayer<?, ?>) (Object) this).getParentModel() instanceof HumanoidModel<?> model
                ? model.body : null;
        SpecimenItemRenderer.renderThirdPersonHeldFish(livingEntity, itemStack, arm, torso, poseStack, buffer, packedLight);
        ci.cancel();
    }
}
