package dev.makcimtecak.rxgui.client;

import dev.makcimtecak.rxgui.client.feature.*;
import net.glintwein.ui.data.BorderRadius;
import net.glintwein.ui.render.command.Context;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Functional panes inside the black shell; no vanilla widgets. */
final class StaffContent {
    enum Mode { BROWSE, MUTE, HOLDER, CHECK, DESK, WORDS, PHRASES }
    private static final float X = RxStyle.X, W = RxStyle.W;
    private static final List<String> BINDS = List.of("check", "holder", "phrases", "rules", "staffchat");
    private final RxStaffScreen owner;
    private final List<Hit> hits = new ArrayList<>();
    private final StaffConfig config = StaffConfig.get();
    private final StaffStatisticsPane statistics = new StaffStatisticsPane();
    private final StaffDeskPane desk = new StaffDeskPane();
    private final StaffQueuePane queue = new StaffQueuePane();
    private final StaffTeamPane team = new StaffTeamPane();
    private final StaffChatPane staffChat = new StaffChatPane();
    private final StaffWordsPane words = new StaffWordsPane(this::categoryChanged);
    private final StaffPhrasesPane phrases = new StaffPhrasesPane(this::categoryChanged);
    private boolean phrasesActive, wordsActive, queueActive, teamActive, chatActive, deskActive, statisticsActive;
    private final StaffConfirmation confirmation = new StaffConfirmation();
    /** Chat rules ticked for one combined mute (insult + caps...). */
    private final Set<String> pickedIds = new LinkedHashSet<>();
    private String evidenceToken = "";
    private Context ctx;
    private float mx, my;
    private int accent;
    private Mode mode = Mode.BROWSE;
    private String target = "";
    private String query = "";
    private String focus = "";
    private String capturing = "";
    private String status = "";
    private int filter;
    private int offset;
    private int rowCount;
    private int checkMinutes = 15;

    StaffContent(RxStaffScreen owner) { this.owner = owner; }
    void mode(Mode mode, String target) { this.mode = mode; this.target = target; offset = 0; hits.clear(); pickedIds.clear(); }
    void pickRules(List<String> ids) { pickedIds.clear(); pickedIds.addAll(ids); }
    List<String> pickedRules() { return pickedRuleList().stream().map(StaffRule::id).toList(); }
    boolean isHolder() { return mode == Mode.HOLDER && !confirmation.active(); }
    boolean modal() { return confirmation.active(); }
    void evidenceToken(String token) { evidenceToken = token; }
    void pinnedRules() { filter = 3; offset = 0; }
    void suggestRule(String id) { query = id; offset = 0; }
    void openWordList() { mode(Mode.WORDS, ""); words.reset(); }
    void openPhrases(String player) { mode(Mode.PHRASES, ""); phrases.reset(player); }
    void captureBind(String id) { if (StaffRuntime.enabled(id)) { capturing = id; focus = ""; status = bindHint(); } }
    void report(StaffJournal.Shift shift) { desk.report(shift); mode = Mode.DESK; }
    void categoryChanged() {
        hits.clear();
        statistics.reset(); statisticsActive = false;
        queue.reset(); queueActive = false;
        team.reset(); teamActive = false;
        staffChat.reset(); chatActive = false;
        words.reset(); wordsActive = false; phrasesActive = false;
        desk.reset(); deskActive = false; confirmation.cancel(); evidenceToken = ""; pickedIds.clear();
        mode = Mode.BROWSE; query = ""; focus = ""; capturing = ""; status = ""; offset = 0; filter = 0;
    }

    void draw(Context canvas, RxCategory category, float mouseX, float mouseY) {
        ctx = canvas; mx = mouseX; my = mouseY;
        accent = RxStyle.accent();
        hits.clear();
        if (confirmation.active()) { confirmation.draw(canvas, mouseX, mouseY); return; }
        statisticsActive = mode == Mode.BROWSE && category == RxCategory.STATISTICS;
        queueActive = mode == Mode.BROWSE && category == RxCategory.REPORTS;
        teamActive = mode == Mode.BROWSE && category == RxCategory.TEAM;
        chatActive = mode == Mode.BROWSE && category == RxCategory.STAFFCHAT;
        wordsActive = mode == Mode.WORDS;
        phrasesActive = mode == Mode.PHRASES;
        deskActive = mode == Mode.DESK || mode == Mode.BROWSE && category == RxCategory.SHIFTS;
        if (phrasesActive) phrases.draw(canvas, mouseX, mouseY);
        else if (wordsActive) words.draw(canvas, mouseX, mouseY);
        else if (deskActive) desk.draw(canvas, mouseX, mouseY);
        else if (mode == Mode.MUTE || mode == Mode.HOLDER) drawRules(true);
        else if (mode == Mode.CHECK) drawCheck();
        else switch (category) {
            case HOME -> drawHome();
            case BIND -> drawBinds();
            case RULES -> drawRules(false);
            case CHAT -> drawChat();
            case MODER -> drawModer();
            case VISUALS -> drawVisuals();
            case STATISTICS -> statistics.draw(canvas, mouseX, mouseY);
            case REPORTS -> queue.draw(canvas, mouseX, mouseY);
            case TEAM -> team.draw(canvas, mouseX, mouseY);
            case STAFFCHAT -> staffChat.draw(canvas, mouseX, mouseY);
            case SHIFTS -> { }
        }
        RxStyle.status(ctx, status, accent);
    }

    private void intro(String title, String subtitle) {
        RxStyle.heading(ctx, title, subtitle);
    }

