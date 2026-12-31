package com.forthefishking.registry;

import com.forthefishking.ForTheFishKing;
import com.forthefishking.core.MountMaterial;
import com.forthefishking.item.EmptyLiveFishBagItem;
import com.forthefishking.item.FishSpecimenItem;
import com.forthefishking.item.FishingJournalItem;
import com.forthefishking.item.LiveFishBagItem;
import com.forthefishking.item.SpecimenCaseItem;
import com.forthefishking.item.SpecimenMountItem;
import com.forthefishking.item.TrophyBaitItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

public final class ModItems {
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, ForTheFishKing.MOD_ID);

    public static final RegistryObject<FishSpecimenItem> FISH_SPECIMEN =
            ITEMS.register("fish_specimen", () -> new FishSpecimenItem(new Item.Properties()));

    private static final Map<MountMaterial, RegistryObject<SpecimenMountItem>> MOUNT_ITEMS =
            new EnumMap<>(MountMaterial.class);

    static {
        for (MountMaterial material : MountMaterial.values()) {
            MOUNT_ITEMS.put(material, ITEMS.register(
                    material.itemId(),
                    () -> new SpecimenMountItem(material, new Item.Properties().tab(ModCreativeTabs.MAIN_TAB))
            ));
        }
    }

    public static final RegistryObject<SpecimenMountItem> OAK_SPECIMEN_MOUNT = MOUNT_ITEMS.get(MountMaterial.OAK);
    public static final RegistryObject<SpecimenMountItem> GILDED_KING_SPECIMEN_MOUNT = MOUNT_ITEMS.get(MountMaterial.GILDED_KING);

    public static final RegistryObject<FishingJournalItem> FISHING_JOURNAL =
            ITEMS.register("fishing_journal", () -> new FishingJournalItem(new Item.Properties().tab(ModCreativeTabs.MAIN_TAB)));

    public static final RegistryObject<TrophyBaitItem> TROPHY_BAIT =
            ITEMS.register("trophy_bait", () -> new TrophyBaitItem(1.5, false, new Item.Properties().tab(ModCreativeTabs.MAIN_TAB)));

    public static final RegistryObject<TrophyBaitItem> FISH_KING_BAIT =
            ITEMS.register("fish_king_bait", () -> new TrophyBaitItem(3.5, true, new Item.Properties().tab(ModCreativeTabs.MAIN_TAB)));

    public static final RegistryObject<SpecimenCaseItem> SPECIMEN_CASE =
            ITEMS.register("specimen_case", () -> new SpecimenCaseItem(new Item.Properties().tab(ModCreativeTabs.MAIN_TAB)));

    public static final RegistryObject<BlockItem> AQUARIUM_CONTROLLER =
            ITEMS.register("aquarium_controller", () -> new BlockItem(ModBlocks.AQUARIUM_CONTROLLER.get(), new Item.Properties().tab(ModCreativeTabs.MAIN_TAB)));
    public static final RegistryObject<EmptyLiveFishBagItem> EMPTY_LIVE_FISH_BAG =
            ITEMS.register("empty_live_fish_bag", () -> new EmptyLiveFishBagItem(new Item.Properties().tab(ModCreativeTabs.MAIN_TAB)));
    public static final RegistryObject<LiveFishBagItem> LIVE_FISH_BAG =
            ITEMS.register("live_fish_bag", () -> new LiveFishBagItem(new Item.Properties()));

    private ModItems() {}

    public static RegistryObject<SpecimenMountItem> mountItem(MountMaterial material) {
        return MOUNT_ITEMS.getOrDefault(material, OAK_SPECIMEN_MOUNT);
    }

    public static Map<MountMaterial, RegistryObject<SpecimenMountItem>> allMountItems() {
        return Collections.unmodifiableMap(MOUNT_ITEMS);
    }

    public static void register(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
    }
}
