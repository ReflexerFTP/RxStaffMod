package dev.makcimtecak.rxgui.client.feature;

import com.google.gson.*;
import java.util.*;

/** Server snapshots only; requests never optimistically change a check or claim. */
public final class StaffLiveData {
    public record Check(String player, long remaining, long allocated, long receivedNanos) {
        public long remainingNow() { return Math.max(0, remaining - (System.nanoTime() - receivedNanos) / 1_000_000); }
    }
    public record Report(String id, String name, int count, long lastId, long lastAt, String reason, String owner, String ownerName) { }
    private static Check check;
    private static List<Report> reports = List.of();
    private static long checksAt, reportsAt;
    private static String checksStatus = "unavailable", reportsStatus = "unavailable";
    private static boolean checkActions;
    private static int total, waiting, mine, page, pages = 1, sort, filter;
    private static long serverTime;
    /*
     * Period view (client only, RxReport is unchanged): StaffLive pages through the queue newest first until the
     * period starts, then the list is filtered, sorted and paged here. Counts are a player's unresolved reports.
     */
    public static final int PAGE = 20;
    private static int period, viewPage, viewSort, viewFilter;
    private static boolean viewing, periodTruncated;
    private static List<Report> periodAll;
    private StaffLiveData() { }

    public static int period() { return period; }
    /** 0 all time, 1 last 24 hours, 2 last 7 days, 3 last 30 days. */
    public static void period(int value) {
        int next = Math.clamp(value, 0, 3);
        if (next == period) return;
        period = next; periodAll = null; viewPage = 0;
    }
    public static long periodMillis() { return period == 1 ? 86_400_000L : period == 2 ? 7 * 86_400_000L : period == 3 ? 30 * 86_400_000L : 0; }
    /** Whether the panel is open; the period view only applies there (marks and the badge use the live queue). */
    public static void viewing(boolean open) { viewing = open; }
    public static boolean periodWanted() { return period > 0 && viewing; }
    public static boolean periodActive() { return periodWanted() && periodAll != null; }
    public static boolean periodLoading() { return periodWanted() && periodAll == null; }
    public static boolean periodTruncated() { return periodTruncated; }
    public static void view(int nextPage, int nextSort, int nextFilter) {
        viewSort = Math.clamp(nextSort, 0, 2); viewFilter = Math.clamp(nextFilter, 0, 2);
        viewPage = Math.clamp(nextPage, 0, Math.max(0, viewPages() - 1));
    }
    /** Called by StaffLive when a scan reaches the start of the period. */
    public static void publishPeriod(List<Report> rows, boolean truncated) {
        periodAll = List.copyOf(rows); periodTruncated = truncated;
        viewPage = Math.clamp(viewPage, 0, Math.max(0, viewPages() - 1));
    }
    public static long serverTime() { return serverTime; }
    /** The page as the server sent it, before any period view. */
    public static List<Report> rawReports() { return reports; }
    public static int rawPage() { return page; }
    public static int rawPages() { return pages; }

    private static List<Report> viewRows() {
        String me = StaffStatisticsRuntime.moderatorId();
        Comparator<Report> order = viewSort == 1 ? Comparator.comparingLong(Report::lastAt).reversed()
                : viewSort == 2 ? Comparator.comparingLong(Report::lastAt)
                : Comparator.comparingInt(Report::count).reversed().thenComparing(Comparator.comparingLong(Report::lastAt).reversed());
        return periodAll.stream().filter(r -> viewFilter == 0 || viewFilter == 1 && r.owner().isEmpty() || viewFilter == 2 && r.owner().equals(me))
                .sorted(order).toList();
    }
    private static int viewPages() { return periodAll == null ? 1 : Math.max(1, (viewRows().size() + PAGE - 1) / PAGE); }

