package com.forthefishking.item;

import com.forthefishking.core.LiveFishData;
import com.forthefishking.registry.ModItems;
import com.forthefishking.registry.ModRecipes;
import net.minecraft.core.NonNullList;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

import java.util.Optional;

/**
 * Convenience crafting recipe: combine a {@link LiveFishBagItem} with Ice (or Wooden Planks)
 * to preserve the fish into a wall-mountable {@link FishSpecimenItem} while returning an {@link EmptyLiveFishBagItem}.
 */
public class LiveFishToSpecimenRecipe extends CustomRecipe {

    public LiveFishToSpecimenRecipe(net.minecraft.resources.ResourceLocation id, CraftingBookCategory category) {
        super(id, category);
    }

    @Override
    public boolean matches(CraftingContainer input, Level level) {
        ItemStack bag = ItemStack.EMPTY;
        boolean hasCatalyst = false;

        for (int i = 0; i < input.getContainerSize(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            if (stack.getItem() instanceof LiveFishBagItem && LiveFishBagItem.getLiveFishData(stack).isPresent()) {
                if (!bag.isEmpty()) {
                    return false;
                }
                bag = stack;
            } else if (isSpecimenCatalyst(stack)) {
                if (hasCatalyst) {
                    return false;
                }
                hasCatalyst = true;
            } else {
                return false;
            }
        }
        return !bag.isEmpty() && hasCatalyst;
    }

    @Override
    public ItemStack assemble(CraftingContainer input, net.minecraft.core.RegistryAccess registries) {
        for (int i = 0; i < input.getContainerSize(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.getItem() instanceof LiveFishBagItem) {
                Optional<LiveFishData> dataOpt = LiveFishBagItem.getLiveFishData(stack);
                if (dataOpt.isPresent()) {
                    return FishSpecimenItem.createStack(dataOpt.get().specimen());
                }
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingContainer input) {
        NonNullList<ItemStack> remaining = NonNullList.withSize(input.getContainerSize(), ItemStack.EMPTY);
        for (int i = 0; i < input.getContainerSize(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.getItem() instanceof LiveFishBagItem) {
                remaining.set(i, new ItemStack(ModItems.EMPTY_LIVE_FISH_BAG.get()));
            }
        }
        return remaining;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.LIVE_FISH_TO_SPECIMEN.get();
    }

    private static boolean isSpecimenCatalyst(ItemStack stack) {
        return stack.is(Items.ICE)
                || stack.is(Items.PACKED_ICE)
                || stack.is(Items.BLUE_ICE)
                || stack.is(ItemTags.PLANKS);
    }
}
