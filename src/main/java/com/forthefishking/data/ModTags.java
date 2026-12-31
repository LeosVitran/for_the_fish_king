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
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.Block;

import java.util.List;

public final class ModTags {
    public static final class Keys {
        static final TagKey<Item> FORGE_RAW_FISHES = itemTag(new ResourceLocation("forge", "raw_fishes"));
        static final TagKey<Item> FORGE_COOKED_FISHES = itemTag(new ResourceLocation("forge", "cooked_fishes"));
        static final TagKey<Item> SPECIMEN_FISH = itemTag(ForTheFishKing.id("specimen_fish"));
        static final TagKey<Item> SPECIMEN_BLACKLIST = itemTag(ForTheFishKing.id("specimen_blacklist"));
        static final TagKey<Item> AQUARIUM_FISH_FOOD = itemTag(ForTheFishKing.id("aquarium_fish_food"));

        static final TagKey<Item> C_RAW_FISH = itemTag(new ResourceLocation("c", "foods/raw_fish"));
        static final TagKey<Item> C_COOKED_FISH = itemTag(new ResourceLocation("c", "foods/cooked_fish"));

        public static final TagKey<Block> C_GLASS_BLOCKS = blockTag(new ResourceLocation("c", "glass_blocks"));
    }

    private static final List<String> EXCLUDED_SUFFIXES = List.of(
            "_specimen", "_trophy", "_mount", "_plaque", "_taxidermy",
            "_bucket", "_spawn_egg", "_fillet", "_slice", "_cooked",
            "_fish_bag"
    );

    private ModTags() {}

    private static TagKey<Item> itemTag(ResourceLocation id) {
        return TagKey.create(Registries.ITEM, id);
    }

    private static TagKey<Block> blockTag(ResourceLocation id) {
        return TagKey.create(Registries.BLOCK, id);
    }

    /**
     * Checks whether a fished item should enter the Fish King sizing and specimen pipeline.
     * Automatically excludes cooked fish, buckets, spawn eggs, live fish bags, fillets, and decorative specimens.
     */
    public static boolean isEligibleFish(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        Item item = stack.getItem();
        if (ModItems.FISH_SPECIMEN.isPresent() && stack.is(ModItems.FISH_SPECIMEN.get())) {
            return false;
        }
        if (ModItems.LIVE_FISH_BAG.isPresent() && stack.is(ModItems.LIVE_FISH_BAG.get())) {
            return false;
        }
        if (ModItems.EMPTY_LIVE_FISH_BAG.isPresent() && stack.is(ModItems.EMPTY_LIVE_FISH_BAG.get())) {
            return false;
        }
        if (item instanceof BucketItem || item instanceof SpawnEggItem) {
            return false;
        }
        if (stack.is(Keys.SPECIMEN_BLACKLIST) || stack.is(Keys.FORGE_COOKED_FISHES) || stack.is(Keys.C_COOKED_FISH)) {
            return false;
        }

        ResourceLocation key = BuiltInRegistries.ITEM.getKey(item);
        if (key != null && hasExcludedPathPattern(key.getPath())) {
            return false;
        }

        return stack.is(ItemTags.FISHES) || stack.is(Keys.FORGE_RAW_FISHES) || stack.is(Keys.C_RAW_FISH) || stack.is(Keys.SPECIMEN_FISH)
                || (key != null && FishSpecManager.INSTANCE.findExact(key).isPresent());
    }

    /**
     * Checks whether an item can be sprinkled into an aquarium to attract fish for ornamental feeding.
     */
    public static boolean isAquariumFishFood(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        if (ModItems.FISH_SPECIMEN.isPresent() && stack.is(ModItems.FISH_SPECIMEN.get())) {
            return false;
        }
        if (ModItems.LIVE_FISH_BAG.isPresent() && stack.is(ModItems.LIVE_FISH_BAG.get())) {
            return false;
        }
        if (ModItems.EMPTY_LIVE_FISH_BAG.isPresent() && stack.is(ModItems.EMPTY_LIVE_FISH_BAG.get())) {
            return false;
        }
        if (stack.is(Keys.AQUARIUM_FISH_FOOD)) {
            return true;
        }
        if (stack.is(Items.KELP) || stack.is(Items.WHEAT_SEEDS) || stack.is(Items.DRIED_KELP)
                || stack.is(Items.SEAGRASS) || stack.is(Items.GLOW_BERRIES)) {
            return true;
        }
        return isEligibleFish(stack);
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
