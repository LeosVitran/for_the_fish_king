package com.forthefishking.registry;

import com.forthefishking.ForTheFishKing;
import com.forthefishking.core.MountMaterial;
import com.forthefishking.item.FishSpecimenItem;
import com.forthefishking.item.SpecimenMountItem;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS =
            DeferredRegister.createItems(ForTheFishKing.MOD_ID);

    public static final DeferredItem<FishSpecimenItem> FISH_SPECIMEN =
            ITEMS.register("fish_specimen", () -> new FishSpecimenItem(new Item.Properties()));

    public static final DeferredItem<SpecimenMountItem> OAK_SPECIMEN_MOUNT =
            ITEMS.register("oak_specimen_mount", () -> new SpecimenMountItem(MountMaterial.OAK, new Item.Properties()));

    private ModItems() {}

    public static void register(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
    }
}
