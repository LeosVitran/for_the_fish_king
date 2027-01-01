package com.forthefishking.mixin.client;

import com.forthefishking.client.render.SpecimenPose;
import com.forthefishking.core.SpecimenData;
import com.forthefishking.item.FishSpecimenItem;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Pose only the arms actually carrying the main-hand specimen. */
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
        if (!(main.getItem() instanceof FishSpecimenItem)) {
            return;
        }
        SpecimenData data = FishSpecimenItem.getSpecimenData(main).orElse(null);
        if (data == null) {
            return;
        }
        float lift = SpecimenPose.lift(entity, ageInTicks - entity.tickCount);
        boolean both = SpecimenPose.usesBothArms(entity, data);
        float singleAngle = Mth.lerp(Mth.clamp((data.lengthCm() - 35.0f) / 85.0f, 0.0f, 1.0f), -2.28f, -2.69f);
        if (both || entity.getMainArm() == HumanoidArm.RIGHT) {
            forthefishking$poseArm(rightArm, 1.0f, both, lift, singleAngle);
        }
        if (both || entity.getMainArm() == HumanoidArm.LEFT) {
            forthefishking$poseArm(leftArm, -1.0f, both, lift, singleAngle);
        }
    }

    @Unique
    private static void forthefishking$poseArm(ModelPart arm, float sign, boolean both, float lift, float singleAngle) {
        arm.xRot = both ? Mth.lerp(lift, -0.88f, -2.68f) : Mth.lerp(lift, -0.68f, singleAngle);
        arm.yRot = sign * (both ? Mth.lerp(lift, -0.26f, -0.14f) : Mth.lerp(lift, -0.16f, 0.18f));
        arm.zRot = sign * (both ? Mth.lerp(lift, -0.06f, 0.06f) : Mth.lerp(lift, -0.05f, -0.08f));
    }
}
