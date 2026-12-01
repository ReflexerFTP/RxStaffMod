package dev.makcimtecak.rxgui.client;

import dev.makcimtecak.rxgui.client.feature.*;
import net.glintwein.ui.data.BorderRadius;
import net.glintwein.ui.render.command.Context;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Server-side team data from RxTeam: who is online (with or without the mod) and the shared tops. */
final class StaffTeamPane {
    private static final float X = RxStyle.X, W = RxStyle.W;
    private static final String[] KINDS = {"bans", "mutes", "checks", "reports", "online"};
    private static final String[] PERIODS = {"day", "week", "month", "all"};
    private record Hit(float x, float y, float w, float h, Runnable action) { }
    private final List<Hit> hits = new ArrayList<>();
    private Context ctx;
    private float mx, my;
    private enum Tab { ONLINE, TOPS, ADMIN }
    private Tab tab = Tab.ONLINE;
    private String member = "";
    private int memberPeriod = 1;
    private long infoAt;
    private int kind, period = 1, offset, maximum;
    private String query = "";
    private boolean focused;

    void reset() { hits.clear(); offset = 0; query = ""; focused = false; member = ""; }
    boolean back() { if (member.isEmpty()) return false; member = ""; return true; }

    void draw(Context ctx, float mx, float my) {
        this.ctx = ctx; this.mx = mx; this.my = my; hits.clear();
        boolean canTeam = StaffTeam.permitted("team"), canTops = StaffTeam.permitted("tops"), admin = StaffTeam.permitted("admin");
        if (tab == Tab.ONLINE && !canTeam) tab = canTops ? Tab.TOPS : Tab.ADMIN;
        if (tab == Tab.TOPS && !canTops) tab = Tab.ONLINE;
        if (tab == Tab.ADMIN && !admin) tab = Tab.ONLINE;
        if (!member.isEmpty() && admin) { drawMember(); return; }
        RxStyle.heading(ctx, tr("Команда", "Team"), tr("Персонал онлайн, версии мода, топы и управление RxTeam.", "Online staff, mod versions, tops and RxTeam management."));
        float tabX = X;
        if (canTeam) { tabButton(tabX, tr("Онлайн", "Online"), Tab.ONLINE); tabX += 128; }
        if (canTops) { tabButton(tabX, tr("Топы", "Tops"), Tab.TOPS); tabX += 128; }
        if (admin) tabButton(tabX, tr("Управление", "Manage"), Tab.ADMIN);
        switch (tab) { case ONLINE -> drawOnline(); case TOPS -> drawTops(); case ADMIN -> drawAdmin(); }
    }

    private void tabButton(float x, String label, Tab value) {
        button(x, 144, 120, 30, label, tab == value, () -> { tab = value; offset = 0; focused = false; });
    }

