package dev.makcimtecak.rxgui.client;

import dev.makcimtecak.rxgui.client.feature.*;
import net.glintwein.ui.data.BorderRadius;
import net.glintwein.ui.render.command.Context;
import net.glintwein.ui.render.command.DrawRectBuilder;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Local moderator journal; opening or inspecting it never sends a command. */
final class StaffStatisticsPane {
    private static final float X = RxStyle.X, W = RxStyle.W;
    private static final String[] PERIODS = {"day", "week", "month", "all"};
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss").withZone(ZoneId.systemDefault());
    private final List<Hit> hits = new ArrayList<>();
    private Context ctx;
    private float mx, my;
    private int accent, filter, offset, maximum;
    private boolean focused;
    private boolean allServers = true, localView;
    private int period = 1;
    private String query = "", selectedId;

    void reset() { hits.clear(); selectedId = null; focused = false; offset = 0; query = ""; filter = 0; }
    void draw(Context ctx, float mx, float my) {
        this.ctx = ctx; this.mx = mx; this.my = my;
        accent = StaffTheme.fromId(StaffConfig.get().theme).accent(System.currentTimeMillis());
        hits.clear();
        String scope = allServers ? "" : StaffStatisticsRuntime.server();
        List<StaffPunishment> all = StaffStatistics.get().entries(StaffStatisticsRuntime.moderatorId(), scope);
        StaffPunishment selected = all.stream().filter(e -> e.id().equals(selectedId)).findFirst().orElse(null);
        if (selected != null) { details(selected); return; }
        boolean server = StaffTeam.permitted("stats");
        if (server && !localView) { drawServer(); return; }
        title(tr("Моя статистика", "My statistics"));
        if (server) button(X + W - 425, 72, 205, 27, tr("Серверная статистика", "Server statistics"), false, () -> { localView = false; offset = 0; });
        button(X + W - 205, 72, 205, 27, tr("Отчёты", "Reports"), false, () -> MinecraftClient.getInstance().setScreen(RxStaffScreen.reports(null)));
        text(tr("Модератор: ", "Moderator: ") + StaffStatisticsRuntime.moderatorName(), X, 110, W - 220, 13, RxStyle.MUTED, false);
        button(X + W - 205, 104, 205, 27, allServers ? tr("Все серверы", "All servers") : tr("Текущий сервер", "Current server"),
                allServers, () -> { allServers = !allServers; offset = 0; });
        StaffStatistics.Counts counts = StaffStatistics.get().counts(StaffStatisticsRuntime.moderatorId(), scope);
        metric(X, tr("Баны", "Bans"), counts.bans(),"shield");
        metric(X + 270, tr("Муты", "Mutes"), counts.mutes(),"chat");
        metric(X + 540, tr("Всего наказаний", "Total punishments"), counts.total(),"chart");
        String[] filters = {tr("Все записи", "All entries"), tr("Баны", "Bans"), tr("Муты", "Mutes"), tr("Без подтверждения", "Unconfirmed")};
        float cursor = X;
        for (int i = 0; i < filters.length; i++) {
            int value = i; float width = i == 3 ? 176 : i == 0 ? 120 : 76;
            button(cursor, 261, width, 33, filters[i], filter == i, () -> { filter = value; offset = 0; focused = false; });
            cursor += width + 7;
        }
        float inputX = X + 560, inputW = W - 560;
        RxStyle.input(ctx,inputX,261,inputW,33,query,tr("Ник / причина...","Player / reason..."),focused);
        hits.add(new Hit(inputX, 261, inputW, 33, () -> focused = true));
        String needle = query.strip().toLowerCase(Locale.ROOT);
        List<StaffPunishment> rows = all.stream().filter(e -> filter == 0 || filter == 1 && e.kind() == StaffPunishment.Kind.BAN
                        || filter == 2 && e.kind() == StaffPunishment.Kind.MUTE || filter == 3 && !e.confirmed())
                .filter(e -> needle.isEmpty() || (e.player() + " " + reason(e)).toLowerCase(Locale.ROOT).contains(needle)).toList();
        maximum = Math.max(0, rows.size() - 4); offset = Math.clamp(offset, 0, maximum);
        if (rows.isEmpty()) {
            RxStyle.surface(ctx, X, 312, W, 248);
            RxStyle.empty(ctx, X, 312, W, 248, "chart", tr("Пока нет записей", "No entries yet"),
                    tr("Твои новые баны и муты появятся здесь автоматически: игрок, причина, срок и время.",
                    "Your new bans and mutes will appear here automatically, with the player, reason, duration and time."));
        }
        for (int i = 0; i < 4 && offset + i < rows.size(); i++) {
            StaffPunishment entry = rows.get(offset + i);
            float y = 312 + i * 68;
            boolean hover = inside(mx, my, X, y, W, 60);
            RxStyle.hoverCard(ctx,X,y,W,60,hover,false);
            text(entry.player(), X + 3, y + 9, 325, 15, RxStyle.TEXT, true);
            text(DATE.format(Instant.ofEpochMilli(entry.createdAt())), X + 357, y + 12, 190, 10, RxStyle.MUTED, false);
            RxStyle.badge(ctx,entry.statusLabel(english()),X+W-180,y+10,160,statusColor(entry));
            text(entry.kindLabel(english())+" / "+reason(entry), X + 3, y + 36, W - 15, 11, RxStyle.MUTED, false);
            hits.add(new Hit(X, y, W, 60, () -> { selectedId = entry.id(); offset = 0; focused = false; hits.clear(); }));
        }
        text(tr("Подтверждены сервером: ", "Server confirmed: ") + counts.total()
                        + tr("   Ожидают: ", "   Pending: ") + counts.pending()
                        + tr("   Без подтверждения: ", "   Unconfirmed: ") + counts.unconfirmed()
                        + tr("   Отказы: ", "   Rejected: ") + counts.rejected(), X, 598, W, 11, RxStyle.MUTED, false);
        text(tr("История сохраняется. Нажми запись для подробностей.", "History is saved. Click an entry for details.")
                + "    " + rows.size(), X, 619, W, 10, RxStyle.MUTED, false);
        scrollbar(312, 264);
    }

