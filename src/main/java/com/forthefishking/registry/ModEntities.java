package com.forthefishking.registry;

import com.forthefishking.ForTheFishKing;
import com.forthefishking.entity.SpecimenMountEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, ForTheFishKing.MOD_ID);

    public static final RegistryObject<EntityType<SpecimenMountEntity>> SPECIMEN_MOUNT =
            ENTITY_TYPES.register("specimen_mount", () -> EntityType.Builder
                    .<SpecimenMountEntity>of(SpecimenMountEntity::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .clientTrackingRange(10)
                    .updateInterval(Integer.MAX_VALUE)
                    .build(ForTheFishKing.id("specimen_mount").toString()));

    private ModEntities() {}

    public static void register(IEventBus modEventBus) {
        ENTITY_TYPES.register(modEventBus);
    }
}
