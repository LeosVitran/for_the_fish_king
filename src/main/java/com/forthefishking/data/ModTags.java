package com.forthefishking.data;

import com.forthefishking.ForTheFishKing;
import com.forthefishking.registry.ModItems;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;

import java.util.List;

public final class ModTags {
    public static final TagKey<Item> SPECIMEN_FISH = itemTag(ForTheFishKing.id("specimen_fish"));
    public static final TagKey<Item> SPECIMEN_BLACKLIST = itemTag(ForTheFishKing.id("specimen_blacklist"));

    public static final TagKey<Item> C_RAW_FISH = itemTag(ResourceLocation.fromNamespaceAndPath("c", "foods/raw_fish"));
    public static final TagKey<Item> C_COOKED_FISH = itemTag(ResourceLocation.fromNamespaceAndPath("c", "foods/cooked_fish"));

    private static final List<String> EXCLUDED_SUFFIXES = List.of(
            "_specimen", "_trophy", "_mount", "_plaque", "_taxidermy",
            "_bucket", "_spawn_egg", "_fillet", "_slice", "_cooked"
    );

    private ModTags() {}

    private static TagKey<Item> itemTag(ResourceLocation id) {
        return TagKey.create(Registries.ITEM, id);
    }

    /**
     * Checks whether a fished item should enter the Fish King sizing and specimen pipeline.
     * Automatically excludes cooked fish, buckets, spawn eggs, fillets, and decorative specimens from other mods.
     */
    public static boolean isEligibleFish(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        Item item = stack.getItem();
        if (ModItems.FISH_SPECIMEN.isBound() && stack.is(ModItems.FISH_SPECIMEN.get())) {
            return false;
        }
        if (item instanceof BucketItem || item instanceof SpawnEggItem) {
            return false;
        }
        if (stack.is(SPECIMEN_BLACKLIST) || stack.is(C_COOKED_FISH)) {
            return false;
        }

        ResourceLocation key = BuiltInRegistries.ITEM.getKey(item);
        if (key != null && hasExcludedPathPattern(key.getPath())) {
            return false;
        }

        return stack.is(ItemTags.FISHES) || stack.is(C_RAW_FISH) || stack.is(SPECIMEN_FISH);
    }

    public static boolean hasExcludedPathPattern(String path) {
        if (path == null) {
            return false;
        }
        if (path.startsWith("cooked_") || path.startsWith("baked_") || path.startsWith("fried_") || path.startsWith("grilled_")) {
            return true;
        }
        for (String suffix : EXCLUDED_SUFFIXES) {
            if (path.endsWith(suffix)) {
                return true;
            }
        }
        return false;
    }
}
