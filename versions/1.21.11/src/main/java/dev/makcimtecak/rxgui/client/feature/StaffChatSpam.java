package dev.makcimtecak.rxgui.client.feature;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Hints for spam (2.7: the same message again and again), flood (2.3: six messages in ten seconds, long character runs,
 * one word over and over) and caps (2.4: six or more capital letters in all-caps words). Uses the message body and
 * the sender's recent messages seen by this client. Other players' nicknames are not caps or flood by themselves,
 * the rest of the message still is. A hint for the moderator only.
 */
public final class StaffChatSpam {
    public enum Kind {
        SPAM("2.7", "спам"), FLOOD("2.3", "флуд"), CAPS("2.4", "капс");
        public final String rule, label;
        Kind(String rule, String label) { this.rule = rule; this.label = label; }
    }
    /** {@code spans} are highlighted inside the body; empty when the whole message is the problem. */
    public record Hit(Kind kind, List<StaffWordMatcher.Match> spans, String reason) { }
    private record Sent(String text, long at) { }

    private static final long SPAM_WINDOW = 60_000, BURST_WINDOW = 10_000;
    private static final int SPAM_REPEATS = 3, BURST_MESSAGES = 6, CHAR_RUN = 8, WORD_REPEATS = 4, CAPS_LETTERS = 6;
    private static final Pattern RUN = Pattern.compile("(\\S)\\1{" + (CHAR_RUN - 1) + ",}");
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\d]+");
    private static final Map<String, Deque<Sent>> HISTORY = new LinkedHashMap<>(64, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Deque<Sent>> eldest) { return size() > 200; }
    };

    private StaffChatSpam() { }

    public static synchronized List<Hit> find(String player, String body, List<StaffNicknames.Span> nicknames, long now) {
        List<Hit> hits = new ArrayList<>();
        String key = player.toLowerCase(Locale.ROOT);
        Deque<Sent> recent = HISTORY.computeIfAbsent(key, k -> new ArrayDeque<>());
        while (!recent.isEmpty() && now - recent.peekFirst().at() > SPAM_WINDOW) recent.pollFirst();
        String normal = normalize(body);
        recent.addLast(new Sent(normal, now));
        if (recent.size() > 30) recent.pollFirst();

        long same = normal.length() >= 3 ? recent.stream().filter(sent -> sent.text().equals(normal)).count() : 0;
        if (same >= SPAM_REPEATS) hits.add(new Hit(Kind.SPAM, List.of(), "одно и то же сообщение " + same + (same % 10 >= 2 && same % 10 <= 4 && (same / 10) % 10 != 1 ? " раза" : " раз") + " за минуту"));

        List<StaffWordMatcher.Match> runs = new ArrayList<>();
        Matcher run = RUN.matcher(body);
        while (run.find()) if (nicknames.stream().noneMatch(nick -> nick.covers(run.start(), run.end()))) runs.add(new StaffWordMatcher.Match(run.start(), run.end(), run.group()));
        long burst = recent.stream().filter(sent -> now - sent.at() <= BURST_WINDOW).count();
        String repeated = repeatedWord(body, nicknames);
        if (!runs.isEmpty()) hits.add(new Hit(Kind.FLOOD, runs, "повтор символа " + runs.getFirst().word().length() + " раз"));
        else if (repeated != null) hits.add(new Hit(Kind.FLOOD, List.of(), "слово \"" + repeated + "\" повторяется"));
        else if (burst >= BURST_MESSAGES && same < SPAM_REPEATS) hits.add(new Hit(Kind.FLOOD, List.of(), burst + " сообщений за 10 секунд"));

        List<StaffWordMatcher.Match> caps = new ArrayList<>();
        int capitals = 0;
        Matcher word = WORD.matcher(body);
        while (word.find()) {
            // A nickname counts only when typed in capitals the player does not have ("GITARA" for Gitara).
            if (nicknames.stream().anyMatch(nick -> nick.exact() && nick.covers(word.start(), word.end()))) continue;
            String w = word.group();
            int letters = (int) w.codePoints().filter(Character::isLetter).count();
            if (letters >= 2 && w.codePoints().filter(Character::isLetter).allMatch(Character::isUpperCase)) {
                caps.add(new StaffWordMatcher.Match(word.start(), word.end(), w));
                capitals += letters;
            }
        }
        if (capitals >= CAPS_LETTERS) hits.add(new Hit(Kind.CAPS, caps, capitals + " заглавных букв"));
        return hits;
    }

    /** Lower case, ё as е, no punctuation, and runs of one letter folded: "ПРИВЕЕЕТ!!" and "привет" are the same. */
    static String normalize(String text) {
        String letters = text.toLowerCase(Locale.ROOT).replace('ё', 'е').replaceAll("[^\\p{L}\\d]+", "");
        return letters.replaceAll("(.)\\1+", "$1");
    }

    /** A nickname is one word ("xx_xx_xx_xx" repeats nothing), but writing it over and over is still flood. */
    private static String repeatedWord(String body, List<StaffNicknames.Span> nicknames) {
        Map<String, Integer> counts = new HashMap<>();
        String previous = null;
        int streak = 0;
        Matcher word = WORD.matcher(body);
        int from = 0;
        while (word.find(from)) {
            StaffNicknames.Span nick = nicknames.stream().filter(n -> n.covers(word.start(), word.end())).findFirst().orElse(null);
            String w = (nick == null ? word.group() : body.substring(nick.start(), nick.end())).toLowerCase(Locale.ROOT);
            from = nick == null ? word.end() : nick.end();
            if (w.length() < 2) { previous = null; streak = 0; continue; }
            streak = w.equals(previous) ? streak + 1 : 1;
            previous = w;
            int total = counts.merge(w, 1, Integer::sum);
            if (streak >= WORD_REPEATS || total >= WORD_REPEATS + 1) return w;
        }
        return null;
    }

    /** For tests: forget the history between scenarios. */
    public static synchronized void clear() { HISTORY.clear(); }
}
