package dev.brunodev.ships;

import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Our own sounds, made by tools/sounds.py. The engines, the hull and the sea are played by each client for itself. */
public final class ShipSounds {
    public static final DeferredRegister<SoundEvent> ALL = DeferredRegister.create(Registries.SOUND_EVENT, ShipsMod.MODID);
    public static final DeferredHolder<SoundEvent, SoundEvent> ENGINE = add("engine"), ENGINE_WORN = add("engine_worn"), ENGINE_START = add("engine_start"), ENGINE_STOP = add("engine_stop"),
        ALARM = add("alarm"), CREAK = add("creak"), GROAN = add("groan"), SLAP = add("slap"), SEA = add("sea"), SEA_BELOW = add("sea_below"), WAVE_COMING = add("wave_coming"), WAVE_HIT = add("wave_hit"),
        FLASHLIGHT_ON = add("flashlight_on"), FLASHLIGHT_OFF = add("flashlight_off"),
        GURGLE = add("gurgle"), SHRIEK = add("shriek"), SCRATCH = add("scratch"), HISS = add("hiss"), CALL = add("call"), KNOCK = add("knock"), CLICKS = add("clicks"), WHISPER = add("whisper"), ZAP = add("zap"), WHISTLE = add("whistle"), BREATH = add("breath");

    private ShipSounds() {}

    private static DeferredHolder<SoundEvent, SoundEvent> add(String name) {
        return ALL.register(name, id -> SoundEvent.createVariableRangeEvent(id));
    }
}
