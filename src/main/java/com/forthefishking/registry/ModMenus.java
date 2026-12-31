package com.forthefishking.registry;

import com.forthefishking.ForTheFishKing;
import com.forthefishking.menu.AquariumMenu;
import com.forthefishking.menu.SpecimenCaseMenu;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModMenus {
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, ForTheFishKing.MOD_ID);

    public static final DeferredHolder<MenuType<?>, MenuType<SpecimenCaseMenu>> SPECIMEN_CASE =
            MENUS.register("specimen_case", () -> IMenuTypeExtension.create(SpecimenCaseMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<AquariumMenu>> AQUARIUM =
            MENUS.register("aquarium", () -> IMenuTypeExtension.create(AquariumMenu::new));

    private ModMenus() {}

    public static void register(IEventBus modEventBus) {
        MENUS.register(modEventBus);
    }
}