    /** Admin view of one staff member: the same numbers as /rxteam stats <player>, without typing. */
    private void drawMember() {
        String periodId = PERIODS[memberPeriod];
        StaffTeam.wantMemberStats(member, periodId);
        RxStyle.heading(ctx, tr("Статистика: ", "Statistics: ") + member, tr("Данные сервера RxTeam по выбранному сотруднику.", "RxTeam server data for this staff member."));
        button(X, 144, 110, 30, tr("< Назад", "< Back"), false, () -> member = "");
        String[] labels = {tr("Сутки", "Day"), tr("Неделя", "Week"), tr("Месяц", "Month"), tr("Всё", "All")};
        float px = X + W - 4 * 84 + 6;
        for (int i = 0; i < labels.length; i++) {
            int value = i;
            button(px, 144, 78, 30, labels[i], memberPeriod == i, () -> { memberPeriod = value; StaffTeam.invalidate("stats"); });
            px += 84;
        }
        StaffTeam.Stats s = StaffTeam.memberStats();
        boolean ready = s != null && s.player().equalsIgnoreCase(member) && s.period().equals(periodId);
        String dash = "—";
        RxStyle.metric(ctx, X, 188, 256, 100, tr("Баны", "Bans"), ready ? String.valueOf(s.bans()) : dash, "moder", ready ? tr("из них IP: ", "IP bans: ") + s.ipbans() : "");
        RxStyle.metric(ctx, X + 270, 188, 256, 100, tr("Муты", "Mutes"), ready ? String.valueOf(s.mutes()) : dash, "chat",
                ready ? tr("предупр.: ", "warnings: ") + s.warns() + tr(" · кики: ", " · kicks: ") + s.kicks() : "");
        RxStyle.metric(ctx, X + 540, 188, 256, 100, tr("Проверки", "Checks"), ready ? String.valueOf(s.checks()) : dash, "check",
                ready ? tr("с наказанием: ", "with punishment: ") + s.checksPunished() : "");
        RxStyle.metric(ctx, X, 302, 256, 100, tr("Жалобы разобраны", "Reports resolved"), ready ? String.valueOf(s.reports()) : dash, "reports",
                ready ? tr("игроков: ", "players: ") + s.resolved() : "");
        RxStyle.metric(ctx, X + 270, 302, 256, 100, tr("Время в сети", "Time online"), ready ? StaffReports.compact(s.onlineMillis()) : dash, "clock", "");
        RxStyle.metric(ctx, X + 540, 302, 256, 100, tr("Всего наказаний", "Total punishments"),
                ready ? String.valueOf(s.bans() + s.mutes() + s.warns() + s.kicks()) : dash, "chart", "");
        String name = member;
        button(X, 420, 220, 36, tr("Скопировать ник", "Copy name"), false, () -> MinecraftClient.getInstance().keyboard.setClipboard(name));
        RxText.line(ctx, ready ? tr("Обновлено ", "Updated ") + StaffReports.date(s.receivedAt()).substring(11) : tr("Загрузка...", "Loading..."),
                X, RxStyle.FOOTER_Y + 6, W, RxStyle.CAPTION, RxStyle.SUBTLE, false);
    }

