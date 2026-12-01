package dev.makcimtecak.rxgui.client.feature;

import java.util.List;

import static dev.makcimtecak.rxgui.client.feature.StaffRule.Action.*;

/** Final text of the supplied rules, including the amendments at the file's end. */
public final class StaffRules {
    private static final List<StaffRule> RULES = List.of(
            new StaffRule("2.1", "Оскорбление или провокация игрока", "Insulting or provoking a player", MUTE, "1h", true),
            new StaffRule("2.2", "Оскорбление родителей", "Insulting parents", MUTE, "2h", true),
            new StaffRule("2.3", "Флуд или организация флуда", "Flooding or organizing chat flooding", MUTE, "40m", true),
            new StaffRule("2.4", "Злоупотребление капсом от 6 букв", "Excessive caps using six or more letters", MUTE, "30m", true),
            new StaffRule("2.5", "Угрозы игроку: докс, пробив, угрозы жизни и другие угрозы", "Threatening a player: doxxing, exposing personal data or threats to life", MUTE, "2h", true),
            new StaffRule("2.6", "Пропаганда нацизма, терроризма, наркотиков или казино", "Promoting Nazism, terrorism, drugs or casinos", MUTE, "17d", true),
            new StaffRule("2.7", "Спам в чате или в /msg", "Spamming chat or /msg", MUTE, "30m", true),
            new StaffRule("2.8", "Реклама серверов и любого другого контента", "Advertising servers or other content", MUTE, "7d", true),
            new StaffRule("2.9", "Оскорбление сервера", "Insulting the server", MUTE, "5h", true),
            new StaffRule("2.10", "Оскорбление модерации или администрации", "Insulting moderators or administrators", MUTE, "3h", true),
            new StaffRule("2.11", "Критика работы КП / ТТ / ЮТ", "Criticizing the work of KP / TT / YT", MUTE, "50m", true),
            new StaffRule("2.12", "Попрошайничество ресурсов, донатной валюты и другого", "Begging for resources, donation currency or other items", MUTE, "20m", true),
            new StaffRule("3.1", "Использование или хранение читов и читерских модификаций", "Using or storing cheats and cheating modifications", IP_BAN, "30d", false),
            new StaffRule("3.2", "Отказ от проверки", "Refusing a staff check", IP_BAN, "30d", false),
            new StaffRule("3.3", "Оскорбление проверяющего или неадекватное поведение на проверке", "Insulting the moderator or misconduct during a check", IP_BAN, "30d", false),
            new StaffRule("3.4", "Обход бана или новый аккаунт для обхода бана", "Evading a ban or creating an account to evade a ban", IP_BAN, "30d", false),
            new StaffRule("3.5", "Признание в использовании читов", "Admitting to using cheats", BAN, "25d", false),
            new StaffRule("3.6", "Превышение лимита команды: максимум 4 игрока", "Exceeding the team limit: at most four players", IP_BAN, "7d", false),
            new StaffRule("3.8", "Максимум 3 аккаунта. Лишние аккаунты подлежат бану; срок в правилах не указан", "At most three accounts. Extra accounts are banned; no duration is specified", INFORMATION, "", false),
            new StaffRule("3.9", "Попытки вызвать неполадки, лаги или обрушить сервер", "Deliberately causing malfunctions, lag or a server crash", PERMANENT_BAN, "", false),
            new StaffRule("3.10", "Неприемлемый или оскорбительный ник, название чита, ник как у администрации", "An inappropriate or offensive name, a cheat name, or impersonating staff", BAN, "3d", false),
            new StaffRule("3.11", "Использование или сокрытие багов и недоработок сервера", "Exploiting or concealing server bugs", IP_BAN, "7d", false),
            new StaffRule("3.12", "Препятствование проверкам администрации или персонала", "Obstructing checks by administrators or staff", IP_BAN, "30d", false),
            new StaffRule("3.13", "Команда с читером при наличии доказательств", "Teaming with a cheater when supported by evidence", IP_BAN, "7d", false),
            new StaffRule("3.15", "Использование ника, точно похожего на ник другого игрока", "Using a name that closely impersonates another player", IP_BAN, "3d", false)
    );
    private static final List<StaffRule> CHAT = RULES.stream().filter(StaffRule::chat).toList();
    private static final List<StaffRule> GAME = RULES.stream().filter(rule -> !rule.chat()).toList();

    private StaffRules() { }

    public static List<StaffRule> all() { return RULES; }
    public static List<StaffRule> chat() { return CHAT; }
    public static List<StaffRule> game() { return GAME; }

    public static boolean matches(StaffRule rule, String query) {
        if (query == null || query.isBlank()) return true;
        if (query.strip().matches("[0-9]+\\.[0-9]+")) return rule.id().equals(query.strip());
        String keywords = switch (rule.id()) {
            case "2.1", "2.2", "2.9", "2.10", "3.3" -> "оскорбление оскорбления оскорб insult insults abuse токсичность toxic";
            case "2.3", "2.7" -> "спам флуд спамить спамит flood spam";
            case "2.4" -> "капс caps uppercase";
            case "2.5" -> "докс угрозы dox threats";
            case "2.8" -> "реклама advertising ads";
            case "3.1", "3.5", "3.13" -> "читы чит читер читеры читы cheats cheat hacker hacks";
            case "3.2" -> "отказ отказался проверка refused refusal check";
            case "3.4" -> "обход бана ban evasion";
            case "3.6" -> "тим команда team teaming";
            case "3.8" -> "твинки мультиакк аккаунты alts accounts";
            case "3.9" -> "краш лаг crash lag";
            case "3.11" -> "баг баги дюп bug exploit dupe";
            default -> "";
        };
        String haystack = (rule.title(false) + " " + rule.title(true) + " " + keywords).toLowerCase(java.util.Locale.ROOT).replace('ё', 'е');
        for (String word : query.strip().toLowerCase(java.util.Locale.ROOT).replace('ё', 'е').split("\\s+"))
            if (!haystack.contains(word)) return false;
        return true;
    }

    public static void togglePinned(StaffRule rule) {
        StaffConfig config = StaffConfig.get();
        if (!config.pinnedRules.add(rule.id())) config.pinnedRules.remove(rule.id());
        config.save();
    }

    public static boolean isPinned(StaffRule rule) { return StaffConfig.get().pinnedRules.contains(rule.id()); }
}
