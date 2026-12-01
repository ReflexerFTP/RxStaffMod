package dev.makcimtecak.rxgui.client.feature;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Parses server acknowledgements; permission to credit a moderator is checked by the journal. */
public final class StaffPunishmentFeedback {
    private static final String NAME = "[a-z0-9_]{3,16}";
    private static final String END_NAME = "(?![a-z0-9_])";
    private static final Pattern COLORS = Pattern.compile("(?i)(?:§[0-9a-fk-orx]|&[0-9a-fk-orx]|#[a-f0-9]{6})");
    private static final Pattern PREFIX = Pattern.compile("^(?:\\[[^]\\r\\n]{1,60}]\\s*)+");
    private static final Pattern EN_ACTOR = Pattern.compile("^(?:moderator\\s+)?(" + NAME + "|you)\\s+(?:(?:has|have)\\s+)?(?:temporarily\\s+)?(ip[- ]?banned|banned|ip[- ]?muted|muted)\\s+(?:player\\s+)?(" + NAME + ")" + END_NAME);
    private static final Pattern RU_ACTOR = Pattern.compile("^(?:(?:модератор|администратор)\\s+)?(" + NAME + "|вы)\\s+(?:успешно\\s+)?(забанил[аи]?|замутил[аи]?|замьютил[аи]?|замучил[аи]?|заблокировал[аи]?)\\s+(?:игрока?\\s+)?(" + NAME + ")" + END_NAME);
    private static final Pattern PASSIVE = Pattern.compile("^(?:(?:игрок|player)\\s+)?(" + NAME + ")\\s+(?:(?:был|was|is|has\\s+been)\\s+)?(?:(?:временно|temporarily)\\s+)?(забанен|замучен|замьючен|замутен|заблокирован|ip[- ]?banned|banned|ip[- ]?muted|muted)(?![a-zа-яё])");
    private static final Pattern EN_DIRECT = Pattern.compile("^(?:successfully\\s+)(ip[- ]?banned|banned|ip[- ]?muted|muted)\\s+(?:player\\s+)?(" + NAME + ")" + END_NAME);
    private static final Pattern RU_DIRECT = Pattern.compile("^(?:(вы)\\s+)?(?:успешно\\s+)?(?:выдали|выдан)\\s+(?:временный\\s+)?(бан|мут)\\s+(?:игроку\\s+)?(" + NAME + ")" + END_NAME);
    private static final Pattern BY_EXECUTOR = Pattern.compile("(?:\\s+(?:by|модератором|администратором)\\s+)(" + NAME + ")" + END_NAME);
    private static final Pattern EXECUTOR_FIELD = field("(?:[mм]одератор|executor|moderator|staff)", "(" + NAME + ")" + END_NAME);
    private static final Pattern REASON_FIELD = field("(?:причина(?:\\s+(?:бана|мута))?|reason)", "([^\\r\\n]+)");
    private static final Pattern DURATION_FIELD = field("(?:[cс]рок(?:\\s+блокировки)?|duration|time)", "([^\\r\\n]+)");
    private static final Pattern FAILURE = Pattern.compile("(?:недостаточно прав|нет(?:у)? прав|игрок(?:а)?(?:\\s+" + NAME + ")?\\s+не найден|время указано неверно|неверн(?:ое|ая|ый) (?:время|срок|продолжительность)|уже забанен|уже замучен|уже замутен|нельзя забанить|не может быть замучен|необходимо подождать|максимально доступная продолжительность|внутренняя ошибка|не подключ[её]н к базе|не удалось выполнить команду|вы должны указать причину|использование:|эту команду можно использовать только|муты не включены|не в муте|вы сейчас никого не проверяете|no permission|do not have permission|don't have permission|insufficient permission|player not found|unknown player|invalid (?:duration|time)|already (?:banned|muted)|cannot (?:ban|mute)|can't (?:ban|mute)|may not (?:ban|mute)|not allowed|exempt|must wait|cooldown|duration limit|maximum duration|internal error|not connected to (?:the )?database|failed to|usage:)");
    private static final Pattern REJECT_TARGET = Pattern.compile("(?:^(" + NAME + ")\\s+|(?:игрока?|player)\\s+(" + NAME + ")" + END_NAME + ")");

    private StaffPunishmentFeedback() { }

    public record Parsed(String type, String player, String executor, String reason, String duration, boolean ipBan) { }

