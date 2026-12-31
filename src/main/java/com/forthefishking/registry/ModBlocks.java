package com.forthefishking.registry;

import com.forthefishking.ForTheFishKing;
import com.forthefishking.aquarium.AquariumControllerBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public final class ModBlocks {
    public static final DeferredRegister<net.minecraft.world.level.block.Block> BLOCKS =
            DeferredRegister.create(net.minecraftforge.registries.ForgeRegistries.BLOCKS, ForTheFishKing.MOD_ID);

    public static final RegistryObject<AquariumControllerBlock> AQUARIUM_CONTROLLER =
            BLOCKS.register("aquarium_controller", () -> new AquariumControllerBlock(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.COLOR_CYAN)
                            .strength(2.5f, 6.0f)
                            .sound(SoundType.COPPER)
                            .requiresCorrectToolForDrops()
                            .lightLevel(state -> 4)
            ));

    private ModBlocks() {}

    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
    }
}
