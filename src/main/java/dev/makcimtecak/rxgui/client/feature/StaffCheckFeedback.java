package dev.makcimtecak.rxgui.client.feature;

import java.util.regex.Pattern;

/** Exact moderator-only lifecycle messages from the provided RxChecker configuration. */
public final class StaffCheckFeedback {
    private static final String PREFIX = "(?iu)^(?:ПРОВЕРКА\\s*[›>]\\s*|\\[Проверка]\\s*)";
    private static final Pattern START = Pattern.compile(PREFIX + "Проверка игрока ([A-Za-z0-9_]{3,16}) начата на [0-9]+ мин\\.$");
    private static final Pattern STOP = Pattern.compile(PREFIX + "Проверка игрока ([A-Za-z0-9_]{3,16}) завершена\\.$");
    private static final Pattern VERDICT = Pattern.compile(PREFIX + "Наказание для ([A-Za-z0-9_]{3,16}) выдано:.+$");
    public record Event(String player, String status) { }
    private StaffCheckFeedback() { }
    public static Event parse(String raw) {
        if (raw == null) return null;
        String text = raw.replaceAll("(?i)§[0-9a-fk-orx]", "").strip();
        if (text.contains("➭") || text.contains("[ᴍsɢ]") || text.contains("\n")) return null;
        var start = START.matcher(text); var stop = STOP.matcher(text); var verdict = VERDICT.matcher(text);
        if (start.matches()) return new Event(start.group(1), "active");
        if (stop.matches()) return new Event(stop.group(1), "finished");
        if (verdict.matches()) return new Event(verdict.group(1), "verdict");
        return null;
    }
}
