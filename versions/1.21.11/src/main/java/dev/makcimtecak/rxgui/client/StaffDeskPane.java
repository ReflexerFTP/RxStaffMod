package dev.makcimtecak.rxgui.client;

import dev.makcimtecak.rxgui.client.feature.*;
import net.glintwein.ui.render.command.Context;
import java.util.*;

/** Work shifts and the on-screen moderator report for today, 7 days or one shift. */
final class StaffDeskPane {
    private enum Page { SHIFTS, REPORT }
    private record Hit(float x, float y, float w, float h, Runnable action) { }
    private static final float X = RxStyle.X, W = RxStyle.W;
    private final List<Hit> hits = new ArrayList<>();
    private Context ctx;
    private float mx, my;
    private int accent, offset, maximum, period;
    private String status = "";
    private Page page = Page.SHIFTS;
    private StaffJournal.Shift selectedShift;
    private String reportCache = "", reportKey = "";
    private long reportFrom, reportTo;
    void reset() { page = Page.SHIFTS; hits.clear(); offset = maximum = 0; status = ""; }
    void report(StaffJournal.Shift shift) { selectedShift = shift; period = shift == null ? 0 : 2; page = Page.REPORT; reportKey = ""; offset = 0; }
    private String owner() { return StaffStatisticsRuntime.moderatorId(); }
    private String server() { return StaffStatisticsRuntime.server(); }
    private StaffJournal journal() { return StaffJournal.get(); }
    void draw(Context ctx, float mx, float my) {
        this.ctx = ctx; this.mx = mx; this.my = my; hits.clear();
        accent = RxStyle.accent();
        if (page == Page.REPORT) report(); else shifts();
        RxStyle.status(ctx, status, accent);
    }
    private void header(String title, String subtitle) { RxStyle.heading(ctx,title,subtitle); }
    private void shifts() {
        header(tr("Рабочие смены", "Work shifts"), tr("При выходе с сервера смена завершается автоматически.", "Disconnecting automatically ends the shift."));
        var active = journal().activeShift(owner());
        RxStyle.tinted(ctx,X,154,W,170,accent);
        RxStyle.badge(ctx,active==null?tr("ГОТОВ К СМЕНЕ","READY FOR A SHIFT"):tr("СМЕНА ИДЁТ","SHIFT IN PROGRESS"),X+22,175,0,active==null?RxStyle.MUTED:RxStyle.SUCCESS);
        text(active==null?"00:00":StaffReports.duration(active.duration(System.currentTimeMillis())),X+22,219,484,36,RxStyle.TEXT,true);
        if (active != null) {
            var actions = StaffStatistics.get().entries(owner(), "").stream().filter(e -> e.confirmed() && e.createdAt() >= active.started()).toList();
            long checkCount = journal().checks(owner()).stream().filter(c -> c.started() >= active.started()).count();
            text(tr("Баны: ", "Bans: ") + actions.stream().filter(e -> e.kind() == StaffPunishment.Kind.BAN).count()
                    + tr("  Муты: ", "  Mutes: ") + actions.stream().filter(e -> e.kind() == StaffPunishment.Kind.MUTE).count() + tr("  Проверки: ", "  Checks: ") + checkCount,
                    X + 22, 285, 500, 12, RxStyle.MUTED, false);
        }
        else text(tr("Начни смену, чтобы учитывать время работы.","Start a shift to track your working time."),X+22,285,500,12,RxStyle.MUTED,false);
        RxIcon.draw(ctx,"clock",X+670,179,46,accent);
        button(X + 553, 265, 223, 39, active == null ? tr("Начать смену", "Start shift") : tr("Завершить смену", "End shift"), true, () -> {
            if (active == null) {
                if (!StaffRuntime.allowed()) { status = tr("Подключись к InfinityBox.", "Connect to InfinityBox."); return; }
                journal().startShift(owner(), StaffStatisticsRuntime.moderatorName(), server());
            } else journal().stopShift(owner(), "manual");
        });
        button(X, 343, 249, 35, tr("Отчёт за сегодня", "Today's report"), false, () -> report(null));
        button(X + 261, 343, 249, 35, tr("Отчёт за 7 дней", "7-day report"), false, () -> { report(null); period = 1; });
        text(tr("ИСТОРИЯ СМЕН","SHIFT HISTORY"),X,403,W,10,RxStyle.MUTED,true);
        var rows = journal().shifts(owner()); maximum = Math.max(0, rows.size() - 3); offset = Math.clamp(offset, 0, maximum);
        for (int i = 0; i < 3 && offset + i < rows.size(); i++) {
            var shift = rows.get(i + offset); float y = 428 + i * 57;
            box(X,y,W,49);
            RxIcon.draw(ctx,"clock",X+16,y+14,21,accent);
            text(StaffReports.date(shift.started()),X+52,y+17,268,12,RxStyle.TEXT,true);
            text(StaffReports.duration(shift.duration(System.currentTimeMillis())),X+327,y+17,198,12,RxStyle.MUTED,false);
            RxStyle.badge(ctx,shift.ended()==0?tr("Идёт","Active"):tr("Завершена","Ended"),X+W-120,y+13,96,shift.ended()==0?RxStyle.SUCCESS:RxStyle.MUTED);
            RxIcon.draw(ctx,"arrow",X+761,y+17,16,accent);
            hits.add(new Hit(X,y,W,49,()->report(shift)));
        }
        if (rows.isEmpty()) text(tr("Здесь появятся смены. Нажми смену, чтобы открыть её отчёт.", "Shifts will appear here. Click a shift to view its report."), X, 447, W, 13, RxStyle.MUTED, false);
    }
    private void report() {
        header(tr("Отчёт модератора", "Moderator report"), StaffStatisticsRuntime.moderatorName());
        String[] periods = {tr("Сегодня", "Today"), tr("7 дней", "7 days"), tr("Смена", "Shift")};
        for (int i = 0; i < 3; i++) { int value = i; button(X + i * 134, 145, 124, 32, periods[i], period == i, () -> {
            if (value == 2 && selectedShift == null) selectedShift = journal().shifts(owner()).stream().findFirst().orElse(null);
            if (value == 2 && selectedShift == null) { status = tr("Сначала начни смену.", "Start a shift first."); return; }
            period = value; offset = 0; reportKey = "";
        }); }
        String key = owner() + "|" + period + "|" + en() + "|" + (selectedShift == null ? "" : selectedShift.id());
        if (!key.equals(reportKey)) {
            long now = System.currentTimeMillis();
            reportFrom = period == 2 && selectedShift != null ? selectedShift.started() : StaffReports.dayStart(now, period == 1 ? 7 : 1);
            reportTo = period == 2 && selectedShift != null && selectedShift.ended() != 0 ? selectedShift.ended() : now + 1;
            reportCache = StaffReports.build(owner(), StaffStatisticsRuntime.moderatorName(), reportFrom, reportTo, en(), journal(), StaffStatistics.get()); reportKey = key;
        }
        button(X + W - 361, 145, 167, 32, tr("Обновить", "Refresh"), false, () -> reportKey = "");
        button(X + W - 182, 145, 182, 32, tr("< Смены", "< Shifts"), false, () -> { page = Page.SHIFTS; offset = 0; });
        document(reportCache, 192, 404);
    }
    private void document(String value, float y, float h) {
        box(X, y, W, h); List<String> lines = RxText.wrap(value, W - 34, 13); float step = RxText.size(13) + 6;
        int visible = Math.max(1, (int) ((h - 25) / step)); maximum = Math.max(0, lines.size() - visible); offset = Math.clamp(offset, 0, maximum);
        for (int i = 0; i < visible && offset + i < lines.size(); i++) text(lines.get(offset + i), X + 16, y + 13 + i * step, W - 34, 13, RxStyle.TEXT, false);
        RxStyle.scrollbar(ctx, X + W + 6, y + 8, h - 16, offset, maximum);
    }
    private void box(float x, float y, float w, float h) { RxStyle.surface(ctx,x,y,w,h); }
    private void button(float x, float y, float w, float h, String title, boolean active, Runnable action) {
        RxStyle.button(ctx,x,y,w,h,title,active,inside(mx,my,x,y,w,h));
        hits.add(new Hit(x, y, w, h, action));
    }
    boolean click(float x, float y) {
        for (int i = hits.size() - 1; i >= 0; i--) { Hit h = hits.get(i); if (inside(x, y, h.x, h.y, h.w, h.h)) { h.action.run(); StaffRuntime.sound(); return true; } }
        return false;
    }
    boolean scroll(float x, float y, double amount) { if (x < X || y < 190 || y > 610) return false; offset = Math.clamp(offset + (amount > 0 ? -2 : amount < 0 ? 2 : 0), 0, maximum); return true; }
    private void text(String value, float x, float y, float w, float size, int color, boolean bold) { RxText.line(ctx, value, x, y, w, size, color, bold); }
    private boolean en() { return false; }
    private String tr(String ru, String en) { return ru; }
    private static boolean inside(float x, float y, float left, float top, float w, float h) { return x >= left && x < left + w && y >= top && y < top + h; }
}
