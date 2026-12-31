package com.forthefishking.compat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;

import java.util.List;
import java.util.Optional;

/**
 * Soft-compatibility detection hooks for Jade, WTHIT, Stardew Fishing, Tide, and
 * third-party fishing minigame/reeling overhaul mods.
 * Uses zero compile-time hard dependencies.
 */
public final class CompatHooks {
    private static final List<String> EXTERNAL_FISHING_MINIGAME_MOD_IDS = List.of(
            "stardew_fishing",
            "starcatcher",
            "a_better_fishing",
            "better_fishings",
            "betterfishing",
            "river_fishing",
            "hands_on_fishing",
            "reeldeel",
            "real_fishing"
    );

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
     * Detects whether a third-party fishing minigame or reeling overhaul mod is installed
     * so {@code AUTO} reeling mode can gracefully yield without conflicts.
     */
    public static boolean isExternalFishingMinigameLoaded() {
        ModList modList = ModList.get();
        if (modList == null) {
            return false;
        }
        for (String modId : EXTERNAL_FISHING_MINIGAME_MOD_IDS) {
            if (modList.isLoaded(modId)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Best-effort detection of third-party length data (such as Tide's fish_length component)
     * without requiring a compile-time dependency on the external mod.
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
                if (Float.isFinite(len) && len > 0.0f) {
                    return Optional.of(len);
                }
            }
        }
        return Optional.empty();
    }
}
