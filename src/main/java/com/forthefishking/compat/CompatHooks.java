package com.forthefishking.compat;

import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.fml.ModList;

import java.util.Optional;

/**
 * Soft-compatibility detection hooks for Jade, WTHIT, Stardew Fishing, and Tide.
 * Uses zero compile-time hard dependencies.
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
     * Best-effort detection of third-party length data (such as Tide's fish_length component)
     * without requiring a compile-time dependency on the external mod.
     */
    public static Optional<Float> detectThirdPartyLengthCm(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return Optional.empty();
        }

        // 1. Inspect custom DataComponents from third-party fishing mods (e.g. tide:fish_length)
        DataComponentMap components = stack.getComponents();
        for (DataComponentType<?> type : components.keySet()) {
            ResourceLocation key = BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type);
            if (key == null) {
                continue;
            }
            if ("tide".equals(key.getNamespace()) && key.getPath().contains("length")) {
                Object value = components.get(type);
                if (value instanceof Number number) {
                    float len = number.floatValue();
                    if (len > 0.0f) {
                        return Optional.of(len);
                    }
                }
            }
        }

        // 2. Inspect custom_data NBT keys if another mod stores length there
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        if (customData != null) {
            CompoundTag tag = customData.copyTag();
            if (tag.contains("fish_length")) {
                float len = tag.getFloat("fish_length");
                if (len > 0.0f) {
                    return Optional.of(len);
                }
            }
        }

        return Optional.empty();
    }
}
