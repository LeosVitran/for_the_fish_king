package com.forthefishking.registry;

import com.forthefishking.ForTheFishKing;
import com.forthefishking.item.LiveFishToSpecimenRecipe;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModRecipes {
    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, ForTheFishKing.MOD_ID);

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<LiveFishToSpecimenRecipe>> LIVE_FISH_TO_SPECIMEN =
            RECIPE_SERIALIZERS.register("live_fish_to_specimen",
                    () -> new SimpleCraftingRecipeSerializer<>(LiveFishToSpecimenRecipe::new));

    private ModRecipes() {}

    public static void register(IEventBus modEventBus) {
        RECIPE_SERIALIZERS.register(modEventBus);
    }
}
