package com.forthefishking.registry;

import com.forthefishking.ForTheFishKing;
import com.forthefishking.core.FishTier;
import com.forthefishking.core.FishVariant;
import com.forthefishking.core.LiveFishData;
import com.forthefishking.core.MountMaterial;
import com.forthefishking.core.SpecimenData;
import com.forthefishking.item.FishSpecimenItem;
import com.forthefishking.item.LiveFishBagItem;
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

                        // v1.1 Aquarium & Live Fish Transport
                        output.accept(ModItems.AQUARIUM_CONTROLLER.get());
                        output.accept(ModItems.EMPTY_LIVE_FISH_BAG.get());
                        output.accept(LiveFishBagItem.createStack(LiveFishData.wild(new SpecimenData(
                                ResourceLocation.withDefaultNamespace("tropical_fish"),
                                24.0f, 220.0f, FishTier.LARGE, "Fish King", 1L,
                                ResourceLocation.withDefaultNamespace("warm_ocean"), false, FishVariant.GOLDEN
                        ))));
                        output.accept(LiveFishBagItem.createStack(LiveFishData.wild(new SpecimenData(
                                ResourceLocation.withDefaultNamespace("salmon"),
                                92.0f, 8900.0f, FishTier.GIANT, "Fish King", 1L,
                                ResourceLocation.withDefaultNamespace("river"), false, FishVariant.STARLIGHT
                        ))));

                        // 8-Tier Specimen Mount Plaques
                        for (MountMaterial mat : MountMaterial.values()) {
                            output.accept(ModItems.mountItem(mat).get());
                        }

                        // Everyday natural colorations + rare realistic & ultra-rare fantasy showcase specimens
                        output.accept(FishSpecimenItem.createStack(new SpecimenData(
                                ResourceLocation.withDefaultNamespace("cod"),
                                100.0f, 10500.0f, FishTier.LARGE, "Fish King", 1L,
                                ResourceLocation.withDefaultNamespace("ocean"), false, FishVariant.AZURE
                        )));
                        output.accept(FishSpecimenItem.createStack(new SpecimenData(
                                ResourceLocation.withDefaultNamespace("cod"),
                                100.0f, 10500.0f, FishTier.LARGE, "Fish King", 1L,
                                ResourceLocation.withDefaultNamespace("ocean"), false, FishVariant.CORAL
                        )));
                        output.accept(FishSpecimenItem.createStack(new SpecimenData(
                                ResourceLocation.withDefaultNamespace("cod"),
                                100.0f, 10500.0f, FishTier.LARGE, "Fish King", 1L,
                                ResourceLocation.withDefaultNamespace("ocean"), false, FishVariant.VERDANT
                        )));
                        output.accept(FishSpecimenItem.createStack(new SpecimenData(
                                ResourceLocation.withDefaultNamespace("cod"),
                                136.5f, 26700.0f, FishTier.FISH_KING, "Fish King", 1L,
                                ResourceLocation.withDefaultNamespace("ocean"), true, FishVariant.SILVER
                        )));
                        output.accept(FishSpecimenItem.createStack(new SpecimenData(
                                ResourceLocation.withDefaultNamespace("salmon"),
                                100.0f, 11800.0f, FishTier.GIANT, "Fish King", 1L,
                                ResourceLocation.withDefaultNamespace("river"), false, FishVariant.GOLDEN
                        )));
                        output.accept(FishSpecimenItem.createStack(new SpecimenData(
                                ResourceLocation.withDefaultNamespace("cod"),
                                100.0f, 12800.0f, FishTier.LARGE, "Fish King", 1L,
                                ResourceLocation.withDefaultNamespace("ocean"), false, FishVariant.PLUMP
                        )));
                        output.accept(FishSpecimenItem.createStack(new SpecimenData(
                                ResourceLocation.withDefaultNamespace("salmon"),
                                88.0f, 7600.0f, FishTier.LARGE, "Fish King", 1L,
                                ResourceLocation.withDefaultNamespace("river"), false, FishVariant.ALBINO
                        )));
                        output.accept(FishSpecimenItem.createStack(new SpecimenData(
                                ResourceLocation.withDefaultNamespace("pufferfish"),
                                36.4f, 1540.0f, FishTier.LARGE, "Fish King", 1L,
                                ResourceLocation.withDefaultNamespace("warm_ocean"), false, FishVariant.MELANISTIC
                        )));
                        output.accept(FishSpecimenItem.createStack(new SpecimenData(
                                ResourceLocation.withDefaultNamespace("cod"),
                                142.0f, 32500.0f, FishTier.FISH_KING, "Fish King", 1L,
                                ResourceLocation.withDefaultNamespace("deep_ocean"), true, FishVariant.STARLIGHT
                        )));
                        output.accept(FishSpecimenItem.createStack(new SpecimenData(
                                ResourceLocation.withDefaultNamespace("salmon"),
                                128.0f, 26400.0f, FishTier.FISH_KING, "Fish King", 1L,
                                ResourceLocation.withDefaultNamespace("deep_ocean"), false, FishVariant.ABYSSAL
                        )));
                        output.accept(FishSpecimenItem.createStack(new SpecimenData(
                                ResourceLocation.withDefaultNamespace("tropical_fish"),
                                28.5f, 480.0f, FishTier.FISH_KING, "Fish King", 1L,
                                ResourceLocation.withDefaultNamespace("warm_ocean"), true, FishVariant.CELESTIAL
                        )));
                    })
                    .build());

    private ModCreativeTabs() {}

    public static void register(IEventBus modEventBus) {
        CREATIVE_MODE_TABS.register(modEventBus);
    }
}