    private void drawHome() {
        intro(tr("Рабочее пространство", "Staff workspace"), tr("Всё для твоей смены — в одном месте.", "Everything for your shift, in one place."));
        var shift = StaffJournal.get().activeShift(StaffStatisticsRuntime.moderatorId());
        RxStyle.surface(ctx, X, 148, 390, 150);
        RxStyle.iconTile(ctx, "clock", X + 18, 164, 38, accent);
        RxText.line(ctx, tr("Смена", "Shift"), X + 68, 166, 200, RxStyle.SMALL + .5f, RxStyle.MUTED, false);
        RxText.line(ctx, shift == null ? tr("Вне смены", "Off shift") : tr("Идёт", "On duty"), X + 68, 184, 200, RxStyle.LABEL, shift == null ? RxStyle.SUBTLE : RxStyle.SUCCESS, true);
        RxText.line(ctx, shift == null ? "00:00:00" : StaffReports.duration(shift.duration(System.currentTimeMillis())), X + 18, 214, 352, RxStyle.DISPLAY, RxStyle.TEXT, true);
        button(X + 18, 256, 354, 30, tr("Открыть смены", "Open shifts"), false, () -> owner.navigate("Shifts"));
        RxStyle.tinted(ctx, X + 406, 148, 390, 150, accent);
        RxStyle.iconTile(ctx, "reports", X + 424, 164, 38, accent);
        RxText.line(ctx, tr("Очередь команды", "Team queue"), X + 474, 166, 300, RxStyle.SMALL + .5f, RxStyle.MUTED, false);
        boolean live = StaffLiveData.reportsFresh();
        RxText.line(ctx, live ? StaffLiveData.mine() + tr(" у меня в работе", " assigned to me") : tr("Нет соединения", "Not connected"), X + 474, 184, 300, RxStyle.LABEL, live ? RxStyle.MUTED : RxStyle.SUBTLE, false);
        RxText.line(ctx, live ? StaffLiveData.waiting() + tr(" свободных", " unassigned") : "—", X + 424, 214, 352, RxStyle.DISPLAY, RxStyle.TEXT, true);
        button(X + 424, 256, 354, 30, tr("Открыть жалобы", "Review reports"), true, () -> owner.navigate("Reports"));

        // Server numbers are shared with the team; fall back to the local journal without RxTeam stats.
        StaffTeam.wantStats("week");
        StaffTeam.Stats server = StaffTeam.stats();
        boolean remote = server != null && server.period().equals("week");
        var counts = StaffStatistics.get().counts(StaffStatisticsRuntime.moderatorId(), "");
        String scope = remote ? tr("за неделю · сервер", "this week · server") : tr("локальный журнал", "local journal");
        RxStyle.metric(ctx, X, 312, 256, 108, tr("Баны", "Bans"), String.valueOf(remote ? server.bans() : counts.bans()), "moder", scope);
        RxStyle.metric(ctx, X + 270, 312, 256, 108, tr("Муты", "Mutes"), String.valueOf(remote ? server.mutes() : counts.mutes()), "chat", scope);
        RxStyle.metric(ctx, X + 540, 312, 256, 108, tr("Проверки", "Checks"),
                String.valueOf(remote ? server.checks() : StaffJournal.get().checks(StaffStatisticsRuntime.moderatorId()).size()), "check", scope);

        RxStyle.section(ctx, tr("Быстрый доступ", "Quick access"), X, 438, W);
        actionTile(X, 460, 256, 118, "check", tr("Проверки", "Checks"), tr("Вызов, таймер и вердикт", "Start, timer and verdict"), () -> owner.navigate("Moder"));
        if (RxCategory.STAFFCHAT.visible()) {
            int unread = StaffTeam.unread();
            actionTile(X + 270, 460, 256, 118, "staffchat", tr("Стафф-чат", "Staff chat"),
                    unread > 0 ? unread + tr(" новых сообщений", " new messages") : tr("Общий чат команды", "Shared team chat"), () -> owner.navigate("StaffChat"));
        } else actionTile(X + 270, 460, 256, 118, "send", tr("Фразы проверки", "Check phrases"), tr("Готовые сообщения игроку", "Ready-made messages"), () -> openPhrases(""));
        if (RxCategory.TEAM.visible())
            actionTile(X + 540, 460, 256, 118, "team", tr("Команда", "Team"), tr("Кто онлайн и топы", "Who is online and tops"), () -> owner.navigate("Team"));
        else actionTile(X + 540, 460, 256, 118, "rules", tr("Правила", "Rules"), tr("Правила и избранное", "Rules and favourites"), () -> owner.navigate("Rules"));
    }
    private void actionTile(float x, float y, float w, float h, String icon, String title, String description, Runnable action) {
        boolean hover = inside(mx, my, x, y, w, h);
        RxStyle.hoverCard(ctx, x, y, w, h, hover, false);
        float t = RxStyle.ease(x + 1, y, w, hover ? 1 : 0);
        RxStyle.iconTile(ctx, icon, x + 18, y + 18, 34, accent);
        RxIcon.draw(ctx, "arrow", x + w - 36 + 4 * t, y + 26, 15, RxStyle.mix(RxStyle.SUBTLE, RxStyle.TEXT, t));
        RxText.line(ctx, title, x + 18, y + 66, w - 36, RxStyle.TITLE, RxStyle.TEXT, true);
        RxText.paragraph(ctx, description, x + 18, y + 90, w - 36, RxStyle.SMALL, RxStyle.MUTED, false, 1);
        hits.add(new Hit(x, y, w, h, action));
    }

    private void drawBinds() {
        intro(tr("Клавиши", "Key bindings"), tr("Назначь удобные клавиши включённым функциям.", "Assign convenient keys to your enabled features."));
        int row = 0;
        for (String id : BINDS) {
            if (!StaffRuntime.enabled(id)) continue;
            float x = X + row % 2 * 406, y = 148 + row / 2 * 112; row++;
            boolean active = capturing.equals(id);
            RxStyle.hoverCard(ctx, x, y, 390, 100, false, active);
            RxStyle.iconTile(ctx, bindIcon(id), x + 18, y + 18, 34, accent);
            RxText.line(ctx, featureName(id), x + 64, y + 20, 160, RxStyle.TITLE, RxStyle.TEXT, true);
            RxText.paragraph(ctx, featureHint(id), x + 18, y + 64, 354, RxStyle.SMALL, RxStyle.MUTED, false, 2);
            int key = config.binds.getOrDefault(id, -1);
            button(x + 236, y + 18, 136, 34, active ? tr("Жду клавишу...", "Press a key...") : keyName(key), active,
                    () -> { capturing = id; focus = ""; status = bindHint(); });
        }
        float x = X + row % 2 * 406, y = 148 + row / 2 * 112;
        RxStyle.raised(ctx, x, y, 390, 100);
        RxStyle.iconTile(ctx, "shield", x + 18, y + 18, 34, accent);
        RxText.line(ctx, tr("Меню RxStaff", "RxStaff menu"), x + 64, y + 20, 160, RxStyle.TITLE, RxStyle.TEXT, true);
        RxStyle.badge(ctx, RxGuiClient.openKeyLabel(), x + 300, y + 24, 72, accent);
        RxText.paragraph(ctx, tr("Меняется в настройках управления Minecraft.", "Change it in Minecraft's Controls settings."), x + 18, y + 64, 354, RxStyle.SMALL, RxStyle.MUTED, false, 2);
    }

