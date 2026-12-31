package com.forthefishking.registry;

import com.forthefishking.ForTheFishKing;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUND_EVENTS =
            DeferredRegister.create(Registries.SOUND_EVENT, ForTheFishKing.MOD_ID);

    public static final DeferredHolder<SoundEvent, SoundEvent> BIG_FISH_BITE =
            registerVariable("fishing.big_fish_bite");

    public static final DeferredHolder<SoundEvent, SoundEvent> RECORD_BREAK =
            registerVariable("fishing.record_break");

    public static final DeferredHolder<SoundEvent, SoundEvent> FISH_KING_FANFARE =
            registerVariable("fishing.fish_king_fanfare");

    public static final DeferredHolder<SoundEvent, SoundEvent> REEL_CLICK =
            registerVariable("fishing.reel_click");

    public static final DeferredHolder<SoundEvent, SoundEvent> LINE_STRAIN =
            registerVariable("fishing.line_strain");

    public static final DeferredHolder<SoundEvent, SoundEvent> LINE_SNAP =
            registerVariable("fishing.line_snap");

    public static final DeferredHolder<SoundEvent, SoundEvent> FISH_THRASH =
            registerVariable("fishing.fish_thrash");

    private ModSounds() {}

    private static DeferredHolder<SoundEvent, SoundEvent> registerVariable(String name) {
        return SOUND_EVENTS.register(name, () -> SoundEvent.createVariableRangeEvent(ForTheFishKing.id(name)));
    }

    public static void register(IEventBus modEventBus) {
        SOUND_EVENTS.register(modEventBus);
    }
}
