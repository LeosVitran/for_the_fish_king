package com.forthefishking.mixin;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.MobBucketItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Allows zero-dependency discovery of the underlying {@link EntityType} from any mod's fish bucket item.
 */
@Mixin(MobBucketItem.class)
public interface MobBucketItemAccessor {
    @Accessor("type")
    EntityType<?> forthefishking$getEntityType();
}