    public static void clear() {
        check = null; reports = List.of(); checksAt = reportsAt = 0; checkActions = false;
        checksStatus = reportsStatus = "unavailable";
        total = waiting = mine = page = sort = filter = 0; pages = 1;
        periodAll = null; viewPage = 0;
    }
    public static Check check() { return check; }
    public static List<Report> reports() {
        if (!periodActive()) return reports;
        List<Report> rows = viewRows();
        int from = Math.min(rows.size(), viewPage * PAGE);
        return rows.subList(from, Math.min(rows.size(), from + PAGE));
    }
    public static int total() { return periodActive() ? periodAll.size() : total; }
    public static int waiting() { return periodActive() ? (int) periodAll.stream().filter(r -> r.owner().isEmpty()).count() : waiting; }
    public static int mine() {
        if (!periodActive()) return mine;
        String me = StaffStatisticsRuntime.moderatorId();
        return (int) periodAll.stream().filter(r -> r.owner().equals(me)).count();
    }
    public static int page() { return periodActive() ? viewPage : page; }
    public static int pages() { return periodActive() ? viewPages() : pages; }
    public static int sort() { return periodWanted() ? viewSort : sort; }
    public static int filter() { return periodWanted() ? viewFilter : filter; }
    /** Live queue counter regardless of the period view (drawer badge). */
    public static int waitingAll() { return waiting; }
    public static boolean checksFresh() { return checksAt != 0 && System.nanoTime() - checksAt < 8_000_000_000L && checksStatus.equals("ok"); }
    public static boolean reportsFresh() { return reportsAt != 0 && System.nanoTime() - reportsAt < 20_000_000_000L && !Set.of("denied", "error", "unavailable").contains(reportsStatus); }
    public static String checksStatus() { return checksStatus; }
    public static boolean checkActions() { return checkActions && checksFresh(); }
    public static String reportsStatus() { return reportsStatus; }
    public static void unavailable(boolean checks) {
        if (checks) { checksStatus = "unavailable"; check = null; checksAt = 0; }
        else { reportsStatus = "unavailable"; reports = List.of(); reportsAt = 0; total = waiting = mine = 0; }
    }
    public static boolean accept(boolean checks, JsonObject json) {
        try {
            if (json.get("protocol").getAsInt() != 1) return false;
            String status = json.get("status").getAsString();
            if (checks) {
                Check next = null;
                if (!status.equals("denied") && json.has("active") && json.get("active").getAsBoolean()) {
                    String player = json.get("player").getAsString();
                    long server = json.get("serverTime").getAsLong(), end = json.get("endAt").getAsLong();
                    long allocated = json.get("allocatedMillis").getAsLong();
                    if (!StaffRuntime.validPlayer(player) || allocated <= 0 || allocated > 604800000L) return false;
                    next = new Check(player, Math.clamp(end - server, 0, 604800000L), allocated, System.nanoTime());
                }
                // Action replies ("missing", "limit", "invalid") still carry the authoritative snapshot.
                check = next; checksStatus = status.equals("denied") ? "denied" : "ok"; checksAt = System.nanoTime();
                checkActions = json.has("actions") && json.get("actions").getAsBoolean();
            } else {
                if (status.equals("invalid")) { reportsAt = System.nanoTime(); return true; }
                if (status.equals("denied") || status.equals("error")) {
                    reports = List.of(); total = waiting = mine = 0; reportsStatus = status; reportsAt = 0; return true;
                }
                if (json.getAsJsonArray("rows").size() > 20) return false;
                List<Report> next = rows(json);
                int nextTotal = Math.max(0, json.get("total").getAsInt());
                int nextWaiting = Math.max(0, json.get("waiting").getAsInt()), nextMine = Math.max(0, json.get("mine").getAsInt());
                int nextPage = Math.max(0, json.get("page").getAsInt()), nextPages = Math.max(1, json.get("pages").getAsInt());
                int nextSort = Math.clamp(json.get("sort").getAsInt(), 0, 2), nextFilter = Math.clamp(json.get("filter").getAsInt(), 0, 2);
                reports = List.copyOf(next); total = nextTotal; waiting = nextWaiting; mine = nextMine;
                page = nextPage; pages = nextPages; sort = nextSort; filter = nextFilter;
                serverTime = json.has("serverTime") ? json.get("serverTime").getAsLong() : System.currentTimeMillis();
                reportsStatus = status; reportsAt = System.nanoTime();
            }
            return true;
        } catch (RuntimeException ignored) { return false; }
    }
    /** The queue rows of an answer; empty when it carries none. */
    static List<Report> rows(JsonObject json) {
        List<Report> rows = new ArrayList<>();
        if (!json.has("rows")) return rows;
        for (JsonElement entry : json.getAsJsonArray("rows")) {
            JsonObject r = entry.getAsJsonObject();
            String name = r.get("name").getAsString();
            if (!StaffRuntime.validPlayer(name)) continue;
            String id = UUID.fromString(r.get("id").getAsString()).toString();
            String owner = r.get("owner").getAsString();
            if (!owner.isEmpty()) owner = UUID.fromString(owner).toString();
            rows.add(new Report(id, name, Math.max(1, r.get("count").getAsInt()), r.get("lastId").getAsLong(),
                    r.get("lastAt").getAsLong(), clean(r.get("reason").getAsString(), 160), owner, clean(r.get("ownerName").getAsString(), 16)));
        }
        return rows;
    }
    private static String clean(String text, int max) { return text.replaceAll("[\\p{Cntrl}§]", " ").substring(0, Math.min(max, text.length())); }
}
