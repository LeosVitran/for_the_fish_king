package com.forthefishking.registry;

import com.forthefishking.ForTheFishKing;
import com.forthefishking.core.FishTier;
import com.forthefishking.core.FishVariant;
import com.forthefishking.core.MountMaterial;
import com.forthefishking.core.SpecimenData;
import com.forthefishking.item.FishSpecimenItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public final class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ForTheFishKing.MOD_ID);

    public static final RegistryObject<CreativeModeTab> MAIN_TAB = CREATIVE_MODE_TABS.register("main", () ->
            CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.forthefishking"))
                    .icon(() -> new ItemStack(ModItems.GILDED_KING_SPECIMEN_MOUNT.get()))
                    .displayItems((parameters, output) -> {
                        output.accept(ModItems.FISHING_JOURNAL.get());
                        output.accept(ModItems.SPECIMEN_CASE.get());
                        output.accept(ModItems.EMPTY_LIVE_FISH_BAG.get());
                        output.accept(ModItems.AQUARIUM_CONTROLLER.get());
                        output.accept(ModItems.TROPHY_BAIT.get());
                        output.accept(ModItems.FISH_KING_BAIT.get());

                        for (MountMaterial mat : MountMaterial.values()) {
                            output.accept(ModItems.mountItem(mat).get());
                        }

                        ResourceLocation cod = new ResourceLocation("minecraft", "cod");
                        ResourceLocation salmon = new ResourceLocation("minecraft", "salmon");
                        ResourceLocation puffer = new ResourceLocation("minecraft", "pufferfish");
                        ResourceLocation tropical = new ResourceLocation("minecraft", "tropical_fish");
                        ResourceLocation ocean = new ResourceLocation("minecraft", "ocean");
                        ResourceLocation river = new ResourceLocation("minecraft", "river");
                        ResourceLocation warmOcean = new ResourceLocation("minecraft", "warm_ocean");
                        ResourceLocation deepOcean = new ResourceLocation("minecraft", "deep_ocean");

                        output.accept(FishSpecimenItem.createStack(new SpecimenData(cod, 100.0f, 10500.0f, FishTier.LARGE, "Fish King", 1L, ocean, false, FishVariant.AZURE)));
                        output.accept(FishSpecimenItem.createStack(new SpecimenData(cod, 100.0f, 10500.0f, FishTier.LARGE, "Fish King", 1L, ocean, false, FishVariant.CORAL)));
                        output.accept(FishSpecimenItem.createStack(new SpecimenData(cod, 100.0f, 10500.0f, FishTier.LARGE, "Fish King", 1L, ocean, false, FishVariant.VERDANT)));
                        output.accept(FishSpecimenItem.createStack(new SpecimenData(cod, 136.5f, 26700.0f, FishTier.FISH_KING, "Fish King", 1L, ocean, true, FishVariant.SILVER)));
                        output.accept(FishSpecimenItem.createStack(new SpecimenData(salmon, 100.0f, 11800.0f, FishTier.GIANT, "Fish King", 1L, river, false, FishVariant.GOLDEN)));
                        output.accept(FishSpecimenItem.createStack(new SpecimenData(cod, 100.0f, 12800.0f, FishTier.LARGE, "Fish King", 1L, ocean, false, FishVariant.PLUMP)));
                        output.accept(FishSpecimenItem.createStack(new SpecimenData(salmon, 88.0f, 7600.0f, FishTier.LARGE, "Fish King", 1L, river, false, FishVariant.ALBINO)));
                        output.accept(FishSpecimenItem.createStack(new SpecimenData(puffer, 36.4f, 1540.0f, FishTier.LARGE, "Fish King", 1L, warmOcean, false, FishVariant.MELANISTIC)));
                        output.accept(FishSpecimenItem.createStack(new SpecimenData(cod, 142.0f, 32500.0f, FishTier.FISH_KING, "Fish King", 1L, deepOcean, true, FishVariant.STARLIGHT)));
                        output.accept(FishSpecimenItem.createStack(new SpecimenData(salmon, 128.0f, 26400.0f, FishTier.FISH_KING, "Fish King", 1L, deepOcean, false, FishVariant.ABYSSAL)));
                        output.accept(FishSpecimenItem.createStack(new SpecimenData(tropical, 28.5f, 480.0f, FishTier.FISH_KING, "Fish King", 1L, warmOcean, true, FishVariant.CELESTIAL)));
                    })
                    .build()
    );

    private ModCreativeTabs() {}

    public static void register(IEventBus modEventBus) {
        CREATIVE_MODE_TABS.register(modEventBus);
    }
}
