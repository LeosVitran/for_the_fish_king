package com.forthefishking.registry;

import com.forthefishking.ForTheFishKing;
import com.forthefishking.core.FishTier;
import com.forthefishking.core.SpecimenData;
import com.forthefishking.data.ModFishSpecies;
import com.forthefishking.item.FishSpecimenItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ForTheFishKing.MOD_ID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN_TAB =
            CREATIVE_MODE_TABS.register("main", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.forthefishking"))
                    .icon(() -> new ItemStack(ModItems.OAK_SPECIMEN_MOUNT.get()))
                    .displayItems((params, output) -> {
                        output.accept(ModItems.OAK_SPECIMEN_MOUNT.get());

                        // 14 original raw fish
                        for (ModFishSpecies species : ModFishSpecies.values()) {
                            output.accept(ModItems.rawFish(species).get());
                        }
                        // 14 original cooked fish
                        for (ModFishSpecies species : ModFishSpecies.values()) {
                            output.accept(ModItems.cookedFish(species).get());
                        }

                        // Showcase trophy specimens (vanilla 4 + flagship Phase 2 giants)
                        output.accept(FishSpecimenItem.createStack(new SpecimenData(
                                ResourceLocation.withDefaultNamespace("cod"),
                                136.5f, 26700.0f, FishTier.FISH_KING, "Fish King", 1L,
                                ResourceLocation.withDefaultNamespace("ocean"), true
                        )));
                        output.accept(FishSpecimenItem.createStack(new SpecimenData(
                                ResourceLocation.withDefaultNamespace("salmon"),
                                98.2f, 10890.0f, FishTier.GIANT, "Fish King", 1L,
                                ResourceLocation.withDefaultNamespace("river"), false
                        )));
                        output.accept(FishSpecimenItem.createStack(new SpecimenData(
                                ResourceLocation.withDefaultNamespace("pufferfish"),
                                36.4f, 1540.0f, FishTier.LARGE, "Fish King", 1L,
                                ResourceLocation.withDefaultNamespace("warm_ocean"), false
                        )));
                        output.accept(FishSpecimenItem.createStack(new SpecimenData(
                                ResourceLocation.withDefaultNamespace("tropical_fish"),
                                8.6f, 11.4f, FishTier.TINY, "Fish King", 1L,
                                ResourceLocation.withDefaultNamespace("warm_ocean"), false
                        )));
                        output.accept(FishSpecimenItem.createStack(new SpecimenData(
                                ModFishSpecies.BLUEFIN_TUNA.rawItemLocation(),
                                305.0f, 412000.0f, FishTier.FISH_KING, "Fish King", 1L,
                                ResourceLocation.withDefaultNamespace("deep_ocean"), true
                        )));
                        output.accept(FishSpecimenItem.createStack(new SpecimenData(
                                ModFishSpecies.ARAPAIMA.rawItemLocation(),
                                286.0f, 215000.0f, FishTier.FISH_KING, "Fish King", 1L,
                                ResourceLocation.withDefaultNamespace("jungle"), true
                        )));
                    })
                    .build());

    private ModCreativeTabs() {}

    public static void register(IEventBus modEventBus) {
        CREATIVE_MODE_TABS.register(modEventBus);
    }
}