    /** Everything /rxteam reload and /rxteam import do, as buttons. */
    private void drawAdmin() {
        if (System.currentTimeMillis() - infoAt > 10_000) { infoAt = System.currentTimeMillis(); StaffTeam.requestInfo(); }
        StaffTeam.ServerInfo info = StaffTeam.serverInfo();
        RxStyle.surface(ctx, X, 188, 390, 230);
        RxStyle.section(ctx, tr("Сервер", "Server"), X + 18, 204, 300);
        status(X + 18, 228, "LiteBans", info == null ? null : info.liteBans(), tr("учёт банов и мутов", "ban and mute tracking"));
        status(X + 18, 266, "RxChecker 1.3+", info == null ? null : info.checker(), tr("учёт проверок", "check tracking"));
        status(X + 18, 304, "RxReport 1.3+", info == null ? null : info.reports(), tr("учёт жалоб", "report tracking"));
        RxStyle.divider(ctx, X + 18, 344, 354);
        RxText.line(ctx, "RxTeam " + (info == null ? "..." : info.version()), X + 18, 356, 170, RxStyle.BODY, RxStyle.TEXT, true);
        RxText.line(ctx, tr("мин. версия мода: ", "min. mod version: ") + (info == null ? "..." : info.minimumVersion()), X + 18, 380, 354, RxStyle.SMALL, RxStyle.MUTED, false);
        RxStyle.button(ctx, X + 230, 352, 142, 30, tr("Перезагрузить", "Reload"), RxStyle.Tone.NORMAL, inside(X + 230, 352, 142, 30), true);
        hits.add(new Hit(X + 230, 352, 142, 30, () -> { StaffTeam.reloadServerConfig(); infoAt = 0; }));

        RxStyle.surface(ctx, X + 406, 188, 390, 230);
        RxStyle.section(ctx, tr("Импорт истории LiteBans", "Import LiteBans history"), X + 424, 204, 340);
        RxText.paragraph(ctx, tr("Переносит старые баны и муты в статистику и топы. Повторный импорт не создаёт дублей.",
                "Copies older bans and mutes into statistics and tops. Running it again never duplicates."), X + 424, 228, 354, RxStyle.SMALL, RxStyle.MUTED, false, 3);
        boolean can = info == null || info.liteBans();
        int[] days = {7, 30, 90, 365};
        String[] labels = {tr("7 дней", "7 days"), tr("30 дней", "30 days"), tr("90 дней", "90 days"), tr("Год", "Year")};
        for (int i = 0; i < days.length; i++) {
            float bx = X + 424 + (i % 2) * 180, by = 300 + (i / 2) * 44;
            int value = days[i];
            boolean busy = StaffTeam.waiting("admin.import");
            RxStyle.button(ctx, bx, by, 172, 36, labels[i], RxStyle.Tone.NORMAL, inside(bx, by, 172, 36), can && !busy);
            if (can && !busy) hits.add(new Hit(bx, by, 172, 36, () -> StaffTeam.importHistory(value)));
        }

        StaffTeam.Team team = StaffTeam.team();
        StaffTeam.wantTeam();
        RxStyle.raised(ctx, X, 432, W, 150);
        RxStyle.iconTile(ctx, "plug", X + 18, 450, 38, RxStyle.accent());
        RxText.line(ctx, tr("Мод у персонала", "Mod among staff"), X + 70, 452, 300, RxStyle.TITLE, RxStyle.TEXT, true);
        String summary = team == null ? tr("Загрузка...", "Loading...")
                : tr("Онлайн: ", "Online: ") + team.members().size() + tr("   с модом: ", "   with mod: ") + team.withMod() + tr("   без мода: ", "   without: ") + team.withoutMod();
        RxText.line(ctx, summary, X + 70, 478, W - 90, RxStyle.BODY, RxStyle.MUTED, false);
        if (team != null) {
            float bx = X + 18;
            for (StaffTeam.Member m : team.members()) {
                if (m.mod() && !m.outdated()) continue;
                int color = m.mod() ? RxStyle.WARNING : m.pending() ? RxStyle.SUBTLE : RxStyle.DANGER;
                String text = m.name() + (m.mod() ? tr(" · устарел", " · outdated") : m.pending() ? " · ..." : tr(" · без мода", " · no mod"));
                float w = RxText.width(text, RxStyle.CAPTION) + 16;
                if (bx + w > X + W - 18) break;
                RxStyle.badge(ctx, text, bx, 516, 0, color);
                bx += w + 8;
            }
            if (bx == X + 18) RxText.line(ctx, tr("У всех онлайн актуальная версия мода.", "Everyone online runs an up-to-date mod."), X + 18, 518, W - 36, RxStyle.SMALL, RxStyle.SUCCESS, false);
        }
        String status = StaffTeam.adminStatus();
        if (!status.isEmpty()) RxStyle.status(ctx, status, RxStyle.accent());
    }

    private void status(float x, float y, String name, Boolean ok, String hint) {
        int color = ok == null ? RxStyle.SUBTLE : ok ? RxStyle.SUCCESS : RxStyle.DANGER;
        ctx.drawRect(x, y + 5, 8, 8, new BorderRadius(4), color);
        RxText.line(ctx, name, x + 18, y, 160, RxStyle.BODY, RxStyle.TEXT, true);
        RxText.line(ctx, ok == null ? "..." : (ok ? tr("подключён", "connected") : tr("нет", "missing")) + " · " + hint, x + 160, y + 1, 200, RxStyle.SMALL, RxStyle.MUTED, false);
    }

