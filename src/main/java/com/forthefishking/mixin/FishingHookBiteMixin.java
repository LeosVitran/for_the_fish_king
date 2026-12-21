package com.forthefishking.mixin;

import com.forthefishking.fishing.BiteHintTracker;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.projectile.FishingHook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Lightweight observation hook on {@link FishingHook#catchingFish(BlockPos)} to detect the exact tick
 * a fish bites, enabling authentic big-fish bite hints without interfering with retrieve() or Stardew Fishing.
 */
@Mixin(FishingHook.class)
public abstract class FishingHookBiteMixin {
    @Shadow
    private int nibble;

    @Shadow
    private int luck;

    @Unique
    private boolean forthefishking$wasNibbling;

    @Inject(method = "catchingFish", at = @At("HEAD"))
    private void forthefishking$captureBiteStateBefore(BlockPos pos, CallbackInfo ci) {
        this.forthefishking$wasNibbling = this.nibble > 0;
    }

    @Inject(method = "catchingFish", at = @At("TAIL"))
    private void forthefishking$detectBiteTransition(BlockPos pos, CallbackInfo ci) {
        FishingHook self = (FishingHook) (Object) this;
        if (self.level().isClientSide()) {
            return;
        }
        boolean isNibblingNow = this.nibble > 0;
        if (!this.forthefishking$wasNibbling && isNibblingNow) {
            BiteHintTracker.INSTANCE.onHookBite(self, this.luck);
        } else if (this.forthefishking$wasNibbling && !isNibblingNow) {
            BiteHintTracker.INSTANCE.clearForHook(self.getId());
        }
    }
}
