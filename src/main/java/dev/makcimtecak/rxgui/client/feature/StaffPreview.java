package dev.makcimtecak.rxgui.client.feature;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.client.MinecraftClient;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Preview build only (resource flag {@code /assets/rxgui/preview.flag}): a local stand-in for RxTeam, RxReport and
 * RxChecker that answers with the same JSON the real plugins send, so every screen can be tried in singleplayer.
 * Nothing here ever reaches a server; release jars do not contain the flag, so {@link #ENABLED} is false there.
 */
public final class StaffPreview {
    public static final boolean ENABLED = StaffPreview.class.getResource("/assets/rxgui/preview.flag") != null;
    /** Screenshot tour (-Drxstaff.tour=dir): the panel runs on the title screen, without a world. */
    public static final boolean TOUR = ENABLED && System.getProperty("rxstaff.tour") != null;
    private static final String[] STAFF = {"Moder_Alex", "HelperKate", "Admin_Max", "Sergey_MD", "NightOwl", "Lena_Help", "Bogdan777"};
    private static final String[] RANKS = {"Модер", "Стажёр", "Админ", "Куратор", "Ст.Модер", "Ст.Стажёр", "Деп.Куратор"};
    private static final List<JsonObject> CHAT = new ArrayList<>();
    private static final Map<String, Report> REPORTS = new LinkedHashMap<>();
    private record Report(String id, String name, int count, long lastId, long lastAt, String reason, String[] owner) { }
    private static long checkEnd, checkAllocated;
    private static boolean seeded;

    private StaffPreview() { }

    private static String me() {
        MinecraftClient client = MinecraftClient.getInstance();
        return client.player == null ? "Player" : client.player.getGameProfile().getName();
    }

    private static void seed() {
        if (seeded) return;
        seeded = true;
        long now = System.currentTimeMillis();
        String[][] lines = {{"Admin_Max", "Всем привет, сегодня проверяем жалобы на читеров с арены"},
                {"Moder_Alex", "Принял, беру Cheater_228 на проверку"}, {"HelperKate", "В общем чате опять спамят рекламой, замутила двоих"},
                {"Sergey_MD", "Кто свободен — гляньте очередь жалоб, там 5 штук на одного игрока"}};
        for (int i = 0; i < lines.length; i++) CHAT.add(row(lines[i][0], rank(lines[i][0]), lines[i][1], now - (lines.length - i) * 240_000L));
        report("Cheater_228", 5, "Килаура и флай на арене, есть видео", now - 120_000);
        report("SpamBot_01", 3, "Реклама другого сервера в чате", now - 600_000);
        report("ToxicGuy", 2, "Оскорбления игроков в общем чате", now - 1_800_000);
        report("XrayMiner", 1, "Подозрительно быстро находит алмазы", now - 3_600_000);
        // An older backlog spread over 40 days, so periods and several queue pages can be tried.
        String[] reasons = {"Читы на арене", "Спам в чате", "Оскорбления", "Подозрение на X-ray", "Реклама"};
        for (int i = 0; i < 41; i++) report("Player_" + (100 + i), 1 + i % 4, reasons[i % reasons.length], now - 7_200_000L - i * 79_200_000L);
        checkAllocated = 15 * 60_000L;
        checkEnd = now + 9 * 60_000L + 30_000L;
    }

    private static void report(String name, int count, String reason, long at) {
        String id = UUID.nameUUIDFromBytes(name.getBytes()).toString();
        REPORTS.put(id, new Report(id, name, count, REPORTS.size() * 10L + count, at, reason, new String[]{"", ""}));
    }

    private static String rank(String name) {
        for (int i = 0; i < STAFF.length; i++) if (STAFF[i].equals(name)) return RANKS[i];
        return "Модер";
    }

    private static JsonObject row(String name, String rank, String message, long at) {
        JsonObject row = new JsonObject();
        row.addProperty("name", name); row.addProperty("rank", rank); row.addProperty("message", message); row.addProperty("at", at);
        return row;
    }

    /** Deterministic pseudo numbers so a period always shows the same values while you click around. */
    private static long number(String seed, int max) { return Math.floorMod((seed + "rx").hashCode(), max + 1); }
    private static long scale(String period) { return switch (period) { case "day" -> 1; case "week" -> 6; case "month" -> 24; default -> 90; }; }

    /** RxTeam stand-in: request JSON in, response JSON out. */
    static JsonObject team(JsonObject request) {
        seed();
        String action = request.get("action").getAsString();
        JsonObject out = new JsonObject();
        out.addProperty("protocol", StaffTeam.PROTOCOL); out.addProperty("request", request.get("request").getAsLong());
        out.addProperty("action", action); out.addProperty("status", "ok");
        long now = System.currentTimeMillis();
        switch (action) {
            case "hello" -> {
                JsonArray perms = new JsonArray();
                for (String p : new String[]{"gui", "stats", "tops", "team", "chat", "admin", "reports", "checks"}) perms.add(p);
                out.add("perms", perms);
                out.addProperty("server", "Preview"); out.addProperty("minimumVersion", "2.7.0"); out.addProperty("outdated", false);
                out.addProperty("rank", "Ст.Модер"); out.addProperty("donate", "Элита");
            }
            case "stats" -> {
                String period = request.get("period").getAsString();
                String player = request.has("target") ? request.get("target").getAsString() : me();
                long k = scale(period);
                out.addProperty("period", period); out.addProperty("player", player); out.addProperty("own", !request.has("target"));
                out.addProperty("bans", k * (2 + number(player + "b", 4))); out.addProperty("ipbans", k * number(player + "i", 2));
                out.addProperty("mutes", k * (4 + number(player + "m", 6))); out.addProperty("warns", k * number(player + "w", 3));
                out.addProperty("kicks", k * number(player + "k", 2)); out.addProperty("checks", k * (1 + number(player + "c", 2)));
                out.addProperty("checksPunished", k * number(player + "c", 1)); out.addProperty("resolved", k * (2 + number(player + "r", 3)));
                out.addProperty("reports", k * (5 + number(player + "r", 8))); out.addProperty("onlineMillis", k * (3_600_000L + number(player + "o", 7_200_000)));
            }
            case "tops" -> {
                String kind = request.get("kind").getAsString(), period = request.get("period").getAsString();
                List<String> names = new ArrayList<>(List.of(STAFF));
                names.add(me());
                names.sort((a, b) -> Long.compare(value(b, kind, period), value(a, kind, period)));
                JsonArray rows = new JsonArray();
                int myRank = 0;
                for (int i = 0; i < names.size(); i++) {
                    if (names.get(i).equals(me())) myRank = i + 1;
                    if (i >= 10) continue;
                    JsonObject row = new JsonObject();
                    row.addProperty("rank", i + 1); row.addProperty("name", names.get(i)); row.addProperty("value", value(names.get(i), kind, period));
                    rows.add(row);
                }
                out.add("rows", rows); out.addProperty("myRank", myRank); out.addProperty("myValue", value(me(), kind, period));
                out.addProperty("total", names.size()); out.addProperty("kind", kind); out.addProperty("period", period);
            }
            case "team" -> {
                JsonArray rows = new JsonArray();
                int with = 0, without = 0;
                for (int i = 0; i < STAFF.length; i++) {
                    boolean mod = i % 3 != 2;
                    JsonObject row = new JsonObject();
                    row.addProperty("name", STAFF[i]); row.addProperty("rank", RANKS[i]); row.addProperty("mod", mod);
                    row.addProperty("donate", i % 2 == 0 ? "Элита" : "");
                    row.addProperty("pending", false); row.addProperty("version", mod ? (i == 4 ? "2.6.0+mc1.21.4" : "2.7.0+mc1.21.4") : "");
                    row.addProperty("outdated", i == 4); row.addProperty("afk", i == 5); row.addProperty("checking", i == 0 ? "Cheater_228" : "");
                    row.addProperty("since", now - (i + 1) * 1_380_000L);
                    rows.add(row);
                    if (mod) with++; else without++;
                }
                out.add("rows", rows); out.addProperty("withMod", with); out.addProperty("withoutMod", without);
            }
            case "chat.history" -> {
                JsonArray rows = new JsonArray();
                CHAT.forEach(rows::add);
                out.add("rows", rows);
            }
            case "chat.send" -> {
                JsonObject row = row(me(), "Ст.Модер", request.get("text").getAsString(), now);
                CHAT.add(row);
                JsonObject push = new JsonObject();
                push.addProperty("protocol", StaffTeam.PROTOCOL); push.addProperty("request", 0); push.addProperty("push", "chat"); push.add("row", row);
                StaffTeam.previewPush(push);
            }
            case "admin.info" -> {
                out.addProperty("litebans", true); out.addProperty("checker", true); out.addProperty("reports", true);
                out.addProperty("version", "1.0.0 (preview)"); out.addProperty("minimumVersion", "2.7.0");
            }
            case "admin.import" -> { out.addProperty("count", 37 * request.get("days").getAsInt() / 7); out.addProperty("days", request.get("days").getAsInt()); }
            case "admin.reload" -> { }
            default -> out.addProperty("status", "invalid");
        }
        return out;
    }

    private static long value(String name, String kind, String period) {
        long base = 1 + number(name + kind, 12);
        return kind.equals("online") ? scale(period) * (1_800_000L + base * 900_000L) : scale(period) * base;
    }

    /** One demo report pushed shortly after joining so the toast can be seen. */
    /** For tests: another moderator takes a player's reports. */
    public static void assign(String name, String ownerId, String ownerName) {
        for (Report r : REPORTS.values()) if (r.name().equals(name)) { r.owner()[0] = ownerId; r.owner()[1] = ownerName; }
    }

    static JsonObject reportPush() {
        JsonObject push = new JsonObject();
        push.addProperty("protocol", StaffTeam.PROTOCOL); push.addProperty("request", 0); push.addProperty("push", "report");
        push.addProperty("reporter", "Player_Steve"); push.addProperty("target", "Cheater_228"); push.addProperty("reason", "Летает над ареной");
        return push;
    }

    /** RxChecker stand-in for rxstaff:checks. */
    static JsonObject checks(JsonObject request) {
        seed();
        long now = System.currentTimeMillis();
        String action = request.get("action").getAsString();
        String status = "ok";
        if (action.equals("stop")) { if (checkEnd == 0) status = "missing"; checkEnd = 0; }
        if (action.equals("addtime")) {
            if (checkEnd == 0) status = "missing";
            else { checkEnd = Math.max(now, checkEnd) + 5 * 60_000L; checkAllocated += 5 * 60_000L; }
        }
        JsonObject out = new JsonObject();
        out.addProperty("protocol", 1); out.addProperty("request", request.get("request").getAsLong()); out.addProperty("serverTime", now);
        out.addProperty("status", status); out.addProperty("actions", true); out.addProperty("active", checkEnd != 0);
        if (checkEnd != 0) {
            out.addProperty("player", "Cheater_228"); out.addProperty("startedAt", checkEnd - checkAllocated);
            out.addProperty("endAt", checkEnd); out.addProperty("allocatedMillis", checkAllocated);
        }
        return out;
    }

    /** RxReport stand-in for rxstaff:reports: claim/release/resolve change local state like the real queue. */
    static JsonObject reports(JsonObject request, String moderatorId) {
        seed();
        String action = request.get("action").getAsString(), status = "ok";
        if (!action.equals("snapshot")) {
            Report target = REPORTS.get(request.get("target").getAsString());
            if (target == null) status = "missing";
            else switch (action) {
                case "claim" -> { target.owner()[0] = moderatorId; target.owner()[1] = me(); }
                case "release" -> { target.owner()[0] = ""; target.owner()[1] = ""; }
                case "resolve" -> { if (target.owner()[0].equals(moderatorId)) REPORTS.remove(target.id()); else status = "conflict"; }
                default -> status = "invalid";
            }
        }
        int filter = request.get("filter").getAsInt(), sort = request.get("sort").getAsInt(), page = request.get("page").getAsInt();
        List<Report> list = new ArrayList<>(REPORTS.values());
        if (filter == 1) list.removeIf(r -> !r.owner()[0].isEmpty());
        if (filter == 2) list.removeIf(r -> !r.owner()[0].equals(moderatorId));
        list.sort(switch (sort) {
            case 1 -> (a, b) -> Long.compare(b.lastAt(), a.lastAt());
            case 2 -> (a, b) -> Long.compare(a.lastAt(), b.lastAt());
            default -> (a, b) -> Integer.compare(b.count(), a.count());
        });
        JsonArray rows = new JsonArray();
        int waiting = 0, mine = 0;
        for (Report r : REPORTS.values()) { if (r.owner()[0].isEmpty()) waiting++; else if (r.owner()[0].equals(moderatorId)) mine++; }
        // Same paging as RxReport: 20 rows, the page clamped to the filtered total.
        int pages = Math.max(1, (list.size() + 19) / 20);
        page = Math.clamp(page, 0, pages - 1);
        list = list.subList(page * 20, Math.min(list.size(), page * 20 + 20));
        for (Report r : list) {
            JsonObject row = new JsonObject();
            row.addProperty("id", r.id()); row.addProperty("name", r.name()); row.addProperty("count", r.count());
            row.addProperty("lastId", r.lastId()); row.addProperty("lastAt", r.lastAt()); row.addProperty("reason", r.reason());
            row.addProperty("owner", r.owner()[0]); row.addProperty("ownerName", r.owner()[1]);
            rows.add(row);
        }
        JsonObject out = new JsonObject();
        out.addProperty("protocol", 1); out.addProperty("request", request.get("request").getAsLong()); out.addProperty("status", status);
        out.addProperty("total", REPORTS.size()); out.addProperty("waiting", waiting); out.addProperty("mine", mine);
        out.addProperty("page", page); out.addProperty("pages", pages); out.addProperty("sort", sort); out.addProperty("filter", filter);
        out.addProperty("serverTime", System.currentTimeMillis()); out.add("rows", rows);
        return out;
    }
}
