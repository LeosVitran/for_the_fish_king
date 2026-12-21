package com.forthefishking.mixin;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Allows the client trophy renderer to mark dummy display fish entities as "in water"
 * so vanilla and modded fish renderers keep them upright instead of flopping 90 degrees sideways.
 */
@Mixin(Entity.class)
public interface EntityTrophyAccessor {
    @Accessor("wasTouchingWater")
    void forthefishking$setWasTouchingWater(boolean wasTouchingWater);
}