    /** Executor "you" is reserved for an explicit personal response; it still needs a pending intent. */
    public static Parsed parse(String raw) {
        if (raw == null || raw.isBlank() || raw.length() > 65_536) return null;
        String plain = COLORS.matcher(raw).replaceAll("").replace("\\n", "\n").strip();
        if (plain.indexOf('➭') >= 0 || plain.startsWith("[ᴍsɢ]") || plain.startsWith("[Проверка]")
                || plain.matches("(?s)^<[A-Za-z0-9_]{3,16}>.*")) return null;
        String full = normalize(plain);
        String line = plain.lines().filter(value -> !value.isBlank()).findFirst().orElse("").strip();
        line = PREFIX.matcher(line).replaceFirst("").strip();
        String head = normalize(line);
        // These describe existing state, an attempted join, an undo, or a command
        // dispatch. In particular RxChecker's dispatch boolean is not ban success.
        if (head.contains("пытался") || head.contains("пыталась") || head.contains("tried to")
                || head.contains("attempted to") || head.contains("наказание для") && head.contains("выдано")
                || head.contains("unbanned") || head.contains("unmuted") || head.contains("разбан")
                || head.contains("снят") || head.contains("снял")) return null;

        String type = "", player = "", executor = "", reason = "", duration = "";
        Matcher match = EN_ACTOR.matcher(head);
        if (match.find()) {
            executor = original(line, match, 1); player = original(line, match, 3); type = kind(match.group(2));
        } else if ((match = RU_ACTOR.matcher(head)).find()) {
            executor = match.group(1).equals("вы") ? "you" : original(line, match, 1);
            player = original(line, match, 3); type = kind(match.group(2));
        } else if ((match = PASSIVE.matcher(head)).find()) {
            player = original(line, match, 1); type = kind(match.group(2));
            Matcher by = BY_EXECUTOR.matcher(head.substring(match.end()));
            if (by.find()) executor = line.substring(match.end() + by.start(1), match.end() + by.end(1));
        } else if ((match = EN_DIRECT.matcher(head)).find()) {
            executor = "you"; player = original(line, match, 2); type = kind(match.group(1));
        } else if ((match = RU_DIRECT.matcher(head)).find()) {
            executor = match.group(1) == null ? "" : "you"; player = original(line, match, 3); type = kind(match.group(2));
        }
        if (type.isEmpty()) {
            if (!FAILURE.matcher(head).find()) return null;
            Matcher target = REJECT_TARGET.matcher(head);
            if (target.find()) {
                int group = target.group(1) == null ? 2 : 1;
                String candidate = original(line, target, group);
                if (!candidate.equalsIgnoreCase("player") && !candidate.equalsIgnoreCase("error")) player = candidate;
            }
            return new Parsed("reject", player, "", line, "", false);
        }
        Matcher who = EXECUTOR_FIELD.matcher(full);
        if (who.find()) {
            String metadataExecutor = original(plain, who, 1);
            // Contradictory moderator data is not a reliable acknowledgement.
            if (!executor.isEmpty() && !executor.equalsIgnoreCase("you") && !executor.equalsIgnoreCase(metadataExecutor)) return null;
            executor = metadataExecutor;
        }
        Matcher why = REASON_FIELD.matcher(full);
        if (why.find()) reason = original(plain, why, 1).strip();
        Matcher when = DURATION_FIELD.matcher(full);
        if (when.find()) duration = original(plain, when, 1).strip();
        boolean ipBan = type.equals("ban") && (head.contains("ipban") || head.contains("ip-ban")
                || head.contains("ip banned") || head.contains("ip-banned") || head.contains("по айпи") || head.contains("по ip"));
        return new Parsed(type, player, executor, reason, duration, ipBan);
    }

    private static Pattern field(String label, String capture) {
        return Pattern.compile("(?m)^[^\\r\\n\\p{L}\\p{N}]*" + label + "\\s*(?:[:>→-])\\s*" + capture);
    }

    private static String original(String source, Matcher match, int group) { return source.substring(match.start(group), match.end(group)); }
    private static String kind(String verb) { return verb.contains("mute") || verb.contains("мут") || verb.contains("мью") || verb.contains("муч") ? "mute" : "ban"; }

    /** One-char mappings preserve offsets so displayed names and reasons retain their original case. */
    private static String normalize(String value) {
        StringBuilder result = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = Character.toLowerCase(value.charAt(i));
            result.append(switch (c) {
                case 'ᴀ' -> 'а'; case 'ʜ' -> 'н'; case 'ᴇ' -> 'е'; case 'ᴏ' -> 'о';
                case 'ᴘ' -> 'р'; case 'ᴛ' -> 'т'; case 'ᴍ' -> 'м'; case 'ᴋ' -> 'к';
                case 'ʙ' -> 'в'; case 'ᴄ' -> 'с'; default -> c;
            });
        }
        return result.toString();
    }
}
