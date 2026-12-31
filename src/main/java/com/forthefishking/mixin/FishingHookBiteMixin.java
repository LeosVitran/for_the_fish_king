package com.forthefishking.mixin;

import com.forthefishking.fishing.BiteHintTracker;
import com.forthefishking.fishing.reeling.ReelingManager;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.ItemAbilities;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Lightweight hooks on {@link FishingHook} for:
 * <ol>
 *   <li>Authentic big-fish bite hints on the exact tick a fish bites.</li>
 *   <li>Intercepting {@link FishingHook#retrieve(ItemStack)} to launch our 3D line-tension reeling fight
 *       (while cleanly yielding when AUTO mode detects an external fishing minigame mod).</li>
 *   <li>Keeping the hooked fish latched ({@code nibble > 0}) and relaxing the vanilla 32-block auto-discard
 *       radius during an active reeling fight so our max-line-distance mechanic owns escape detection.</li>
 * </ol>
 */
@Mixin(FishingHook.class)
public abstract class FishingHookBiteMixin {
    @Shadow
    private int nibble;

    @Shadow
    private int luck;

    @Unique
    private boolean forthefishking$wasNibbling;

    @Inject(method = "catchingFish", at = @At("HEAD"), cancellable = true)
    private void forthefishking$captureBiteStateBefore(BlockPos pos, CallbackInfo ci) {
        FishingHook self = (FishingHook) (Object) this;
        if (!self.level().isClientSide() && ReelingManager.INSTANCE.isHookReeling(self.getId())) {
            // ReelingSession drives bobber motion & splashes; keep nibble latched and skip vanilla countdown
            if (this.nibble < 20) {
                this.nibble = 20;
            }
            ci.cancel();
            return;
        }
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

    @Inject(method = "retrieve", at = @At("HEAD"), cancellable = true)
    private void forthefishking$onRetrieve(ItemStack rodStack, CallbackInfoReturnable<Integer> cir) {
        FishingHook self = (FishingHook) (Object) this;
        if (self.level().isClientSide()) {
            return;
        }
        int result = ReelingManager.INSTANCE.onHookRetrieveAttempt(self, rodStack, this.nibble, this.luck);
        if (result >= 0) {
            cir.setReturnValue(result);
        }
    }

    @Inject(method = "shouldStopFishing", at = @At("HEAD"), cancellable = true)
    private void forthefishking$relaxDistanceDuringReeling(Player player, CallbackInfoReturnable<Boolean> cir) {
        FishingHook self = (FishingHook) (Object) this;
        if (self.level().isClientSide() || !ReelingManager.INSTANCE.isHookReeling(self.getId())) {
            return;
        }
        ItemStack main = player.getMainHandItem();
        ItemStack off = player.getOffhandItem();
        boolean hasRod = main.canPerformAction(ItemAbilities.FISHING_ROD_CAST)
                || off.canPerformAction(ItemAbilities.FISHING_ROD_CAST);
        double allowedDistSqr = ReelingManager.INSTANCE.getAllowedMaxDistanceSqr(self.getId());

        if (!player.isRemoved() && player.isAlive() && hasRod && self.distanceToSqr(player) <= allowedDistSqr) {
            cir.setReturnValue(false);
        } else {
            self.discard();
            cir.setReturnValue(true);
        }
    }
}
