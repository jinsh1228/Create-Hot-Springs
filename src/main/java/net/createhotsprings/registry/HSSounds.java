package net.createhotsprings.registry;

import java.util.function.Supplier;

import net.createhotsprings.CreateHotSprings;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class HSSounds {
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, CreateHotSprings.MOD_ID);

    public static final Supplier<SoundEvent> SPRING_STEP = sound("spring_step");
    public static final Supplier<SoundEvent> SPRING_SPLASH = sound("spring_splash");
    public static final Supplier<SoundEvent> SPRING_PLUNGE = sound("spring_plunge");
    public static final Supplier<SoundEvent> LADLE_SCOOP = sound("ladle_scoop");
    public static final Supplier<SoundEvent> LOYLY = sound("loyly");
    public static final Supplier<SoundEvent> AUFGUSS = sound("aufguss");
    public static final Supplier<SoundEvent> YUMOMI = sound("yumomi");
    public static final Supplier<SoundEvent> SHISHI_TIP = sound("shishi_tip");
    public static final Supplier<SoundEvent> SHISHI_KNOCK = sound("shishi_knock");
    public static final Supplier<SoundEvent> VENT_WARNING = sound("vent_warning");
    public static final Supplier<SoundEvent> VENT_BURST = sound("vent_burst");
    public static final Supplier<SoundEvent> RIVER_SEEP = sound("river_seep");
    public static final Supplier<SoundEvent> RIVER_BUBBLES = sound("river_bubbles");
    public static final Supplier<SoundEvent> WELL_PUMP = sound("well_pump");
    public static final Supplier<SoundEvent> TAP_OPEN = sound("tap_open");
    public static final Supplier<SoundEvent> TAP_RUN = sound("tap_run");
    public static final Supplier<SoundEvent> TAP_CLOSE = sound("tap_close");
    public static final Supplier<SoundEvent> SAMPLE_BOTTLE = sound("sample_bottle");
    public static final Supplier<SoundEvent> BATH_HUM = sound("bath_hum");
    public static final Supplier<SoundEvent> BATH_SHOCK = sound("bath_shock");
    public static final Supplier<SoundEvent> POWER_DIAL = sound("power_dial");
    public static final Supplier<SoundEvent> BUTTON_ON = sound("button_on");
    public static final Supplier<SoundEvent> BUTTON_OFF = sound("button_off");
    public static final Supplier<SoundEvent> STEAMER_LOAD = sound("steamer_load");
    public static final Supplier<SoundEvent> STEAMER_DONE = sound("steamer_done");
    public static final Supplier<SoundEvent> LOCKER_OPEN = sound("locker_open");
    public static final Supplier<SoundEvent> LOCKER_CLOSE = sound("locker_close");
    public static final Supplier<SoundEvent> TOWEL_WIPE = sound("towel_wipe");
    public static final Supplier<SoundEvent> YUZU_DROP = sound("yuzu_drop");
    public static final Supplier<SoundEvent> SCRAPE = sound("scrape");
    public static final Supplier<SoundEvent> FLUME_LID_ON = sound("flume_lid_on");
    public static final Supplier<SoundEvent> FLUME_LID_OFF = sound("flume_lid_off");
    public static final Supplier<SoundEvent> FLUME_WRENCH = sound("flume_wrench");

    private HSSounds() { }

    private static Supplier<SoundEvent> sound(String name) {
        return SOUNDS.register(name, SoundEvent::createVariableRangeEvent);
    }

    public static void register(IEventBus bus) {
        SOUNDS.register(bus);
    }
}
