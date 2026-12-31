package com.forthefishking.registry;

import com.forthefishking.ForTheFishKing;
import com.forthefishking.core.FishTier;
import com.forthefishking.core.FishVariant;
import com.forthefishking.core.MountMaterial;
import com.forthefishking.core.SpecimenData;
import com.forthefishking.item.FishSpecimenItem;
import net.minecraft.core.NonNullList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

public final class ModCreativeTabs {
    public static final CreativeModeTab MAIN_TAB = new CreativeModeTab(ForTheFishKing.MOD_ID) {
        @Override
        public ItemStack makeIcon() {
            return new ItemStack(ModItems.GILDED_KING_SPECIMEN_MOUNT.get());
        }

        @Override
        public void fillItemList(NonNullList<ItemStack> items) {
            items.add(new ItemStack(ModItems.FISHING_JOURNAL.get()));
            items.add(new ItemStack(ModItems.SPECIMEN_CASE.get()));
            items.add(new ItemStack(ModItems.EMPTY_LIVE_FISH_BAG.get()));
            items.add(new ItemStack(ModItems.AQUARIUM_CONTROLLER.get()));
            items.add(new ItemStack(ModItems.TROPHY_BAIT.get()));
            items.add(new ItemStack(ModItems.FISH_KING_BAIT.get()));

            for (MountMaterial mat : MountMaterial.values()) {
                items.add(new ItemStack(ModItems.mountItem(mat).get()));
            }

            ResourceLocation cod = new ResourceLocation("minecraft", "cod");
            ResourceLocation salmon = new ResourceLocation("minecraft", "salmon");
            ResourceLocation puffer = new ResourceLocation("minecraft", "pufferfish");
            ResourceLocation tropical = new ResourceLocation("minecraft", "tropical_fish");
            ResourceLocation ocean = new ResourceLocation("minecraft", "ocean");
            ResourceLocation river = new ResourceLocation("minecraft", "river");
            ResourceLocation warmOcean = new ResourceLocation("minecraft", "warm_ocean");
            ResourceLocation deepOcean = new ResourceLocation("minecraft", "deep_ocean");

            items.add(FishSpecimenItem.createStack(new SpecimenData(cod, 100.0f, 10500.0f, FishTier.LARGE, "Fish King", 1L, ocean, false, FishVariant.AZURE)));
            items.add(FishSpecimenItem.createStack(new SpecimenData(cod, 100.0f, 10500.0f, FishTier.LARGE, "Fish King", 1L, ocean, false, FishVariant.CORAL)));
            items.add(FishSpecimenItem.createStack(new SpecimenData(cod, 100.0f, 10500.0f, FishTier.LARGE, "Fish King", 1L, ocean, false, FishVariant.VERDANT)));
            items.add(FishSpecimenItem.createStack(new SpecimenData(cod, 136.5f, 26700.0f, FishTier.FISH_KING, "Fish King", 1L, ocean, true, FishVariant.SILVER)));
            items.add(FishSpecimenItem.createStack(new SpecimenData(salmon, 100.0f, 11800.0f, FishTier.GIANT, "Fish King", 1L, river, false, FishVariant.GOLDEN)));
            items.add(FishSpecimenItem.createStack(new SpecimenData(cod, 100.0f, 12800.0f, FishTier.LARGE, "Fish King", 1L, ocean, false, FishVariant.PLUMP)));
            items.add(FishSpecimenItem.createStack(new SpecimenData(salmon, 88.0f, 7600.0f, FishTier.LARGE, "Fish King", 1L, river, false, FishVariant.ALBINO)));
            items.add(FishSpecimenItem.createStack(new SpecimenData(puffer, 36.4f, 1540.0f, FishTier.LARGE, "Fish King", 1L, warmOcean, false, FishVariant.MELANISTIC)));
            items.add(FishSpecimenItem.createStack(new SpecimenData(cod, 142.0f, 32500.0f, FishTier.FISH_KING, "Fish King", 1L, deepOcean, true, FishVariant.STARLIGHT)));
            items.add(FishSpecimenItem.createStack(new SpecimenData(salmon, 128.0f, 26400.0f, FishTier.FISH_KING, "Fish King", 1L, deepOcean, false, FishVariant.ABYSSAL)));
            items.add(FishSpecimenItem.createStack(new SpecimenData(tropical, 28.5f, 480.0f, FishTier.FISH_KING, "Fish King", 1L, warmOcean, true, FishVariant.CELESTIAL)));
        }
    };

    private ModCreativeTabs() {}
}
