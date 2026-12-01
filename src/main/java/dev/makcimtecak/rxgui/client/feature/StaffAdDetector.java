package dev.makcimtecak.rxgui.client.feature;

import net.minecraft.client.MinecraftClient;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Spots advertising in the body of a chat message: IP addresses, links and domains (also disguised as "site dot ru",
 * "site(.)ru" or "site . ru"), Discord/Telegram invites and "join my server" phrases. A hint for the moderator only.
 */
public final class StaffAdDetector {
    private static final String TLD_ALL = "ru|su|com|net|org|xyz|fun|pro|gg|me|io|tk|ua|by|kz|pw|online|site|space|top|club|store|shop|cc|link|ly|host|games|world|land|pl|lt|lv|ee|de|eu|us|рф";
    private static final String TLD_STRONG = "ru|su|com|net|org|xyz|fun|gg|pro|io|рф";
    private static final String LOOSE_DOT = "(?:\\s*[(\\[{]\\s*[.,]\\s*[)\\]}]\\s*|\\s+[.,]\\s*|\\s*[.,]\\s+|\\s+(?:точка|тчк|dot)\\s+)";
    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    private static final List<Rule> RULES = List.of(
            new Rule("IP", Pattern.compile("(?<![\\d.])\\d{1,3}(?:\\s*[.,]\\s*\\d{1,3}){3}(?::\\d{2,5})?(?!\\d)")),
            new Rule("Discord", Pattern.compile("(?:discord(?:app)?\\s*[.,]\\s*(?:gg|com\\s*/\\s*invite)|dsc\\s*[.,]\\s*gg)\\s*/\\s*[\\w-]+", FLAGS)),
            new Rule("Telegram", Pattern.compile("(?<![\\p{L}\\d])t\\s*[.,]\\s*me\\s*/\\s*[\\w+-]+", FLAGS)),
            // A plain domain, optionally with a path: play.example.ru, example.com/shop.
            new Rule("link", Pattern.compile("(?<![\\p{L}\\d@])(?:[\\p{L}\\d][\\p{L}\\d-]{1,40}\\.)+(?:" + TLD_ALL + ")(?![\\p{L}\\d])(?:/[^\\s]*)?", FLAGS)),
            // Disguised dots need longer labels, so ordinary sentences ("ну . нет") do not match.
            new Rule("link", Pattern.compile("(?<![\\p{L}\\d])[a-z\\d][a-z\\d-]{2,40}(?:" + LOOSE_DOT + "[a-z\\d][a-z\\d-]{1,40})*" + LOOSE_DOT + "(?:" + TLD_STRONG + ")(?![\\p{L}\\d])", FLAGS)),
            new Rule("invite", Pattern.compile("(?<![\\p{L}])(?:(?:залета|заход|переход|подпиш|подписыва|вступа|приход)\\p{L}*|го)\\s+(?:ко\\s+мне\\s+|к\\s+нам\\s+)?(?:на|в)\\s+(?:мой\\s+|мою\\s+|наш\\s+|нашу\\s+)?"
                    + "(?:серв\\p{L}*|дс|дискорд\\p{L}*|discord|тг|телег\\p{L}*|канал\\p{L}*|ютуб\\p{L}*|youtube|тикток\\p{L}*|tiktok|твич\\p{L}*|twitch)", FLAGS)),
            new Rule("invite", Pattern.compile("(?<![\\p{L}])(?:айпи|ip)(?:\\s+сервера)?\\s*[:\\-=]", FLAGS)),
            new Rule("invite", Pattern.compile("(?<![\\p{L}])(?:мой|наш)\\s+(?:серв\\p{L}*|дс|дискорд|тг|телеграм\\p{L}*)(?![\\p{L}])", FLAGS)));
    /** Domains that are part of normal staff work and never an advertisement. */
    private static final Set<String> ALLOWED = Set.of("anydesk", "rustdesk", "infinitybox", "infinity-box");

    private record Rule(String kind, Pattern pattern) { }

    private StaffAdDetector() { }

    public static List<StaffWordMatcher.Match> find(String body) {
        List<StaffWordMatcher.Match> found = new ArrayList<>();
        String server = serverLabel();
        for (Rule rule : RULES) {
            Matcher matcher = rule.pattern().matcher(body);
            while (matcher.find()) {
                String text = matcher.group().strip();
                String lower = text.toLowerCase(Locale.ROOT);
                if (ALLOWED.stream().anyMatch(lower::contains) || !server.isEmpty() && lower.contains(server)) continue;
                found.add(new StaffWordMatcher.Match(matcher.start(), matcher.end(), text.length() > 40 ? text.substring(0, 40) + "..." : text));
            }
        }
        // Keep the earliest, longest span where rules overlap (a Discord invite is also a link).
        found.sort(Comparator.comparingInt(StaffWordMatcher.Match::start).thenComparingInt(match -> -match.end()));
        List<StaffWordMatcher.Match> result = new ArrayList<>();
        int covered = -1;
        for (var match : found) if (match.start() >= covered) { result.add(match); covered = match.end(); }
        return result;
    }

    /** The connected server's own name (e.g. "infinitybox" from mc.infinitybox.ru) is never flagged. */
    private static String serverLabel() {
        var entry = MinecraftClient.getInstance().getCurrentServerEntry();
        if (entry == null || entry.address == null) return "";
        String host = entry.address.toLowerCase(Locale.ROOT).replaceAll(":\\d+$", "");
        String[] parts = host.split("\\.");
        return parts.length >= 2 && !host.matches("[\\d.]+") ? parts[parts.length - 2] : "";
    }
}