    /** Shared numbers from RxTeam; the local journal stays one click away for notes and evidence. */
    private void drawServer() {
        String periodId = PERIODS[period];
        StaffTeam.wantStats(periodId);
        RxStyle.heading(ctx, tr("Моя статистика", "My statistics"), tr("Считает сервер: каждый бан, мут, проверка и закрытая жалоба.", "Counted by the server: every ban, mute, check and resolved report."));
        button(X, 144, 120, 30, tr("Сервер", "Server"), true, () -> { });
        button(X + 128, 144, 160, 30, tr("Локальный журнал", "Local journal"), false, () -> { localView = true; offset = 0; });
        String[] labels = {tr("Сутки", "Day"), tr("Неделя", "Week"), tr("Месяц", "Month"), tr("Всё", "All")};
        float px = X + W - 4 * 84 + 6;
        for (int i = 0; i < labels.length; i++) {
            int value = i;
            button(px, 144, 78, 30, labels[i], period == i, () -> { period = value; StaffTeam.invalidate("stats"); });
            px += 84;
        }
        StaffTeam.Stats s = StaffTeam.stats();
        boolean ready = s != null && s.period().equals(periodId);
        String dash = "—";
        RxStyle.metric(ctx, X, 188, 256, 100, tr("Баны", "Bans"), ready ? String.valueOf(s.bans()) : dash, "moder",
                ready ? tr("из них IP: ", "IP bans: ") + s.ipbans() : "");
        RxStyle.metric(ctx, X + 270, 188, 256, 100, tr("Муты", "Mutes"), ready ? String.valueOf(s.mutes()) : dash, "chat",
                ready ? tr("предупр.: ", "warnings: ") + s.warns() + tr(" · кики: ", " · kicks: ") + s.kicks() : "");
        RxStyle.metric(ctx, X + 540, 188, 256, 100, tr("Проверки", "Checks"), ready ? String.valueOf(s.checks()) : dash, "check",
                ready ? tr("с наказанием: ", "with punishment: ") + s.checksPunished() : "");
        RxStyle.metric(ctx, X, 302, 256, 100, tr("Жалобы разобраны", "Reports resolved"), ready ? String.valueOf(s.reports()) : dash, "reports",
                ready ? tr("игроков: ", "players: ") + s.resolved() : "");
        RxStyle.metric(ctx, X + 270, 302, 256, 100, tr("Время в сети", "Time online"), ready ? StaffReports.compact(s.onlineMillis()) : dash, "clock",
                tr("учёт смен на сервере", "server-side shift tracking"));
        long total = ready ? s.bans() + s.mutes() + s.warns() + s.kicks() : 0;
        RxStyle.metric(ctx, X + 540, 302, 256, 100, tr("Всего наказаний", "Total punishments"), ready ? String.valueOf(total) : dash, "chart", "");
        RxStyle.raised(ctx, X, 418, W, 172);
        RxStyle.iconTile(ctx, "trophy", X + 20, 438, 40, RxStyle.accent());
        RxText.line(ctx, tr("Сравнить с командой", "Compare with the team"), X + 76, 442, 400, RxStyle.TITLE, RxStyle.TEXT, true);
        RxText.paragraph(ctx, tr("Топы по банам, мутам, проверкам, жалобам и онлайну — в разделе \"Команда\". Данные общие и не зависят от того, где установлен мод.",
                "Tops for bans, mutes, checks, reports and time online live in Team. The data is shared and does not depend on where the mod is installed."),
                X + 76, 468, W - 100, RxStyle.BODY, RxStyle.MUTED, false, 2);
        if (RxCategory.TEAM.visible()) button(X + 76, 530, 200, 36, tr("Открыть топы", "Open tops"), true,
                () -> MinecraftClient.getInstance().setScreen(RxStaffScreen.category("Team")));
        button(X + 288, 530, 200, 36, tr("Экспорт отчёта", "Export report"), false, () -> MinecraftClient.getInstance().setScreen(RxStaffScreen.reports(null)));
        RxText.line(ctx, ready ? tr("Обновлено ", "Updated ") + StaffReports.date(s.receivedAt()).substring(11) : tr("Загрузка...", "Loading..."),
                X, RxStyle.FOOTER_Y + 6, W, RxStyle.CAPTION, RxStyle.SUBTLE, false);
    }

