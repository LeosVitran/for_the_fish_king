package com.forthefishking.registry;

import com.forthefishking.ForTheFishKing;
import com.forthefishking.entity.SpecimenMountEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, ForTheFishKing.MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<SpecimenMountEntity>> SPECIMEN_MOUNT =
            ENTITY_TYPES.register("specimen_mount", () -> EntityType.Builder
                    .<SpecimenMountEntity>of(SpecimenMountEntity::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .eyeHeight(0.0F)
                    .clientTrackingRange(10)
                    .updateInterval(Integer.MAX_VALUE)
                    .build(ForTheFishKing.id("specimen_mount").toString()));

    private ModEntities() {}

    public static void register(IEventBus modEventBus) {
        ENTITY_TYPES.register(modEventBus);
    }
}
