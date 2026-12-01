package dev.makcimtecak.rxgui.client.feature;

import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;

/**
 * One minute left and time up on the moderator's own check: a soft sound, a line above the hotbar and a pulse on
 * the HUD rim. Added time (+5 minutes) re-arms the reminders.
 */
public final class StaffCheckReminder {
    public enum Alert { NONE, MINUTE, TIME_UP }
    private static final long MINUTE = 60_000, FLASH_MILLIS = 4_000;
    private static String player;
    private static boolean minuteDone, timeUpDone;
    private static Alert last = Alert.NONE;
    private static long alertAt;

    private StaffCheckReminder() { }

    public static void tick() {
        StaffLiveData.Check check = StaffLiveData.check();
        if (check == null) { player = null; return; }
        if (!StaffLiveData.checksFresh()) return;
        Alert alert = update(check.player(), check.remainingNow());
        if (alert != Alert.NONE && StaffConfig.get().checkRemindersEnabled) announce(alert, check.player());
    }

    /** Pure state step, also used by tests: returns the alert to raise for this remaining time. */
    public static synchronized Alert update(String who, long remaining) {
        if (player == null || !player.equalsIgnoreCase(who)) {
            // A check seen for the first time (e.g. after a relog) does not ring retroactively.
            player = who; minuteDone = remaining <= MINUTE; timeUpDone = remaining <= 0;
            return Alert.NONE;
        }
        if (remaining > MINUTE) { minuteDone = timeUpDone = false; return Alert.NONE; }
        if (remaining > 0) {
            timeUpDone = false;
            if (minuteDone) return Alert.NONE;
            minuteDone = true;
            return raise(Alert.MINUTE);
        }
        if (timeUpDone) return Alert.NONE;
        timeUpDone = minuteDone = true;
        return raise(Alert.TIME_UP);
    }

    private static Alert raise(Alert alert) { last = alert; alertAt = System.currentTimeMillis(); return alert; }

    public static void announce(Alert alert, String who) {
        MinecraftClient client = MinecraftClient.getInstance();
        String text = alert == Alert.MINUTE ? "Проверка " + who + ": осталась 1 минута" : "Проверка " + who + ": время вышло, вынеси вердикт";
        client.inGameHud.setOverlayMessage(Text.literal(text), false);
        if (alert == Alert.MINUTE) StaffSounds.minuteLeft(); else StaffSounds.timeUp();
    }

    /** 0..1 strength of the HUD rim pulse: a few quick pulses after an alert, then a slow one while time is up. */
    public static float flash(long remaining) {
        if (!StaffConfig.get().checkRemindersEnabled || last == Alert.NONE) return 0;
        long age = System.currentTimeMillis() - alertAt;
        if (age < FLASH_MILLIS) return .55f + .45f * (float) Math.cos(age / 1000.0 * Math.PI * 3);
        if (last == Alert.TIME_UP && remaining <= 0) return .35f + .25f * (float) Math.cos(age / 1000.0 * Math.PI);
        return 0;
    }
    /** True while the latest alert is "time up": the rim uses the danger colour instead of the warning colour. */
    public static boolean timeUp() { return last == Alert.TIME_UP; }
}