    private void details(StaffPunishment entry) {
        title(action(entry) + entry.player());
        button(X, 117, 108, 31, tr("< Назад", "< Back"), false, () -> { selectedId = null; offset = 0; hits.clear(); });
        button(X + 121, 117, 164, 31, tr("Скопировать запись", "Copy entry"), false,
                () -> MinecraftClient.getInstance().keyboard.setClipboard(detailText(entry)));
        text(entry.statusLabel(english()), X + 315, 125, 262, 13, statusColor(entry), true);
        RxStyle.surface(ctx, X, 166, W, 424);
        List<String> lines = RxText.wrap(detailText(entry), W - 40, 14);
        float step=RxText.size(14)+8; int visible=(int)(384/step);
        maximum = Math.max(0, lines.size() - visible); offset = Math.clamp(offset, 0, maximum);
        for (int i = 0; i < visible && offset + i < lines.size(); i++) text(lines.get(offset + i), X + 20, 185 + i * step, W - 40, 14, RxStyle.TEXT, false);
        text(tr("Колесо мыши - прокрутка подробностей", "Mouse wheel - scroll details"), X, 610, W, 12, RxStyle.MUTED, false);
        scrollbar(185, 378);
    }

    private String detailText(StaffPunishment e) {
        return action(e) + e.player() + "\n"
                + tr("Причина: ", "Reason: ") + reason(e) + "\n"
                + tr("Срок: ", "Duration: ") + (e.duration().isBlank() ? tr("Серверный срок не указан", "Server duration not specified") : e.duration()) + "\n"
                + tr("Тип: ", "Type: ") + e.kindLabel(english()) + "\n"
                + tr("Время: ", "Time: ") + DATE.format(Instant.ofEpochMilli(e.createdAt())) + "\n"
                + tr("Модератор: ", "Moderator: ") + e.moderatorName() + "\n"
                + tr("Сервер: ", "Server: ") + e.server() + "\n"
                + tr("Статус: ", "Status: ") + e.statusLabel(english()) + "\n"
                + (e.command().isBlank() ? "" : tr("Команда: ", "Command: ") + e.command() + "\n")
                + (e.feedback() == null || e.feedback().isBlank() ? "" : tr("Ответ сервера: ", "Server response: ") + e.feedback())
                + StaffJournal.get().evidence(e.moderatorId(), e.server(), e.player()).stream().filter(item -> item.punishmentId().equals(e.id()))
                        .map(item -> "\n" + tr("Доказательство: ", "Evidence: ") + item.message()).collect(java.util.stream.Collectors.joining());
    }

