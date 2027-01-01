package com.forthefishking.client.render;

import com.forthefishking.core.SpecimenData;
import com.forthefishking.item.FishSpecimenItem;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Shared by both camera perspectives and the player model, including remote players. */
public final class SpecimenPose {
    private SpecimenPose() {}

    public static boolean usesBothArms(LivingEntity entity, SpecimenData fish) {
        ItemStack off = entity.getOffhandItem();
        boolean free = off.isEmpty() || (entity instanceof Player && off.getItem() instanceof FishSpecimenItem);
        return usesBothArms(fish, free);
    }

    static boolean usesBothArms(SpecimenData fish, boolean supportArmFree) {
        return supportArmFree && (fish.lengthCm() >= 75.0f || fish.tier().isLargeOrAbove());
    }

    public static boolean isShowcasing(LivingEntity entity) {
        return entity.isUsingItem() && entity.getUsedItemHand() == InteractionHand.MAIN_HAND
                && entity.getUseItem().getItem() instanceof FishSpecimenItem;
    }

    public static float lift(LivingEntity entity, float partialTick) {
        if (!isShowcasing(entity)) {
            return 0.0f;
        }
        float t = Mth.clamp((entity.getTicksUsingItem() + partialTick) / 5.0f, 0.0f, 1.0f);
        return t * t * (3.0f - 2.0f * t);
    }
}
