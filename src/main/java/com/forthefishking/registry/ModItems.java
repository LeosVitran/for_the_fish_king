package com.forthefishking.registry;

import com.forthefishking.ForTheFishKing;
import com.forthefishking.core.MountMaterial;
import com.forthefishking.data.ModFishSpecies;
import com.forthefishking.item.FishSpecimenItem;
import com.forthefishking.item.SpecimenMountItem;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS =
            DeferredRegister.createItems(ForTheFishKing.MOD_ID);

    public static final DeferredItem<FishSpecimenItem> FISH_SPECIMEN =
            ITEMS.register("fish_specimen", () -> new FishSpecimenItem(new Item.Properties()));

    public static final DeferredItem<SpecimenMountItem> OAK_SPECIMEN_MOUNT =
            ITEMS.register("oak_specimen_mount", () -> new SpecimenMountItem(MountMaterial.OAK, new Item.Properties()));

    private static final Map<ModFishSpecies, DeferredItem<Item>> RAW_FISH = new EnumMap<>(ModFishSpecies.class);
    private static final Map<ModFishSpecies, DeferredItem<Item>> COOKED_FISH = new EnumMap<>(ModFishSpecies.class);

    static {
        for (ModFishSpecies species : ModFishSpecies.values()) {
            FoodProperties.Builder rawFood = new FoodProperties.Builder()
                    .nutrition(species.rawNutrition())
                    .saturationModifier(species.rawSaturation());

            FoodProperties.Builder cookedFood = new FoodProperties.Builder()
                    .nutrition(species.cookedNutrition())
                    .saturationModifier(species.cookedSaturation());

            if (species == ModFishSpecies.MAGMA_BONEFISH) {
                cookedFood.effect(() -> new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 200, 0), 1.0f);
            } else if (species == ModFishSpecies.GLOWING_CAVE_BLINDFISH) {
                cookedFood.effect(() -> new MobEffectInstance(MobEffects.NIGHT_VISION, 240, 0), 1.0f);
            }

            Item.Properties rawProps = new Item.Properties().food(rawFood.build());
            Item.Properties cookedProps = new Item.Properties().food(cookedFood.build());
            if (species.habitat() == ModFishSpecies.Habitat.NETHER) {
                rawProps.fireResistant();
                cookedProps.fireResistant();
            }

            RAW_FISH.put(species, ITEMS.registerSimpleItem(species.id(), rawProps));
            COOKED_FISH.put(species, ITEMS.registerSimpleItem(species.cookedId(), cookedProps));
        }
    }

    private ModItems() {}

    public static DeferredItem<Item> rawFish(ModFishSpecies species) {
        return RAW_FISH.get(species);
    }

    public static DeferredItem<Item> cookedFish(ModFishSpecies species) {
        return COOKED_FISH.get(species);
    }

    public static Map<ModFishSpecies, DeferredItem<Item>> allRawFish() {
        return Collections.unmodifiableMap(RAW_FISH);
    }

    public static Map<ModFishSpecies, DeferredItem<Item>> allCookedFish() {
        return Collections.unmodifiableMap(COOKED_FISH);
    }

    public static void register(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
    }
}
