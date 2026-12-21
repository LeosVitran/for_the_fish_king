package com.forthefishking.data;

import com.forthefishking.ForTheFishKing;
import com.forthefishking.registry.ModItems;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class ModTags {
    public static final TagKey<Item> SPECIMEN_FISH = itemTag(ForTheFishKing.id("specimen_fish"));
    public static final TagKey<Item> SPECIMEN_BLACKLIST = itemTag(ForTheFishKing.id("specimen_blacklist"));

    public static final TagKey<Item> C_RAW_FISH = itemTag(ResourceLocation.fromNamespaceAndPath("c", "foods/raw_fish"));
    public static final TagKey<Item> C_COOKED_FISH = itemTag(ResourceLocation.fromNamespaceAndPath("c", "foods/cooked_fish"));

    private ModTags() {}

    private static TagKey<Item> itemTag(ResourceLocation id) {
        return TagKey.create(Registries.ITEM, id);
    }

    /**
     * Checks whether a fished item should enter the Fish King sizing and specimen pipeline.
     */
    public static boolean isEligibleFish(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        if (ModItems.FISH_SPECIMEN.isBound() && stack.is(ModItems.FISH_SPECIMEN.get())) {
            return false;
        }
        if (stack.is(SPECIMEN_BLACKLIST) || stack.is(C_COOKED_FISH)) {
            return false;
        }
        return stack.is(ItemTags.FISHES) || stack.is(C_RAW_FISH) || stack.is(SPECIMEN_FISH);
    }
}