    private void drawOnline() {
        StaffTeam.wantTeam();
        input(X + W - 260, 144, 260, 30);
        StaffTeam.Team team = StaffTeam.team();
        int total = team == null ? 0 : team.members().size();
        RxStyle.metric(ctx, X, 186, 256, 86, tr("В сети", "Online"), team == null ? "—" : String.valueOf(total), "team", null);
        RxStyle.metric(ctx, X + 270, 186, 256, 86, tr("С модом RxStaff", "With RxStaff"), team == null ? "—" : String.valueOf(team.withMod()), "plug", null);
        RxStyle.metric(ctx, X + 540, 186, 256, 86, tr("Без мода", "Without the mod"), team == null ? "—" : String.valueOf(team.withoutMod()), "warning", null);
        RxStyle.surface(ctx, X, 286, W, 304);
        if (team == null) {
            RxStyle.empty(ctx, X, 286, W, 304, "refresh", tr("Загружаем команду", "Loading the team"), tr("Запрос отправлен на сервер RxTeam.", "Waiting for the RxTeam server."));
            return;
        }
        String needle = query.strip().toLowerCase(Locale.ROOT);
        List<StaffTeam.Member> rows = team.members().stream().filter(m -> needle.isEmpty() || m.name().toLowerCase(Locale.ROOT).contains(needle)
                || m.rank().toLowerCase(Locale.ROOT).contains(needle)).toList();
        if (rows.isEmpty()) {
            RxStyle.empty(ctx, X, 286, W, 304, "search", tr("Никого не найдено", "Nobody found"), tr("Измените поиск или дождитесь входа персонала.", "Change the search or wait for staff to join."));
            return;
        }
        maximum = Math.max(0, rows.size() - 6); offset = Math.clamp(offset, 0, maximum);
        long now = System.currentTimeMillis();
        for (int i = 0; i < 6 && offset + i < rows.size(); i++) {
            StaffTeam.Member m = rows.get(offset + i);
            float y = 293 + i * 49;
            boolean hover = inside(X + 6, y, W - 12, 45);
            float t = RxStyle.ease(X + 6, y, W - 12, hover ? 1 : 0);
            if (t > .01f) ctx.drawRect(X + 6, y, W - 12, 45, new BorderRadius(8), RxStyle.ink(Math.round(9 * t)));
            if (i > 0) RxStyle.divider(ctx, X + 18, y - 2, W - 36);
            int state = m.mod() ? RxStyle.SUCCESS : m.pending() ? RxStyle.WARNING : RxStyle.DANGER;
            ctx.drawRect(X + 26, y + 19, 8, 8, new BorderRadius(4), state);
            RxText.line(ctx, m.name(), X + 48, y + 7, 190, RxStyle.LABEL, RxStyle.TEXT, true);
            // Staff rank first, then the donation group if there is one: "Ст.Модер, Элита".
            String rank = (m.rank().isEmpty() ? tr("Персонал", "Staff") : m.rank()) + (m.donate().isEmpty() || m.donate().equals(m.rank()) ? "" : ", " + m.donate());
            RxText.line(ctx, rank, X + 48, y + 27, 190, RxStyle.CAPTION, RxStyle.SUBTLE, false);
            // Fixed columns so badges, time and version never run into each other.
            String version = m.mod() ? "RxStaff " + m.version().replace("+mc1.21.4", "") : m.pending() ? tr("проверка...", "checking...") : tr("без мода", "no mod");
            float vw = 120, vx = X + W - 20 - vw;
            RxStyle.badge(ctx, version, vx, y + 13, vw, m.mod() ? (m.outdated() ? RxStyle.WARNING : RxStyle.SUCCESS) : state);
            float timeX = vx - 110;
            RxText.line(ctx, StaffReports.compact(Math.max(0, now - m.since())), timeX, y + 16, 96, RxStyle.SMALL, RxStyle.MUTED, false);
            float bx = X + 250, limit = timeX - 16;
            if (m.afk() && bx + 46 < limit) bx += RxStyle.badge(ctx, "AFK", bx, y + 13, 0, RxStyle.WARNING) + 8;
            if (!m.checking().isEmpty()) {
                String text = tr("Проверяет ", "Checking ") + m.checking();
                float bw = Math.min(RxText.width(text, RxStyle.CAPTION) + 16, limit - bx);
                if (bw > 60) RxStyle.badge(ctx, text, bx, y + 13, bw, RxStyle.TEXT);
            }
            String name = m.name();
            if (StaffTeam.permitted("admin")) hits.add(new Hit(X + 6, y, W - 12, 45, () -> { member = name; memberPeriod = 1; }));
        }
        RxStyle.scrollbar(ctx, X + W + 6, 293, 290, offset, maximum);
        RxText.line(ctx, (StaffTeam.permitted("admin") ? tr("Нажмите на строку — статистика сотрудника. ", "Click a row for that member's statistics. ") : tr("Нажмите на строку — карточка игрока. ", "Click a row to open the profile. ")) + tr("Обновляется каждые 3 с.", "Refreshes every 3 s."), X, 604, W, RxStyle.CAPTION, RxStyle.SUBTLE, false);
    }

