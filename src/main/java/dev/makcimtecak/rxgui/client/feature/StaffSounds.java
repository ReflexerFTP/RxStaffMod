package dev.makcimtecak.rxgui.client.feature;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

/** Soft synthesized interface tones (tools/sounds/generate.py) played through Minecraft's normal sound mixer. */
public final class StaffSounds {
    private static final SoundEvent OPEN = SoundEvent.of(Identifier.of("rxgui", "ui_open"));
    private static final SoundEvent CLOSE = SoundEvent.of(Identifier.of("rxgui", "ui_close"));
    private static final SoundEvent CLICK = SoundEvent.of(Identifier.of("rxgui", "ui_click"));
    private static final SoundEvent MINUTE = SoundEvent.of(Identifier.of("rxgui", "check_minute"));
    private static final SoundEvent TIME_UP = SoundEvent.of(Identifier.of("rxgui", "check_timeup"));
    private static long lastClick;

    private StaffSounds() { }

    public static void open() { play(OPEN, 1.0f, 0.42f); }
    public static void close() { play(CLOSE, 1.0f, 0.34f); }
    public static void click() {
        // Rapid clicks would stack into a buzz; one soft tick per 45 ms is enough feedback.
        long now = System.currentTimeMillis();
        if (now - lastClick < 45) return;
        lastClick = now;
        play(CLICK, 1.0f, 0.32f);
    }

    /** Check reminders have their own switch, so they sound even with interface sounds off. */
    public static void minuteLeft() { emit(MINUTE, 1.0f, .55f); }
    public static void timeUp() { emit(TIME_UP, 1.0f, .6f); }

    private static void play(SoundEvent sound, float pitch, float volume) {
        if (StaffConfig.get().soundsEnabled) emit(sound, pitch, volume);
    }

    private static void emit(SoundEvent sound, float pitch, float volume) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client != null && client.getSoundManager() != null) {
            client.getSoundManager().play(PositionedSoundInstance.master(sound, pitch, volume));
        }
    }
}
