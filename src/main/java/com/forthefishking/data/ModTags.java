package com.forthefishking.data;

import com.forthefishking.ForTheFishKing;
import com.forthefishking.registry.ModItems;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;

public final class ModTags {
    private static final List<String> EXCLUDED_SUFFIXES = List.of(
            "_specimen", "_trophy", "_mount", "_plaque", "_taxidermy",
            "_bucket", "_spawn_egg", "_fillet", "_slice", "_cooked"
    );

    private static final class Keys {
        static final TagKey<Item> SPECIMEN_FISH = ItemTags.create(ForTheFishKing.id("specimen_fish"));
        static final TagKey<Item> SPECIMEN_BLACKLIST = ItemTags.create(ForTheFishKing.id("specimen_blacklist"));
        static final TagKey<Item> FORGE_RAW_FISHES = ItemTags.create(new ResourceLocation("forge", "raw_fishes"));
        static final TagKey<Item> FORGE_COOKED_FISHES = ItemTags.create(new ResourceLocation("forge", "cooked_fishes"));
        static final TagKey<Item> C_RAW_FISH = ItemTags.create(new ResourceLocation("c", "foods/raw_fish"));
        static final TagKey<Item> C_COOKED_FISH = ItemTags.create(new ResourceLocation("c", "foods/cooked_fish"));
    }

    private ModTags() {}

    public static boolean isEligibleFish(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        Item item = stack.getItem();
        if (ModItems.FISH_SPECIMEN.isPresent() && stack.is(ModItems.FISH_SPECIMEN.get())) {
            return false;
        }
        if (item instanceof BucketItem || item instanceof SpawnEggItem) {
            return false;
        }
        if (stack.is(Keys.SPECIMEN_BLACKLIST) || stack.is(Keys.FORGE_COOKED_FISHES) || stack.is(Keys.C_COOKED_FISH)) {
            return false;
        }

        ResourceLocation key = ForgeRegistries.ITEMS.getKey(item);
        if (key != null && hasExcludedPathPattern(key.getPath())) {
            return false;
        }

        return stack.is(ItemTags.FISHES)
                || stack.is(Keys.FORGE_RAW_FISHES)
                || stack.is(Keys.C_RAW_FISH)
                || stack.is(Keys.SPECIMEN_FISH);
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