    private String bindHint() { return tr("Нажмите клавишу. Esc — отмена, Backspace / Delete — убрать бинд.", "Press a key. Esc cancels, Backspace / Delete clears it."); }
    private static String bindIcon(String id) {
        return switch (id) { case "check" -> "reports"; case "holder" -> "holder";
            case "phrases" -> "send"; case "staffchat" -> "staffchat"; default -> "rules"; };
    }

    private String featureName(String id) {
        return switch (id) {
            case "check" -> tr("Жалобы", "Reports");
            case "holder" -> tr("Быстрый бан", "Quick ban");
            case "phrases" -> tr("Фразы проверки", "Check phrases");
            case "staffchat" -> tr("Стафф-чат", "Staff chat");
            default -> tr("Правила", "Rules");
        };
    }

    private String featureHint(String id) {
        return switch (id) {
            case "check" -> tr("Открыть список жалоб RxReport", "Open the RxReport reports list");
            case "phrases" -> tr("Открыть фразы для игрока на проверке", "Open phrases for the player under check");
            case "holder" -> tr("Удерживать, глядя на игрока: выбрать причину бана", "Hold while looking at a player to choose a ban reason");
            case "staffchat" -> tr("Сразу открыть стафф-чат с полем ввода", "Open staff chat ready to type");
            default -> tr("Открыть список правил", "Open the rules list");
        };
    }

    private void drawChat() {
        intro(tr("Чат", "Chat"), tr("Кнопка мута у сообщений игроков и подсветка нарушений. Видишь их только ты.",
                "A mute button next to player messages and rule-break highlighting. Only you see them."));
        RxStyle.section(ctx, tr("Кнопка у сообщений", "Message button"), X, 148, W);
        featureTile(X, 166, W, 110, "chat", tr("Мут из чата", "Mute from chat"),
                tr("Кнопка (muted) у сообщения: выбери правило и подтверди мут. Само сообщение сохранится как доказательство к муту.",
                        "A (muted) button next to a message: pick the rule and confirm. The message is kept as evidence for the mute."),
                config.mutedEnabled, () -> config.mutedEnabled = !config.mutedEnabled);
        RxStyle.section(ctx, tr("Подсветка в чате", "Chat highlighting"), X, 300, W);
        featureTile(X, 318, 256, 170, "search", tr("Оскорбления", "Insults"),
                StaffChatLexicon.get().base().size() + tr(" слов и форм плюс твои. Красным, пометка [!].", " words and forms plus yours. Red, [!] mark."),
                config.chatHighlightEnabled, () -> config.chatHighlightEnabled = !config.chatHighlightEnabled);
        RxStyle.button(ctx, X + 18, 444, 150, 28, tr("Открыть словарь", "Open dictionary"), RxStyle.Tone.GHOST, inside(mx, my, X + 18, 444, 150, 28), true);
        hits.add(new Hit(X + 18, 444, 150, 28, this::openWordList));
        featureTile(X + 270, 318, 256, 170, "warning", tr("Реклама", "Advertising"),
                tr("IP, сайты, Discord, Telegram. Голубым, мут сразу по 2.8.", "IPs, sites, Discord, Telegram. Blue, mute opens 2.8."),
                config.chatAdsEnabled, () -> config.chatAdsEnabled = !config.chatAdsEnabled);
        featureTile(X + 540, 318, 256, 170, "chat", tr("Флуд и капс", "Flood and caps"),
                tr("Повторы (2.7), флуд (2.3), капс от 6 букв (2.4). Жёлтым.", "Repeats (2.7), flood (2.3), caps 6+ (2.4). Yellow."),
                config.chatFloodEnabled, () -> config.chatFloodEnabled = !config.chatFloodEnabled);
    }

