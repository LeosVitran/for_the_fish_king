package com.forthefishking.registry;

import com.forthefishking.ForTheFishKing;
import com.forthefishking.menu.AquariumMenu;
import com.forthefishking.menu.SpecimenCaseMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModMenus {
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(ForgeRegistries.MENU_TYPES, ForTheFishKing.MOD_ID);

    public static final RegistryObject<MenuType<SpecimenCaseMenu>> SPECIMEN_CASE =
            MENUS.register("specimen_case", () -> IForgeMenuType.create(SpecimenCaseMenu::new));

    public static final RegistryObject<MenuType<AquariumMenu>> AQUARIUM =
            MENUS.register("aquarium", () -> IForgeMenuType.create(AquariumMenu::new));

    private ModMenus() {}

    public static void register(IEventBus modEventBus) {
        MENUS.register(modEventBus);
    }
}
