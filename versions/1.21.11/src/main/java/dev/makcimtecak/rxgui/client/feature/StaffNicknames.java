package dev.makcimtecak.rxgui.client.feature;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Nicknames of players on the server, so that writing to "GITARA" or "11111111YYYYYY" is not taken for caps or flood.
 * A player who left is remembered for ten more minutes: the chat often still talks about them.
 */
public final class StaffNicknames {
    /** A nickname inside a message; {@code exact} when it is typed with the player's own capital letters. */
    public record Span(int start, int end, boolean exact) {
        boolean covers(int from, int to) { return from >= start && to <= end; }
    }
    private record Seen(String name, long at) { }

    private static final long REMEMBER = 600_000;
    /** Whole words only: "GITARAAAAAAAA" is not the player GITARA. */
    private static final Pattern CANDIDATE = Pattern.compile("(?<![\\p{L}\\p{N}_])[A-Za-z0-9_]{3,16}(?![\\p{L}\\p{N}_])");
    private static final Map<String, Seen> SEEN = new HashMap<>();

    private StaffNicknames() { }

    /** Called with the current player list for every chat message. */
    public static synchronized void seen(Collection<String> online, long now) {
        SEEN.values().removeIf(seen -> now - seen.at() > REMEMBER);
        for (String name : online) if (name != null) SEEN.put(name.toLowerCase(Locale.ROOT), new Seen(name, now));
    }

    public static synchronized List<Span> find(String body) {
        List<Span> spans = new ArrayList<>();
        Matcher word = CANDIDATE.matcher(body);
        while (word.find()) {
            Seen seen = SEEN.get(word.group().toLowerCase(Locale.ROOT));
            if (seen != null) spans.add(new Span(word.start(), word.end(), seen.name().equals(word.group())));
        }
        return spans;
    }

    /** For tests: forget everyone between scenarios. */
    public static synchronized void clear() { SEEN.clear(); }
}