    private void drawModer() {
        intro(tr("Модерация", "Moderation"), tr("Жалобы, проверки на читы и решения по ним.", "Reports, cheat checks and their verdicts."));
        actionTile(X, 148, 256, 118, "reports", tr("Жалобы", "Reports"), tr("Общая очередь команды", "Shared team queue"), () -> owner.navigate("Reports"));
        actionTile(X + 270, 148, 256, 118, "check", tr("Вызвать на проверку", "Start a check"), tr("Ник игрока и время", "Player name and duration"),
                () -> { if (config.checkEnabled) { mode(Mode.CHECK, ""); focus = "target"; } });
        actionTile(X + 540, 148, 256, 118, "send", tr("Фразы проверки", "Check phrases"), tr("Готовые сообщения игроку", "Ready-made messages"),
                () -> openPhrases(""));
        featureTile(X, 280, 390, 130, "check", tr("Проверки и жалобы", "Checks and reports"),
                tr("Связь с RxReport и RxChecker: очередь, таймер и вердикт.", "Links RxReport and RxChecker: queue, timer and verdict."),
                config.checkEnabled, () -> config.checkEnabled = !config.checkEnabled);
        featureTile(X + 406, 280, 390, 130, "holder", tr("Быстрый бан", "Quick ban"), tr("Удерживай ", "Hold ") + keyName(config.binds.getOrDefault("holder", 75))
                        + tr(", глядя на игрока, и выбери причину бана.", " while looking at a player and pick the ban reason."),
                config.holderEnabled, () -> config.holderEnabled = !config.holderEnabled);
        var activeCheck = StaffLiveData.check();
        if (activeCheck != null) RxStyle.tinted(ctx, X, 424, W, 160, accent); else RxStyle.surface(ctx, X, 424, W, 160);
        RxStyle.section(ctx, tr("Текущая проверка", "Current check"), X + 18, 442, 300);
        RxText.line(ctx, activeCheck == null ? tr("Сейчас никого не проверяешь", "You are not checking anyone") : activeCheck.player(), X + 18, 460, 420, RxStyle.HEADING,
                activeCheck == null ? RxStyle.SUBTLE : RxStyle.TEXT, true);
        if (activeCheck != null) {
            String time = StaffLiveData.checksFresh() ? StaffCheckHud.duration(activeCheck.remainingNow()) : "--:--";
            float tw = RxText.width(time, RxStyle.DISPLAY);
            RxText.line(ctx, time, X + W - 150 - tw, 456, tw + 4, RxStyle.DISPLAY, activeCheck.remainingNow() <= 60000 ? RxStyle.WARNING : accent, true);
            float progress = Math.clamp((float) activeCheck.remainingNow() / Math.max(1, activeCheck.allocated()), 0, 1);
            ctx.drawRect(X + 18, 500, W - 36, 4, new BorderRadius(2), RxStyle.ink(0x18));
            ctx.drawRect(X + 18, 500, (W - 36) * progress, 4, new BorderRadius(2), accent);
        }
        RxText.line(ctx, tr("HUD", "HUD"), X + W - 112, 446, 40, RxStyle.SMALL, RxStyle.MUTED, false);
        RxStyle.toggle(ctx, X + W - 62, 442, config.checkHudEnabled);
        hits.add(new Hit(X + W - 120, 432, 120, 36, () -> { config.checkHudEnabled = !config.checkHudEnabled; config.save(); }));
        boolean live = StaffLiveData.checkActions();
        String hint = activeCheck == null ? tr("Вызови игрока кнопкой выше. Здесь появятся таймер, фразы и вердикт.", "Start a check above. The timer, phrases and verdict appear here.")
                : StaffLiveData.checksStatus().equals("unavailable") ? tr("Точный таймер требует RxChecker 1.2+ на сервере.", "The live timer requires RxChecker 1.2+ on the server.")
                : live ? tr("Таймер обновляется сам. Кнопки ниже управляют проверкой.", "The timer updates itself. The buttons below control the check.")
                : tr("Старая версия RxChecker: действия отправляются командами.", "Older RxChecker: actions are sent as commands.");
        RxText.line(ctx, hint, X + 18, 516, W - 36, RxStyle.SMALL, RxStyle.MUTED, false);
        boolean has = activeCheck != null;
        float bw = (W - 36 - 36) / 4;
        button(X + 18, 540, bw, 32, tr("Фразы", "Phrases"), false, () -> openPhrases(has ? activeCheck.player() : ""));
        RxStyle.button(ctx, X + 18 + (bw + 12), 540, bw, 32, tr("+5 минут", "+5 minutes"), RxStyle.Tone.NORMAL, inside(mx, my, X + 18 + (bw + 12), 540, bw, 32), has);
        if (has) hits.add(new Hit(X + 18 + (bw + 12), 540, bw, 32, () -> checkAction("addtime", "check addtime 5m")));
        RxStyle.button(ctx, X + 18 + 2 * (bw + 12), 540, bw, 32, tr("Завершить", "Finish"), RxStyle.Tone.DANGER, inside(mx, my, X + 18 + 2 * (bw + 12), 540, bw, 32), has);
        if (has) hits.add(new Hit(X + 18 + 2 * (bw + 12), 540, bw, 32, () -> checkAction("stop", "check stop")));
        button(X + 18 + 3 * (bw + 12), 540, bw, 32, tr("Вынести вердикт", "Verdict"), true, StaffRuntime::openChecks);
    }

    private void checkAction(String action, String command) {
        if (!config.checkEnabled) return;
        if (StaffLive.checkAction(action, 5)) status = tr("Отправлено серверу.", "Sent to the server.");
        else if (StaffRuntime.sendCommand(command)) status = tr("Команда отправлена. Ответ сервера появится в чате.", "Command sent. The server response will appear in chat.");
    }

    private void drawCheck() {
        intro(tr("Вызов на проверку", "Start a staff check"), tr("Укажите игрока и время проверки в минутах.", "Enter the player's username and check duration in minutes."));
        RxStyle.surface(ctx, X, 148, W, 280);
        RxStyle.section(ctx, tr("Ник игрока", "Player username"), X + 22, 170, 300);
        input(X + 22, 190, 420, 42, "target", target, "Player");
        RxStyle.section(ctx, tr("Длительность", "Duration"), X + 22, 256, 300);
        button(X + 22, 276, 42, 38, "-", false, () -> checkMinutes = Math.max(1, checkMinutes - 1));
        String minutes = checkMinutes + tr(" мин", " min");
        RxText.line(ctx, minutes, X + 143 - RxText.width(minutes, RxStyle.TITLE) / 2, 285, 120, RxStyle.TITLE, RxStyle.TEXT, true);
        button(X + 222, 276, 42, 38, "+", false, () -> checkMinutes = Math.min(60, checkMinutes + 1));
        float px = X + 284;
        for (int preset : new int[]{5, 10, 15, 30}) {
            int value = preset;
            button(px, 276, 54, 38, String.valueOf(preset), checkMinutes == preset, () -> checkMinutes = value);
            px += 60;
        }
        button(X + 22, 360, 260, 40, tr("Вызвать на проверку", "Start check"), true, () -> {
            if (StaffRuntime.startCheck(target, checkMinutes)) { owner.close(); StaffRuntime.notice(tr("Запрос на проверку отправлен: ", "Check request sent: ") + target); }
            else status = tr("Проверьте ник, подключение и переключатель Check.", "Check the username, connection and Check toggle.");
        });
        button(X + 294, 360, 148, 40, tr("Назад", "Back"), false, this::categoryChanged);
        RxText.line(ctx, tr("Допустимо 1–60 минут. Таймер проверки появится в HUD.", "Allowed: 1–60 minutes. The check timer appears in the HUD."), X, 446, W, RxStyle.SMALL, RxStyle.MUTED, false);
        RxStyle.surface(ctx, X, 474, W, 46);
        switchRow(X, 475, W, tr("Сбрасывать жалобы на игрока после проверки", "Clear the player's reports after the check"), config.resetReportsAfterCheck,
                () -> config.resetReportsAfterCheck = !config.resetReportsAfterCheck);
    }