    private void drawTops() {
        String kindId = KINDS[kind], periodId = PERIODS[period];
        StaffTeam.wantTops(kindId, periodId);
        String[] kinds = {tr("Баны", "Bans"), tr("Муты", "Mutes"), tr("Проверки", "Checks"), tr("Жалобы", "Reports"), tr("Онлайн", "Online")};
        float x = X;
        for (int i = 0; i < kinds.length; i++) {
            int value = i;
            button(x, 186, 86, 30, kinds[i], kind == i, () -> { kind = value; StaffTeam.invalidate("tops"); });
            x += 92;
        }
        String[] periods = {tr("Сутки", "Day"), tr("Неделя", "Week"), tr("Месяц", "Month"), tr("Всё", "All")};
        x = X + W - 4 * 84 + 6;
        for (int i = 0; i < periods.length; i++) {
            int value = i;
            button(x, 186, 78, 30, periods[i], period == i, () -> { period = value; StaffTeam.invalidate("tops"); });
            x += 84;
        }
        RxStyle.surface(ctx, X, 230, 520, 360);
        StaffTeam.Top top = StaffTeam.top();
        boolean current = top != null && top.kind().equals(kindId) && top.period().equals(periodId);
        if (!current) {
            RxStyle.empty(ctx, X, 230, 520, 360, "refresh", tr("Загружаем топ", "Loading the top"), tr("Данные считаются на сервере.", "The server is counting."));
        } else if (top.rows().isEmpty()) {
            RxStyle.empty(ctx, X, 230, 520, 360, "trophy", tr("Пока пусто", "Nothing yet"), tr("За этот период нет записей.", "No records for this period."));
        } else {
            String me = StaffStatisticsRuntime.moderatorName();
            for (int i = 0; i < top.rows().size(); i++) {
                StaffTeam.TopRow row = top.rows().get(i);
                float y = 240 + i * 34.5f;
                boolean mine = row.name().equalsIgnoreCase(me);
                if (mine) ctx.drawRect(X + 6, y, 508, 32, new BorderRadius(7), RxStyle.alpha(RxStyle.accent(), 34));
                int medal = row.rank() == 1 ? 0xFFF2C46B : row.rank() == 2 ? 0xFFC9D1DC : row.rank() == 3 ? 0xFFD99A6C : RxStyle.SUBTLE;
                ctx.drawRect(X + 18, y + 6, 22, 20, new BorderRadius(6), RxStyle.alpha(medal, row.rank() <= 3 ? 60 : 22));
                String rank = String.valueOf(row.rank());
                RxText.line(ctx, rank, X + 29 - RxText.width(rank, RxStyle.SMALL) / 2, y + 9, 20, RxStyle.SMALL, row.rank() <= 3 ? medal : RxStyle.MUTED, true);
                RxText.line(ctx, row.name(), X + 54, y + 8, 280, RxStyle.BODY + 1, RxStyle.TEXT, mine || row.rank() <= 3);
                String value = format(kindId, row.value());
                RxText.line(ctx, value, X + 500 - RxText.width(value, RxStyle.BODY + 1), y + 8, 160, RxStyle.BODY + 1, row.rank() <= 3 ? medal : RxStyle.MUTED, true);
            }
        }
        RxStyle.raised(ctx, X + 536, 230, 260, 360);
        RxStyle.iconTile(ctx, "trophy", X + 556, 250, 40, RxStyle.accent());
        RxStyle.section(ctx, tr("Ваше место", "Your place"), X + 556, 310, 220);
        String place = !current ? "—" : top.myRank() == 0 ? tr("нет", "none") : "#" + top.myRank();
        RxText.line(ctx, place, X + 556, 330, 220, 40, RxStyle.TEXT, true);
        RxText.line(ctx, current ? format(kindId, top.myValue()) : "", X + 556, 392, 220, RxStyle.TITLE, RxStyle.accent(), true);
        if (current) RxText.line(ctx, tr("Участников: ", "Ranked: ") + top.total(), X + 556, 424, 220, RxStyle.SMALL, RxStyle.MUTED, false);
        RxText.paragraph(ctx, tr("Счёт ведёт сервер: баны и муты — из LiteBans, проверки — RxChecker, жалобы — RxReport.",
                "Counted by the server: bans and mutes from LiteBans, checks from RxChecker, reports from RxReport."), X + 556, 470, 220, RxStyle.CAPTION + .5f, RxStyle.SUBTLE, false, 5);
    }