    private String reason(StaffPunishment e) {
        for (StaffRule rule : StaffRules.all()) if (rule.id().equals(e.reason())) return rule.title(english());
        return e.reason().isBlank() ? tr("Не указана", "Not specified") : e.reason();
    }
    private String action(StaffPunishment e) {
        if (!e.confirmed()) return e.kind() == StaffPunishment.Kind.BAN ? tr("Запрос бана: ", "Ban request: ") : tr("Запрос мута: ", "Mute request: ");
        return e.kind() == StaffPunishment.Kind.BAN ? tr("Забанил игрока: ", "Banned player: ") : tr("Замутил игрока: ", "Muted player: ");
    }
    private int statusColor(StaffPunishment e) { return switch (e.status()) { case CONFIRMED -> RxStyle.SUCCESS; case REJECTED -> RxStyle.DANGER; default -> RxStyle.WARNING; }; }
    private void title(String value) { text(value, X, 75, W-220, 24, RxStyle.TEXT, true); }
    private void metric(float x, String name, long count, String icon) {
        RxStyle.metric(ctx, x, 148, 256, 100, name, Long.toString(count), icon, tr("локальный журнал", "local journal"));
    }
    private void button(float x, float y, float w, float h, String value, boolean active, Runnable action) {
        RxStyle.button(ctx,x,y,w,h,value,active,inside(mx,my,x,y,w,h));
        hits.add(new Hit(x, y, w, h, action));
    }
    private void scrollbar(float y, float height) {
        RxStyle.scrollbar(ctx, X + W + 6, y, height, offset, maximum);
    }
    private void text(String text, float x, float y, float w, float size, int color, boolean bold) { RxText.line(ctx, text, x, y, w, size, color, bold); }
    boolean click(float x, float y) {
        for (int i = hits.size() - 1; i >= 0; i--) { Hit h = hits.get(i); if (inside(x, y, h.x, h.y, h.w, h.h)) { h.action.run(); StaffRuntime.sound(); return true; } }
        focused = false; return false;
    }
    boolean scroll(float x, float y, double amount) {
        if (x < X || x > X + W + 10 || y < 166 || y > 602) return false;
        offset = Math.clamp(offset + (amount > 0 ? -2 : amount < 0 ? 2 : 0), 0, maximum); return true;
    }
    boolean key(int key, int modifiers) {
        if (selectedId != null && key == GLFW.GLFW_KEY_ESCAPE) { selectedId = null; offset = 0; return true; }
        if (!focused) return false;
        if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_ENTER) { focused = false; return true; }
        if (key == GLFW.GLFW_KEY_BACKSPACE && !query.isEmpty()) { query = query.substring(0, query.length() - 1); offset = 0; }
        if (key == GLFW.GLFW_KEY_V && (modifiers & GLFW.GLFW_MOD_CONTROL) != 0) {
            for (char c : MinecraftClient.getInstance().keyboard.getClipboard().toCharArray()) character(c);
        }
        return true;
    }
    boolean character(char c) {
        if (!focused) return false;
        if (query.length() < 80 && (c >= 32 && c <= 126 || c >= 1024 && c <= 1119)) { query += c; offset = 0; }
        return true;
    }
    private boolean english() { return StaffConfig.get().english(); }
    private String tr(String ru, String en) { return StaffConfig.get().text(ru, en); }
    private static boolean inside(float x, float y, float left, float top, float w, float h) { return x >= left && x < left + w && y >= top && y < top + h; }
    private record Hit(float x, float y, float w, float h, Runnable action) { }
}