    private void drawVisuals() {
        intro(tr("Оформление", "Appearance"), tr("Размер окна и текста, звук, HUD, метки и цвет акцента.", "Window and text size, sound, HUD, marks and accent colour."));
        float left = X, right = X + 408, colW = 388;
        RxStyle.section(ctx, tr("Размеры", "Sizes"), left, 148, colW);
        RxStyle.surface(ctx, left, 166, colW, 104);
        setting(left, 178, tr("Размер окна", "Window size"), Math.round(config.windowScale * 100) + "%",
                () -> config.windowScale = Math.max(.8f, config.windowScale - .05f), () -> config.windowScale = Math.min(1.3f, config.windowScale + .05f));
        RxStyle.divider(ctx, left + 16, 218, colW - 32);
        setting(left, 226, tr("Размер текста", "Text size"), Math.round(config.textScale * 100) + "%",
                () -> config.textScale = Math.max(1f, config.textScale - .05f), () -> config.textScale = Math.min(1.25f, config.textScale + .05f));
        RxStyle.section(ctx, tr("Звук, HUD и статус", "Sound, HUD and status"), left, 290, colW);
        RxStyle.surface(ctx, left, 308, colW, 271);
        switchRow(left, 310, colW, tr("Звуки интерфейса", "Interface sounds"), config.soundsEnabled, () -> config.soundsEnabled = !config.soundsEnabled);
        RxStyle.divider(ctx, left + 16, 354, colW - 32);
        switchRow(left, 355, colW, tr("HUD проверки", "Check HUD"), config.checkHudEnabled, () -> config.checkHudEnabled = !config.checkHudEnabled);
        RxStyle.divider(ctx, left + 16, 399, colW - 32);
        switchRow(left, 400, colW, tr("Метки над игроками", "Marks above players"), config.playerMarksEnabled, () -> config.playerMarksEnabled = !config.playerMarksEnabled);
        RxStyle.divider(ctx, left + 16, 444, colW - 32);
        switchRow(left, 445, colW, tr("Напоминания о проверке", "Check reminders"), config.checkRemindersEnabled, () -> config.checkRemindersEnabled = !config.checkRemindersEnabled);
        RxStyle.divider(ctx, left + 16, 489, colW - 32);
        switchRow(left, 490, colW, tr("Статус в Discord", "Discord status"), config.discordStatusEnabled, () -> config.discordStatusEnabled = !config.discordStatusEnabled);
        String discord = StaffDiscord.status();
        String state = !config.discordStatusEnabled ? "" : discord.equals("on") ? tr("показан", "shown") : discord.equals("no-discord") ? tr("Discord не запущен", "Discord not running")
                : discord.equals("off") ? tr("подключение…", "connecting…") : discord;
        float sw = Math.min(150, RxText.width(RxText.fit(state, 150, RxStyle.SMALL), RxStyle.SMALL));
        RxText.line(ctx, RxText.fit(state, 150, RxStyle.SMALL), left + colW - 72 - sw, 506, sw + 4, RxStyle.SMALL, discord.equals("on") ? RxStyle.SUCCESS : RxStyle.SUBTLE, false);
        RxStyle.divider(ctx, left + 16, 534, colW - 32);
        RxText.line(ctx, tr("HUD и уведомления", "HUD and notices"), left + 18, 549, 180, RxStyle.BODY + .5f, RxStyle.TEXT, false);
        button(left + colW - 162, 542, 146, 28, tr("Переместить", "Move"), false, () -> MinecraftClient.getInstance().setScreen(new StaffLayoutScreen()));
        RxStyle.section(ctx, tr("Цвет акцента", "Accent colour"), right, 148, colW);
        StaffTheme[] themes = StaffTheme.values();
        RxStyle.surface(ctx, right, 166, colW, themes.length * 44 + 8);
        for (int i = 0; i < themes.length; i++) {
            StaffTheme theme = themes[i];
            float y = 170 + i * 44;
            boolean selected = StaffTheme.fromId(config.theme) == theme;
            int color = theme.accent(System.currentTimeMillis());
            boolean hover = inside(mx, my, right + 4, y, colW - 8, 40);
            float t = RxStyle.ease(right + 4, y, colW - 8, hover || selected ? 1 : 0);
            if (t > .01f) ctx.drawRect(right + 4, y, colW - 8, 40, new BorderRadius(9), RxStyle.ink(Math.round((selected ? 14 : 8) * t)));
            ctx.drawRect(net.glintwein.ui.render.command.DrawRectBuilder.fromXYWH(right + 18, y + 12, 16, 16).radius(8).color(color).outline(RxStyle.BORDER_STRONG, 1));
            RxText.line(ctx, theme.label(config.english()), right + 46, y + 12, 260, RxStyle.BODY + .5f, RxStyle.TEXT, selected);
            if (selected) RxIcon.draw(ctx, "tick", right + colW - 38, y + 11, 18, color);
            hits.add(new Hit(right + 4, y, colW - 8, 40, () -> { config.theme = theme.id(); config.save(); }));
        }
        float resetY = 166 + themes.length * 44 + 24;
        RxStyle.button(ctx, right, resetY, colW, 32, tr("Сбросить размеры и положение окон", "Reset sizes and positions"), RxStyle.Tone.GHOST, inside(mx, my, right, resetY, colW, 32), true);
        hits.add(new Hit(right, resetY, colW, 32, () -> {
            config.windowScale = config.textScale = 1;
            config.panelX = config.panelY = config.menuX = config.menuY = 0;
            config.hudX = config.hudY = config.toastX = config.toastY = -1;
            config.checkHudCorner = 0;
            config.save();
            owner.recenter();
        }));
    }

    private void switchRow(float x, float y, float w, String title, boolean on, Runnable change) {
        boolean hover = inside(mx, my, x, y, w, 44);
        RxText.line(ctx, title, x + 18, y + 14, w - 90, RxStyle.BODY + .5f, hover ? RxStyle.TEXT : RxStyle.mix(RxStyle.MUTED, RxStyle.TEXT, .6f), false);
        RxStyle.toggle(ctx, x + w - 58, y + 11, on);
        hits.add(new Hit(x, y, w, 44, () -> { change.run(); config.save(); }));
    }
    private void setting(float x, float y, String title, String value, Runnable less, Runnable more) {
        RxText.line(ctx, title, x + 18, y + 9, 190, RxStyle.BODY + .5f, RxStyle.TEXT, false);
        button(x + 236, y, 34, 32, "-", false, () -> { less.run(); config.save(); });
        RxText.line(ctx, value, x + 303 - RxText.width(value, RxStyle.BODY + .5f) / 2, y + 9, 60, RxStyle.BODY + .5f, RxStyle.TEXT, true);
        button(x + 336, y, 34, 32, "+", false, () -> { more.run(); config.save(); });
    }

