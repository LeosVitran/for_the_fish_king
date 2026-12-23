package com.forthefishking.compat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;

import java.util.Optional;

/**
 * Soft-compatibility detection hooks for Jade, WTHIT, Stardew Fishing, and Tide (1.19.2 Forge).
 */
public final class CompatHooks {
    private CompatHooks() {}

    public static boolean isJadeLoaded() {
        return ModList.get().isLoaded("jade");
    }

    public static boolean isWthitLoaded() {
        return ModList.get().isLoaded("wthit");
    }

    public static boolean isAnyTooltipOverlayModLoaded() {
        return isJadeLoaded() || isWthitLoaded();
    }

    public static boolean isStardewFishingLoaded() {
        return ModList.get().isLoaded("stardew_fishing");
    }

    public static boolean isTideLoaded() {
        return ModList.get().isLoaded("tide");
    }

    /**
     * Best-effort detection of third-party fish length NBT (e.g. Tide / Aquaculture weight/length tags).
     */
    public static Optional<Float> detectThirdPartyLengthCm(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTag()) {
            return Optional.empty();
        }
        CompoundTag tag = stack.getTag();
        if (tag == null) {
            return Optional.empty();
        }
        for (String key : new String[]{"fish_length", "FishLength", "tide:fish_length"}) {
            if (tag.contains(key)) {
                float len = tag.getFloat(key);
                if (len > 0.0f) {
                    return Optional.of(len);
                }
            }
        }
        return Optional.empty();
    }
}
