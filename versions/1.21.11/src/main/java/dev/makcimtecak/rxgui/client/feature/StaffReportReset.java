package dev.makcimtecak.rxgui.client.feature;

import java.util.*;

/**
 * Clears a player's reports once their check is over. Takes the same steps a moderator takes by hand in the queue:
 * find the player, claim the reports if nobody has them, mark them as resolved. Reports another moderator works on
 * are left alone. Only decides the next request; StaffLive sends it and passes the answer back.
 */
public final class StaffReportReset {
    /** One request to RxReport; {@code report} is null for a plain queue page. */
    record Request(String action, StaffLiveData.Report report, int page) { }
    private static final class Job {
        final String player;
        int tries;
        Request next = new Request("snapshot", null, 0);
        Job(String player) { this.player = player; }
    }
    private static final int MAX_PAGES = 25, MAX_TRIES = 4;
    private static final Deque<Job> JOBS = new ArrayDeque<>();

    private StaffReportReset() { }

    public static void request(String player) {
        if (StaffRuntime.validPlayer(player) && JOBS.stream().noneMatch(job -> job.player.equalsIgnoreCase(player))) JOBS.add(new Job(player));
    }
    public static boolean idle() { return JOBS.isEmpty(); }
    static void clear() { JOBS.clear(); }
    static Request next() { return JOBS.isEmpty() ? null : JOBS.peek().next; }

    /** No usable answer: look the player up again, and give up after a few attempts. */
    static void failed() {
        Job job = JOBS.peek();
        if (job == null) return;
        if (++job.tries < MAX_TRIES) { job.next = new Request("snapshot", null, 0); return; }
        finish(text("Не удалось сбросить жалобы на ", "Could not clear the reports on ") + job.player
                + text(". Отметь их разобранными в очереди.", ". Resolve them in the queue."));
    }

    static void answer(String status, List<StaffLiveData.Report> rows, int pages) {
        Job job = JOBS.peek();
        if (job == null) return;
        // Without the RxReport permission there is nothing this moderator could clear.
        if (status.equals("denied")) { finish(""); return; }
        if (status.equals("error") || status.equals("invalid")) { failed(); return; }
        Request sent = job.next;
        StaffLiveData.Report row = rows.stream().filter(r -> sent.report() == null ? r.name().equalsIgnoreCase(job.player) : r.id().equals(sent.report().id()))
                .findFirst().orElse(null);
        switch (sent.action()) {
            case "snapshot" -> {
                if (row != null) handle(job, row, sent.page());
                else if (sent.page() + 1 < Math.min(pages, MAX_PAGES)) job.next = new Request("snapshot", null, sent.page() + 1);
                else finish("");
            }
            case "claim" -> { if (row == null || row.owner().isEmpty()) failed(); else handle(job, row, sent.page()); }
            default -> {
                // A row with a newer report means the old ones are resolved and someone has just complained again.
                boolean gone = row == null || row.lastId() > sent.report().lastId();
                if (gone && (status.equals("ok") || status.equals("missing"))) finish(text("Жалобы на ", "Reports on ") + job.player + text(" сброшены: ", " cleared: ") + sent.report().count());
                else failed();
            }
        }
    }

    private static void handle(Job job, StaffLiveData.Report row, int page) {
        String me = StaffStatisticsRuntime.moderatorId();
        if (row.owner().isEmpty()) job.next = new Request("claim", row, page);
        else if (row.owner().equals(me)) job.next = new Request("resolve", row, page);
        else finish(text("Жалобы на ", "Reports on ") + job.player + text(" не сброшены, они в работе у ", " were kept, they are assigned to ") + row.ownerName());
    }

    private static void finish(String notice) {
        JOBS.poll();
        if (!notice.isEmpty()) StaffRuntime.notice(notice);
    }
    private static String text(String ru, String en) { return StaffConfig.get().text(ru, en); }
}
