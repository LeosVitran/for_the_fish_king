package com.forthefishking.registry;

import com.forthefishking.ForTheFishKing;
import com.forthefishking.core.FishTier;
import com.forthefishking.core.MountMaterial;
import com.forthefishking.core.SpecimenData;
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
                    .icon(() -> new ItemStack(ModItems.GILDED_KING_SPECIMEN_MOUNT.get()))
                    .displayItems((params, output) -> {
                        // Tools & Progression Items
                        output.accept(ModItems.FISHING_JOURNAL.get());
                        output.accept(ModItems.SPECIMEN_CASE.get());
                        output.accept(ModItems.TROPHY_BAIT.get());
                        output.accept(ModItems.FISH_KING_BAIT.get());

                        // 8-Tier Specimen Mount Plaques
                        for (MountMaterial mat : MountMaterial.values()) {
                            output.accept(ModItems.mountItem(mat).get());
                        }

                        // Sample vanilla trophy specimens across tiers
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
                    })
                    .build());

    private ModCreativeTabs() {}

    public static void register(IEventBus modEventBus) {
        CREATIVE_MODE_TABS.register(modEventBus);
    }
}
