package com.forthefishking.registry;

import com.forthefishking.ForTheFishKing;
import com.forthefishking.aquarium.AquariumBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public final class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ForTheFishKing.MOD_ID);

    @SuppressWarnings("ConstantConditions")
    public static final RegistryObject<BlockEntityType<AquariumBlockEntity>> AQUARIUM_CONTROLLER =
            BLOCK_ENTITIES.register("aquarium_controller", () ->
                    BlockEntityType.Builder.of(
                            AquariumBlockEntity::new,
                            ModBlocks.AQUARIUM_CONTROLLER.get()
                    ).build(null));

    private ModBlockEntities() {}

    public static void register(IEventBus modEventBus) {
        BLOCK_ENTITIES.register(modEventBus);
    }
}
