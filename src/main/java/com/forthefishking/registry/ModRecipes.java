package com.forthefishking.registry;

import com.forthefishking.ForTheFishKing;
import com.forthefishking.item.LiveFishToSpecimenRecipe;
import net.minecraft.core.Registry;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleRecipeSerializer;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public final class ModRecipes {
    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(Registry.RECIPE_SERIALIZER_REGISTRY, ForTheFishKing.MOD_ID);

    public static final RegistryObject<RecipeSerializer<LiveFishToSpecimenRecipe>> LIVE_FISH_TO_SPECIMEN =
            RECIPE_SERIALIZERS.register("live_fish_to_specimen",
                    () -> new SimpleRecipeSerializer<>(LiveFishToSpecimenRecipe::new));

    private ModRecipes() {}

    public static void register(IEventBus modEventBus) {
        RECIPE_SERIALIZERS.register(modEventBus);
    }
}