    private void drawRules(boolean choosing) {
        boolean mute = mode == Mode.MUTE;
        intro(choosing ? (mute ? tr("Мут: ", "Mute: ") : tr("Бан: ", "Ban: ")) + target : tr("Правила сервера", "Server rules"),
                mute ? tr("Выберите правило и подтвердите. Несколько нарушений — отметьте галочками, сроки сложатся в один мут.",
                        "Choose a rule and confirm. Several violations: tick them and the durations add up into one mute.")
                : choosing ? tr("Выберите правило, затем подтвердите ник и срок. Звезда закрепляет правило.",
                        "Choose a rule, then confirm the player and duration. Use the star to pin a rule.")
                        : tr("25 правил с последними поправками. Звезда добавляет правило в закреплённые.",
                        "25 rules with the latest amendments. Use the star to pin a rule."));
        String[] filters = choosing ? new String[]{tr("Все", "All"), tr("Закреплённые", "Pinned")}
                : new String[]{tr("Все", "All"), "Chat", "Moder", tr("Закреплённые", "Pinned")};
        float tabX = X;
        for (int i = 0; i < filters.length; i++) {
            int index = i;
            float tabW = i == filters.length - 1 ? 132 : 76;
            button(tabX, 144, tabW, 30, filters[i], filter == i, () -> { filter = index; offset = 0; });
            tabX += tabW + 8;
        }
        float searchX = choosing ? X + 320 : X + 394;
        if (mode == Mode.HOLDER) RxText.line(ctx, tr("Быстрый бан: ", "Quick ban: ") + keyName(config.binds.getOrDefault("holder", 75)), searchX + 10, 152, X + W - searchX, RxStyle.BODY, RxStyle.MUTED, false);
        else input(searchX, 144, X + W - searchX, 30, "query", query, tr("Номер / слово...  Ctrl+F", "Number / keyword...  Ctrl+F"));
        List<StaffRule> source = choosing ? (mute ? StaffRules.chat() : StaffRules.game()) : StaffRules.all();
        String needle = query.toLowerCase(Locale.ROOT).trim();
        List<StaffRule> rows = source.stream().filter(rule -> {
            if (choosing && filter == 1 && !StaffRules.isPinned(rule)) return false;
            if (!choosing && ((filter == 1 && !rule.chat()) || (filter == 2 && rule.chat()) || (filter == 3 && !StaffRules.isPinned(rule)))) return false;
            return StaffRules.matches(rule, needle);
        }).sorted(Comparator.comparing((StaffRule rule) -> !StaffRules.isPinned(rule))).toList();
        rowCount = rows.size();
        offset = Math.clamp(offset, 0, Math.max(0, rowCount - 6));
        RxStyle.surface(ctx, X, 186, W, 398);
        if (rows.isEmpty()) RxStyle.empty(ctx, X, 186, W, 398, "search", tr("Правила не найдены", "No matching rules"),
                tr("Попробуйте номер правила или другое слово.", "Try a rule number or another keyword."));
        for (int i = 0; i < 6 && i + offset < rows.size(); i++) {
            StaffRule rule = rows.get(i + offset);
            float y = 191 + i * 65;
            boolean hover = inside(mx, my, X, y, W, 60);
            float t = RxStyle.ease(X + 6, y, W - 12, hover ? 1 : 0);
            if (t > .01f) ctx.drawRect(X + 6, y, W - 12, 60, new BorderRadius(8), RxStyle.alpha(accent, Math.round(22 * t)));
            if (i > 0) RxStyle.divider(ctx, X + 18, y - 3, W - 36);
            // Mute rows start with a tick box; ticked rules go into one combined mute.
            boolean picked = mute && pickedIds.contains(rule.id());
            float left = mute ? 34 : 0;
            if (picked) ctx.drawRect(X + 6, y, W - 12, 60, new BorderRadius(8), RxStyle.alpha(accent, 30));
            if (mute) checkbox(X + 16, y + 19, picked, inside(mx, my, X, y, 50, 60));
            RxStyle.badge(ctx, rule.id(), X + 16 + left, y + 20, 48, accent);
            String ruleTitle = rule.title(config.english());
            if (ruleTitle.startsWith(rule.id())) ruleTitle = ruleTitle.substring(rule.id().length()).stripLeading().replaceFirst("^[. :—–-]+", "");
            // One-line titles are centred in the row like the badge and punishment; two lines start higher.
            boolean twoLines = RxText.wrap(ruleTitle, W - 332 - left, RxStyle.BODY).size() > 1;
            RxText.paragraph(ctx, ruleTitle, X + 80 + left, y + (twoLines ? 13 : 22), W - 332 - left, RxStyle.BODY, RxStyle.TEXT, true, 2);
            boolean info = rule.action() == StaffRule.Action.INFORMATION;
            RxText.line(ctx, RxText.fit(rule.punishment(config.english()).replace('·', '/'), 187, RxStyle.SMALL), X + W - 228, y + 23, 190, RxStyle.SMALL,
                    info ? RxStyle.SUBTLE : rule.chat() ? accent : RxStyle.DANGER, true);
            star(X + W - 27, y + 29, StaffRules.isPinned(rule) ? RxStyle.WARNING : RxStyle.SUBTLE);
            if (choosing) hits.add(new Hit(X, y, W - 48, 60, () -> {
                // Once something is ticked, a row click adds or removes it instead of muting at once.
                if (mute && !pickedIds.isEmpty()) { togglePicked(rule); return; }
                if (rule.command(target).isEmpty()) { status = tr("Для этого правила нет автоматического наказания.", "This rule has no automatic punishment."); return; }
                String fixedPlayer = target, fixedToken = evidenceToken;
                var captured = StaffCaseRuntime.selected(fixedToken);
                confirmation.open(fixedPlayer, rule.title(config.english()), rule.punishment(config.english()), captured == null ? "" : captured.message(), () -> {
                    if (StaffRuntime.punish(rule, fixedPlayer, mute)) {
                        StaffCaseRuntime.attachEvidence(fixedToken, rule, fixedPlayer); owner.close();
                        StaffRuntime.notice(tr("Команда отправлена для ", "Command sent for ") + fixedPlayer + ": " + rule.id());
                    } else status = tr("Функция недоступна или подключение изменилось.", "The feature is unavailable or the connection changed.");
                });
            }));
            if (mute) hits.add(new Hit(X, y, 50, 60, () -> togglePicked(rule)));
            hits.add(new Hit(X + W - 46, y, 46, 60, () -> StaffRules.togglePinned(rule)));
        }
        RxStyle.scrollbar(ctx, X + W + 6, 192, 386, offset, Math.max(0, rowCount - 6));
        if (mute && !pickedIds.isEmpty()) {
            List<StaffRule> chosen = pickedRuleList();
            RxText.line(ctx, tr("Выбрано: ", "Selected: ") + String.join(" + ", chosen.stream().map(StaffRule::id).toList())
                    + ",   " + tr("мут ", "mute ") + StaffRule.muteDuration(chosen), X, RxStyle.FOOTER_Y, W - 380, RxStyle.SMALL, accent, true);
            RxStyle.button(ctx, X + W - 364, RxStyle.FOOTER_Y - 8, 120, 30, tr("Сбросить", "Clear"), RxStyle.Tone.GHOST,
                    inside(mx, my, X + W - 364, RxStyle.FOOTER_Y - 8, 120, 30), true);
            hits.add(new Hit(X + W - 364, RxStyle.FOOTER_Y - 8, 120, 30, () -> { pickedIds.clear(); status = ""; }));
            button(X + W - 232, RxStyle.FOOTER_Y - 8, 232, 30, tr("Замутить за выбранные", "Mute for selected"), true, this::confirmPicked);
        } else if (status.isEmpty()) RxText.line(ctx, tr("Колесо мыши — прокрутка", "Mouse wheel scrolls") + "    " + (rows.isEmpty() ? "0" : (offset + 1) + "–" + Math.min(offset + 6, rowCount)) + " / " + rowCount
                + (mode == Mode.HOLDER ? "    " + tr("Отпустите Holder, чтобы закрыть", "Release Holder to close") : ""), X, RxStyle.FOOTER_Y, W, RxStyle.CAPTION, RxStyle.SUBTLE, false);
    }

