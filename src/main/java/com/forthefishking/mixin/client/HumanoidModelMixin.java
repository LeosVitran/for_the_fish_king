package com.forthefishking.mixin.client;

import com.forthefishking.client.render.SpecimenItemRenderer;
import com.forthefishking.core.SpecimenData;
import com.forthefishking.item.FishSpecimenItem;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Optional;

/**
 * Animates third-person arms for any player holding a {@link FishSpecimenItem}:
 * <ul>
 *   <li><b>Holding right-click (showcasing)</b>: Both arms hoist the fish proudly overhead in classic trophy pose.</li>
 *   <li><b>Carrying a Large / >= 75cm fish</b>: Both arms cradle the giant 3D fish horizontally across the chest.</li>
 *   <li><b>Carrying a small fish</b>: The holding arm raises gently to present the fish cleanly in hand.</li>
 * </ul>
 * Works seamlessly in third-person (F5) and for all multiplayer observers without extra network packets.
 */
@Mixin(HumanoidModel.class)
public abstract class HumanoidModelMixin<T extends LivingEntity> {
    @Shadow
    @Final
    public ModelPart rightArm;

    @Shadow
    @Final
    public ModelPart leftArm;

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void forthefishking$poseSpecimenHoldingArms(
            T entity,
            float limbSwing,
            float limbSwingAmount,
            float ageInTicks,
            float netHeadYaw,
            float headPitch,
            CallbackInfo ci
    ) {
        ItemStack main = entity.getMainHandItem();
        ItemStack off = entity.getOffhandItem();

        ItemStack heldSpecimen = ItemStack.EMPTY;
        HumanoidArm specimenArm = entity.getMainArm();

        if (main.getItem() instanceof FishSpecimenItem && FishSpecimenItem.getSpecimenData(main).isPresent()) {
            heldSpecimen = main;
            specimenArm = entity.getMainArm();
        } else if (off.getItem() instanceof FishSpecimenItem && FishSpecimenItem.getSpecimenData(off).isPresent()) {
            heldSpecimen = off;
            specimenArm = entity.getMainArm().getOpposite();
        }

        if (heldSpecimen.isEmpty()) {
            return;
        }

        Optional<SpecimenData> dataOpt = FishSpecimenItem.getSpecimenData(heldSpecimen);
        if (dataOpt.isEmpty()) {
            return;
        }

        boolean showcasing = entity.isUsingItem() && entity.getUseItem() == heldSpecimen;
        boolean twoHanded = showcasing || SpecimenItemRenderer.shouldHoldTwoHanded(dataOpt.get());

        if (showcasing) {
            // Proudly hoist both arms overhead to showcase the trophy fish!
            this.rightArm.xRot = -2.48f;
            this.leftArm.xRot = -2.48f;
            this.rightArm.yRot = -0.14f;
            this.leftArm.yRot = 0.14f;
            this.rightArm.zRot = -0.22f;
            this.leftArm.zRot = 0.22f;
        } else if (twoHanded) {
            // Cradle giant fish horizontally across chest with both forearms
            this.rightArm.xRot = -0.88f;
            this.leftArm.xRot = -0.88f;
            this.rightArm.yRot = -0.26f;
            this.leftArm.yRot = 0.26f;
            this.rightArm.zRot = -0.06f;
            this.leftArm.zRot = 0.06f;
        } else {
            // Small fish gently presented in single carrying arm
            ModelPart activeArm = (specimenArm == HumanoidArm.RIGHT) ? this.rightArm : this.leftArm;
            float sign = (specimenArm == HumanoidArm.RIGHT) ? 1.0f : -1.0f;
            activeArm.xRot = -0.68f;
            activeArm.yRot = -0.16f * sign;
            activeArm.zRot = -0.05f * sign;
        }
    }
}
