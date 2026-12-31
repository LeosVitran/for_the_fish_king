package com.forthefishking.registry;

import com.forthefishking.ForTheFishKing;
import com.forthefishking.core.LiveFishData;
import com.forthefishking.core.SpecimenData;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModDataComponents {
    public static final DeferredRegister.DataComponents DATA_COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, ForTheFishKing.MOD_ID);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<SpecimenData>> SPECIMEN_DATA =
            DATA_COMPONENTS.registerComponentType("specimen_data", builder -> builder
                    .persistent(SpecimenData.CODEC)
                    .networkSynchronized(SpecimenData.STREAM_CODEC));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<LiveFishData>> LIVE_FISH_DATA =
            DATA_COMPONENTS.registerComponentType("live_fish_data", builder -> builder
                    .persistent(LiveFishData.CODEC)
                    .networkSynchronized(LiveFishData.STREAM_CODEC));

    private ModDataComponents() {}

    public static void register(IEventBus modEventBus) {
        DATA_COMPONENTS.register(modEventBus);
    }
}