    private List<StaffRule> pickedRuleList() { return StaffRules.chat().stream().filter(rule -> pickedIds.contains(rule.id())).toList(); }

    private void togglePicked(StaffRule rule) {
        if (!pickedIds.remove(rule.id())) pickedIds.add(rule.id());
        status = "";
    }

    private void checkbox(float x, float y, boolean on, boolean hover) {
        RxStyle.frame(ctx, x, y, 22, 22, 6, on ? accent : RxStyle.SURFACE_RAISED, on ? accent : hover ? RxStyle.mix(RxStyle.EDGE_STRONG, accent, .6f) : RxStyle.EDGE_STRONG);
        if (!on) return;
        int ink = RxStyle.onColor(accent);
        ctx.drawLine(x + 5.5f, y + 11.5f, x + 9.5f, y + 15.5f, 2.2f, new BorderRadius(1.1f), ink);
        ctx.drawLine(x + 9.5f, y + 15.5f, x + 16.5f, y + 7, 2.2f, new BorderRadius(1.1f), ink);
    }

    /** One mute for every ticked rule: the durations add up, the reason lists the rules. */
    private void confirmPicked() {
        List<StaffRule> chosen = pickedRuleList();
        String fixedPlayer = target, fixedToken = evidenceToken;
        if (chosen.isEmpty() || StaffRule.muteCommand(chosen, fixedPlayer).isEmpty()) { status = tr("Проверьте ник игрока.", "Check the player name."); return; }
        String reason = String.join("   +   ", chosen.stream().map(rule -> rule.title(config.english())).toList());
        String duration = tr("Мут · ", "Mute · ") + StaffRule.muteDuration(chosen)
                + (chosen.size() > 1 ? "  (" + String.join(" + ", chosen.stream().map(StaffRule::duration).toList()) + ")" : "");
        var captured = StaffCaseRuntime.selected(fixedToken);
        confirmation.open(fixedPlayer, reason, duration, captured == null ? "" : captured.message(), () -> {
            if (StaffRuntime.punishMute(chosen, fixedPlayer)) {
                StaffCaseRuntime.attachEvidence(fixedToken, StaffRule.muteCommand(chosen, fixedPlayer).orElse(""), reason, fixedPlayer); owner.close();
                StaffRuntime.notice(tr("Команда отправлена для ", "Command sent for ") + fixedPlayer + ": "
                        + String.join(", ", chosen.stream().map(StaffRule::id).toList()));
            } else status = tr("Функция недоступна или подключение изменилось.", "The feature is unavailable or the connection changed.");
        });
    }

    private void featureTile(float x, float y, float w, float h, String icon, String title, String description, boolean on, Runnable change) {
        boolean hover = inside(mx, my, x, y, w, Math.min(h, 70));
        RxStyle.hoverCard(ctx, x, y, w, h, hover, on);
        RxStyle.iconTile(ctx, icon, x + 18, y + 18, 34, accent);
        RxStyle.toggle(ctx, x + w - 58, y + 24, on);
        RxText.line(ctx, title, x + 64, y + 26, w - 140, RxStyle.TITLE, RxStyle.TEXT, true);
        RxText.paragraph(ctx, description, x + 18, y + 66, w - 36, RxStyle.SMALL, RxStyle.MUTED, false, 2);
        // The top band toggles; lower buttons inside the tile keep their own hits.
        hits.add(new Hit(x, y, w, 60, () -> { change.run(); config.save(); }));
    }

    private void input(float x, float y, float w, float h, String id, String value, String placeholder) {
        RxStyle.input(ctx, x, y, w, h, value, placeholder, focus.equals(id));
        hits.add(new Hit(x, y, w, h, () -> { focus = id; capturing = ""; }));
    }

    private void button(float x, float y, float w, float h, String title, boolean selected, Runnable action) {
        boolean hover = inside(mx, my, x, y, w, h);
        RxStyle.button(ctx, x, y, w, h, title, selected, hover);
        hits.add(new Hit(x, y, w, h, action));
    }