    private static String format(String kind, long value) {
        return kind.equals("online") ? StaffReports.compact(value) : String.valueOf(value);
    }

    private void input(float x, float y, float w, float h) {
        RxStyle.input(ctx, x, y, w, h, query, tr("Поиск по нику или рангу", "Search name or rank"), focused);
        hits.add(new Hit(x, y, w, h, () -> focused = true));
    }

    private void button(float x, float y, float w, float h, String label, boolean active, Runnable action) {
        RxStyle.button(ctx, x, y, w, h, label, active, inside(x, y, w, h));
        hits.add(new Hit(x, y, w, h, action));
    }

    boolean click(float x, float y) {
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (x >= h.x && x < h.x + h.w && y >= h.y && y < h.y + h.h) { h.action.run(); StaffRuntime.sound(); return true; }
        }
        focused = false;
        return false;
    }

    boolean scroll(float x, float y, double amount) {
        if (tab != Tab.ONLINE || !member.isEmpty() || x < X || x > X + W + 10 || y < 286 || y > 590) return false;
        offset = Math.clamp(offset + (amount > 0 ? -1 : 1), 0, maximum);
        return true;
    }

    boolean key(int key, int modifiers) {
        if (key == GLFW.GLFW_KEY_ESCAPE && !focused && back()) return true;
        if (key == GLFW.GLFW_KEY_F && (modifiers & GLFW.GLFW_MOD_CONTROL) != 0 && tab == Tab.ONLINE) { focused = true; return true; }
        if (!focused) return false;
        if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_ENTER) { focused = false; return true; }
        if (key == GLFW.GLFW_KEY_BACKSPACE && !query.isEmpty()) { query = query.substring(0, query.length() - 1); offset = 0; }
        return true;
    }

    boolean character(char c) {
        if (!focused) return false;
        if (query.length() < 24 && (c >= 32 && c <= 126 || c >= 1024 && c <= 1119)) { query += c; offset = 0; }
        return true;
    }

    private boolean inside(float x, float y, float w, float h) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    private static String tr(String ru, String en) { return StaffConfig.get().text(ru, en); }
}
