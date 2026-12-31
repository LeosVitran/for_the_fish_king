package com.forthefishking.registry;

import com.forthefishking.ForTheFishKing;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUND_EVENTS =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, ForTheFishKing.MOD_ID);

    public static final RegistryObject<SoundEvent> BIG_FISH_BITE =
            registerVariable("fishing.big_fish_bite");

    public static final RegistryObject<SoundEvent> RECORD_BREAK =
            registerVariable("fishing.record_break");

    public static final RegistryObject<SoundEvent> FISH_KING_FANFARE =
            registerVariable("fishing.fish_king_fanfare");

    public static final RegistryObject<SoundEvent> REEL_CLICK =
            registerVariable("fishing.reel_click");

    public static final RegistryObject<SoundEvent> LINE_STRAIN =
            registerVariable("fishing.line_strain");

    public static final RegistryObject<SoundEvent> LINE_SNAP =
            registerVariable("fishing.line_snap");

    public static final RegistryObject<SoundEvent> FISH_THRASH =
            registerVariable("fishing.fish_thrash");

    private ModSounds() {}

    private static RegistryObject<SoundEvent> registerVariable(String name) {
        return SOUND_EVENTS.register(name, () -> SoundEvent.createVariableRangeEvent(ForTheFishKing.id(name)));
    }

    public static void register(IEventBus modEventBus) {
        SOUND_EVENTS.register(modEventBus);
    }
}
