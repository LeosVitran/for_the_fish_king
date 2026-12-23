package com.forthefishking.mixin;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.MobBucketItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Uses Forge 1.19.2's {@code getFishType()} invoker so both vanilla and Forge MobBucketItems resolve cleanly.
 */
@Mixin(MobBucketItem.class)
public interface MobBucketItemAccessor {
    @Invoker(value = "getFishType", remap = false)
    EntityType<?> forthefishking$getEntityType();
}