    private void star(float x, float y, int color) {
        float px = x, py = y - 8;
        for (int i = 1; i <= 10; i++) {
            double angle = -Math.PI / 2 + i * Math.PI / 5;
            float radius = i % 2 == 0 ? 8 : 3.5f;
            float nx = x + (float) Math.cos(angle) * radius, ny = y + (float) Math.sin(angle) * radius;
            ctx.drawLine(px, py, nx, ny, 1.4f, new BorderRadius(0.7f), color); px = nx; py = ny;
        }
    }

    boolean click(float x, float y) {
        if (confirmation.active()) return confirmation.click(x, y);
        if (phrasesActive) { boolean hit = phrases.click(x, y); if (hit) StaffRuntime.sound(); return hit; }
        if (wordsActive) return words.click(x, y);
        if (queueActive && queue.click(x, y)) return true;
        if (teamActive && team.click(x, y)) return true;
        if (chatActive && staffChat.click(x, y)) return true;
        if (deskActive && desk.click(x, y)) return true;
        if (statisticsActive && statistics.click(x, y)) return true;
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit hit = hits.get(i);
            if (inside(x, y, hit.x, hit.y, hit.w, hit.h)) { hit.action.run(); StaffRuntime.sound(); return true; }
        }
        focus = "";
        return false;
    }

    boolean scroll(float x, float y, double amount) {
        if (confirmation.active()) return true;
        if (phrasesActive) return phrases.scroll(x, y, amount);
        if (wordsActive) return words.scroll(x, y, amount);
        if (queueActive) return queue.scroll(x, y, amount);
        if (teamActive) return team.scroll(x, y, amount);
        if (chatActive) return staffChat.scroll(x, y, amount);
        if (deskActive) return desk.scroll(x, y, amount);
        if (statisticsActive) return statistics.scroll(x, y, amount);
        if (x < X || y < 180 || y > 603) return false;
        offset = Math.clamp(offset + (amount > 0 ? -2 : amount < 0 ? 2 : 0), 0, Math.max(0, rowCount - 6));
        return true;
    }

    boolean key(int key, int scan, int modifiers) {
        if (confirmation.active()) return confirmation.key(key);
        if (phrasesActive) return phrases.key(key, modifiers);
        if (wordsActive) return words.key(key, modifiers);
        if (teamActive && team.key(key, modifiers)) return true;
        if (chatActive && staffChat.key(key, modifiers)) return true;
        if (statisticsActive && statistics.key(key, modifiers)) return true;
        if (key == GLFW.GLFW_KEY_F && (modifiers & GLFW.GLFW_MOD_CONTROL) != 0 && !deskActive) {
            focus = "query"; return true;
        }
        if (!capturing.isEmpty()) {
            if (key == GLFW.GLFW_KEY_ESCAPE) { capturing = ""; status = ""; return true; }
            if (RxGuiClient.matchesOpenKey(key, scan) || key == GLFW.GLFW_KEY_0) {
                status = tr("Клавиша открытия меню уже занята.", "The menu key is reserved."); return true;
            }
            int chosen = key == GLFW.GLFW_KEY_DELETE || key == GLFW.GLFW_KEY_BACKSPACE ? -1 : key;
            if (chosen != -1 && (chosen < GLFW.GLFW_KEY_SPACE || chosen > GLFW.GLFW_KEY_LAST)) return true;
            for (var entry : config.binds.entrySet()) {
                if (!entry.getKey().equals(capturing) && chosen != -1 && entry.getValue() == chosen) {
                    status = tr("Клавиша уже назначена: ", "Key already assigned: ") + featureName(entry.getKey()); return true;
                }
            }
            config.binds.put(capturing, chosen); config.save(); capturing = "";
            status = tr("Бинд сохранён", "Key saved"); return true;
        }
        if (!focus.isEmpty()) {
            if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_ENTER) { focus = ""; return true; }
            if (key == GLFW.GLFW_KEY_BACKSPACE) {
                if (focus.equals("target") && !target.isEmpty()) target = target.substring(0, target.length() - 1);
                if (focus.equals("query") && !query.isEmpty()) { query = query.substring(0, query.length() - 1); offset = 0; }
                return true;
            }
            if (key == GLFW.GLFW_KEY_V && (modifiers & GLFW.GLFW_MOD_CONTROL) != 0) {
                String pasted = MinecraftClient.getInstance().keyboard.getClipboard();
                for (char c : pasted.toCharArray()) character(c);
            }
            return true;
        }
        return false;
    }

    boolean character(char c) {
        if (confirmation.active()) return true;
        if (phrasesActive) return phrases.character(c);
        if (wordsActive) return words.character(c);
        if (teamActive && team.character(c)) return true;
        if (chatActive) return staffChat.character(c);
        if (statisticsActive && statistics.character(c)) return true;
        if (focus.equals("target") && target.length() < 16 && (c >= 'A' && c <= 'Z' || c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_')) {
            target += c; return true;
        }
        if (focus.equals("query") && query.length() < 64 && (c >= 32 && c <= 126 || c >= 1024 && c <= 1119)) {
            query += c; offset = 0; return true;
        }
        return !focus.isEmpty();
    }

    private String keyName(int key) {
        if (key < 0) return tr("Не назначено", "Unbound");
        // Bindings use physical GLFW keys; retain K even with the Russian layout active.
        if (key >= GLFW.GLFW_KEY_A && key <= GLFW.GLFW_KEY_Z || key >= GLFW.GLFW_KEY_0 && key <= GLFW.GLFW_KEY_9)
            return Character.toString((char) key);
        if (key >= GLFW.GLFW_KEY_F1 && key <= GLFW.GLFW_KEY_F25) return "F" + (key - GLFW.GLFW_KEY_F1 + 1);
        return InputUtil.Type.KEYSYM.createFromCode(key).getLocalizedText().getString().toUpperCase(Locale.ROOT);
    }
    private String tr(String ru, String en) { return config.text(ru, en); }
    private static boolean inside(float x, float y, float left, float top, float w, float h) { return x >= left && x < left + w && y >= top && y < top + h; }
    private record Hit(float x, float y, float w, float h, Runnable action) { }
}
