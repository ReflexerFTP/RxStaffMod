package dev.makcimtecak.rxgui.client;

import dev.makcimtecak.rxgui.client.feature.*;
import net.glintwein.ui.data.BorderRadius;
import net.glintwein.ui.render.command.Context;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** Team chat via RxTeam. Newest messages at the bottom; Enter sends; the server stores history. */
final class StaffChatPane {
    private static final float X = RxStyle.X, W = RxStyle.W, LIST_Y = 144, LIST_H = 396, INPUT_Y = 552;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault());
    private record Hit(float x, float y, float w, float h, Runnable action) { }
    private record Row(StaffTeam.ChatLine line, boolean head, String text) { }
    private final List<Hit> hits = new ArrayList<>();
    private Context ctx;
    private float mx, my;
    private String draft = "";
    private boolean focused = true;
    private int scroll, maximum;

    void reset() { hits.clear(); scroll = 0; focused = true; }

    void draw(Context ctx, float mx, float my) {
        this.ctx = ctx; this.mx = mx; this.my = my; hits.clear();
        StaffTeam.openChat();
        RxStyle.heading(ctx, tr("Стафф-чат", "Staff chat"), tr("Общий чат команды. Персонал без мода пишет через /sc.", "Shared team chat. Staff without the mod use /sc."));
        RxStyle.surface(ctx, X, LIST_Y, W, LIST_H);
        List<StaffTeam.ChatLine> lines = StaffTeam.chat();
        if (lines.isEmpty()) {
            RxStyle.empty(ctx, X, LIST_Y, W, LIST_H, "staffchat", tr("Сообщений пока нет", "No messages yet"),
                    tr("Напишите первым — сообщение увидит вся команда онлайн.", "Say hello — everyone on the team will see it."));
        } else drawMessages(lines);
        RxStyle.input(ctx, X, INPUT_Y, W - 130, 38, draft, tr("Сообщение команде... (Enter — отправить)", "Message the team... (Enter to send)"), focused);
        hits.add(new Hit(X, INPUT_Y, W - 130, 38, () -> focused = true));
        boolean canSend = !draft.isBlank();
        RxStyle.button(ctx, X + W - 118, INPUT_Y, 118, 38, tr("Отправить", "Send"), canSend ? RxStyle.Tone.PRIMARY : RxStyle.Tone.NORMAL,
                inside(X + W - 118, INPUT_Y, 118, 38), canSend);
        hits.add(new Hit(X + W - 118, INPUT_Y, 118, 38, this::send));
        String status = StaffTeam.chatStatus();
        if (!status.isEmpty()) RxStyle.status(ctx, status, RxStyle.WARNING);
        else RxText.line(ctx, draft.length() + " / 256", X + W - 60, RxStyle.FOOTER_Y, 60, RxStyle.CAPTION, RxStyle.SUBTLE, false);
    }

    private void drawMessages(List<StaffTeam.ChatLine> lines) {
        float textW = W - 150, size = RxStyle.BODY, step = RxText.size(size) + 7;
        List<Row> rows = new ArrayList<>();
        StaffTeam.ChatLine previous = null;
        for (StaffTeam.ChatLine line : lines) {
            boolean head = previous == null || !previous.name().equals(line.name()) || line.at() - previous.at() > 180_000;
            List<String> wrapped = RxText.wrap(line.message(), textW, size);
            for (int i = 0; i < wrapped.size(); i++) rows.add(new Row(line, head && i == 0, wrapped.get(i)));
            previous = line;
        }
        int visible = (int) ((LIST_H - 28) / step);
        maximum = Math.max(0, rows.size() - visible);
        scroll = Math.clamp(scroll, 0, maximum);
        int start = Math.max(0, rows.size() - visible - scroll);
        String me = StaffStatisticsRuntime.moderatorName();
        for (int i = 0; i < visible && start + i < rows.size(); i++) {
            Row row = rows.get(start + i);
            float y = LIST_Y + 14 + i * step;
            boolean mine = row.line().name().equalsIgnoreCase(me);
            if (row.head()) {
                int color = mine ? RxStyle.accent() : nameColor(row.line().name());
                RxText.line(ctx, row.line().name(), X + 18, y, 110, size, color, true);
                RxText.line(ctx, TIME.format(Instant.ofEpochMilli(row.line().at())), X + W - 52, y, 44, RxStyle.CAPTION, RxStyle.SUBTLE, false);
            }
            RxText.line(ctx, row.text(), X + 132, y, textW, size, RxStyle.TEXT, false);
        }
        RxStyle.scrollbar(ctx, X + W + 6, LIST_Y + 10, LIST_H - 20, maximum - scroll, maximum);
    }

    /** Stable per-name pastel so speakers are easy to tell apart. */
    private static int nameColor(String name) {
        float hue = (name.toLowerCase().hashCode() & 0xFFFF) / 65535f;
        int rgb = java.awt.Color.HSBtoRGB(hue, .38f, .98f);
        return 0xFF000000 | rgb & 0xFFFFFF;
    }

    private void send() {
        if (draft.isBlank()) return;
        if (StaffTeam.sendChat(draft)) { draft = ""; scroll = 0; }
    }

    boolean click(float x, float y) {
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (x >= h.x && x < h.x + h.w && y >= h.y && y < h.y + h.h) { h.action.run(); StaffRuntime.sound(); return true; }
        }
        return false;
    }

    boolean scroll(float x, float y, double amount) {
        if (x < X || x > X + W + 10 || y < LIST_Y || y > LIST_Y + LIST_H) return false;
        scroll = Math.clamp(scroll + (amount > 0 ? 2 : -2), 0, maximum);
        return true;
    }

    boolean key(int key, int modifiers) {
        if (!focused) return false;
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) { send(); return true; }
        if (key == GLFW.GLFW_KEY_ESCAPE) { if (draft.isEmpty()) return false; draft = ""; return true; }
        if (key == GLFW.GLFW_KEY_BACKSPACE && !draft.isEmpty()) {
            draft = (modifiers & GLFW.GLFW_MOD_CONTROL) != 0 ? draft.replaceAll("\\S+\\s*$", "") : draft.substring(0, draft.length() - 1);
            return true;
        }
        if (key == GLFW.GLFW_KEY_V && (modifiers & GLFW.GLFW_MOD_CONTROL) != 0) {
            for (char c : MinecraftClient.getInstance().keyboard.getClipboard().toCharArray()) character(c);
            return true;
        }
        return key != GLFW.GLFW_KEY_TAB;
    }

    boolean character(char c) {
        if (!focused) return false;
        if (draft.length() < 256 && c >= 32 && c != 127 && c != '§') draft += c;
        return true;
    }

    private boolean inside(float x, float y, float w, float h) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    private static String tr(String ru, String en) { return StaffConfig.get().text(ru, en); }
}
