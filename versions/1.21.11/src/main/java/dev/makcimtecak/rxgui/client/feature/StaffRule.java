package dev.makcimtecak.rxgui.client.feature;

import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

/** A reviewed rule; command creation never sends anything to the server. */
public record StaffRule(String id, String textRu, String textEn, Action action, String duration, boolean chat) {
    private static final Pattern PLAYER = Pattern.compile("[A-Za-z0-9_]{3,16}");
    private static final Pattern ID = Pattern.compile("[0-9]+\\.[0-9]+");
    private static final Pattern DURATION = Pattern.compile("[1-9][0-9]*[mhd]");

    public enum Action { MUTE, BAN, IP_BAN, PERMANENT_BAN, INFORMATION }

    public StaffRule {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(textRu, "textRu");
        Objects.requireNonNull(textEn, "textEn");
        Objects.requireNonNull(action, "action");
        duration = duration == null ? "" : duration;
        if (!ID.matcher(id).matches()) throw new IllegalArgumentException("Invalid rule ID: " + id);
        if ((action == Action.MUTE || action == Action.BAN || action == Action.IP_BAN)
                && !DURATION.matcher(duration).matches()) {
            throw new IllegalArgumentException("A timed punishment needs an explicit duration: " + id);
        }
    }

    public String title(boolean english) { return id + ". " + (english ? textEn : textRu); }

    public String punishment(boolean english) {
        return switch (action) {
            case MUTE -> (english ? "Mute · " : "Мут · ") + duration;
            case BAN -> (english ? "Ban · " : "Бан · ") + duration;
            case IP_BAN -> (english ? "IP ban · " : "IP-бан · ") + duration;
            case PERMANENT_BAN -> english ? "Permanent ban" : "Перманентный бан";
            case INFORMATION -> english ? "Manual review required" : "Требует ручного решения";
        };
    }

    public Optional<String> command(String player) {
        if (player == null || !PLAYER.matcher(player).matches()) return Optional.empty();
        return switch (action) {
            case MUTE -> Optional.of("/tempmute " + player + " " + duration + " " + id);
            case BAN -> Optional.of("/litebans:ban " + player + " " + duration + " " + id);
            case IP_BAN -> Optional.of("/litebans:ipban " + player + " " + duration + " " + id);
            case PERMANENT_BAN -> Optional.of("/litebans:ban " + player + " duration:permanent " + id);
            case INFORMATION -> Optional.empty();
        };
    }
}
