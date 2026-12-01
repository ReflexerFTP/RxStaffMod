package dev.makcimtecak.rxgui.client;

import dev.makcimtecak.rxgui.client.feature.*;
import net.glintwein.ui.render.command.Context;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;
import java.util.*;

/** Check phrases: one click sends a template to the checked player; templates are edited in place. */
final class StaffPhrasesPane {
    private static final float X = RxStyle.X, W = RxStyle.W, LIST_Y = 236, ROW = 52, ROW_STEP = 58;
    private static final int VISIBLE = 5;
    private final StaffPhrases phrases = StaffPhrases.get();
    private final Runnable back;
    private final List<Hit> hits = new ArrayList<>();
    private Context ctx;
    private float mx, my;
    private int offset;
    private String target = "", draft = "", command = "", focus = "", status = "";
    private boolean statusError;
    private record Hit(float x, float y, float w, float h, Runnable action) { }

    StaffPhrasesPane(Runnable back) { this.back = back; }

    /** Opens with the player under check, or with the given name (e.g. from a report card). */
    void reset(String player) {
        StaffLiveData.Check check = StaffLiveData.check();
        target = player != null && !player.isEmpty() ? player : check == null ? "" : check.player();
        draft = status = focus = "";
        command = phrases.command();
        offset = 0;
        hits.clear();
    }

    void draw(Context canvas, float mouseX, float mouseY) {
        ctx = canvas; mx = mouseX; my = mouseY; hits.clear();
        RxStyle.heading(ctx, tr("Фразы для проверки", "Check phrases"),
                tr("Нажми \"Отправить\", и фраза уйдёт игроку в личные сообщения.", "Press Send and the phrase goes to the player as a private message."));
        button(X + W - 135, 83, 135, 31, tr("Назад", "Back"), false, back);

        RxStyle.section(ctx, tr("Кому", "Recipient"), X, 148, 260);
        input(X, 166, 260, 38, "target", target, tr("Ник игрока", "Player name"));
        RxStyle.section(ctx, tr("Как отправлять", "How to send"), X + 276, 148, 300);
        input(X + 276, 166, W - 276 - 152, 38, "command", command, StaffPhrases.DEFAULT_COMMAND);
        button(X + W - 140, 166, 140, 38, tr("Сохранить", "Save"), false, this::saveCommand);
        RxText.line(ctx, tr("В фразах работают {player} (ник), {time} (сколько осталось) и {me} (твой ник).",
                "Phrases understand {player} (name), {time} (time left) and {me} (your name)."), X, 212, W, RxStyle.SMALL, RxStyle.SUBTLE, false);

        List<String> list = phrases.list();
        offset = Math.clamp(offset, 0, Math.max(0, list.size() - VISIBLE));
        if (list.isEmpty()) RxStyle.empty(ctx, X, LIST_Y, W, ROW_STEP * VISIBLE - 6, "chat", tr("Фраз пока нет", "No phrases yet"),
                tr("Добавь фразу в поле ниже или верни стандартный набор.", "Add a phrase below or restore the default set."));
        for (int i = offset; i < Math.min(list.size(), offset + VISIBLE); i++) row(i, list.get(i), LIST_Y + (i - offset) * ROW_STEP);

        float addY = LIST_Y + ROW_STEP * VISIBLE + 4;
        input(X, addY, W - 212, 38, "draft", draft, tr("Новая фраза, например: Осталось {time}, поторопитесь.", "New phrase, e.g. {time} left, please hurry."));
        button(X + W - 196, addY, 196, 38, tr("Добавить фразу", "Add phrase"), true, this::add);

        float footY = addY + 52;
        String info = status.isEmpty()
                ? (list.isEmpty() ? "0" : (offset + 1) + "–" + Math.min(list.size(), offset + VISIBLE) + " / " + list.size()) + tr("   Колесо мыши листает список", "   Scroll to see more")
                : status;
        RxText.line(ctx, info, X, footY + 6, W - 200, RxStyle.SMALL, status.isEmpty() ? RxStyle.SUBTLE : statusError ? RxStyle.DANGER : RxStyle.SUCCESS, false);
        RxStyle.button(ctx, X + W - 188, footY, 188, 28, tr("Вернуть стандартные", "Restore defaults"), RxStyle.Tone.GHOST, inside(mx, my, X + W - 188, footY, 188, 28), true);
        hits.add(new Hit(X + W - 188, footY, 188, 28, () -> {
            boolean saved = phrases.restoreDefaults();
            command = phrases.command();
            report(saved, tr("Стандартные фразы восстановлены", "Default phrases restored"));
        }));
    }

    private void row(int index, String phrase, float y) {
        boolean hover = inside(mx, my, X, y, W, ROW);
        RxStyle.hoverCard(ctx, X, y, W, ROW, hover, false);
        String preview = StaffPhrases.fill(phrase, target.isEmpty() ? tr("ник", "name") : target);
        RxText.paragraph(ctx, preview, X + 16, y + 9, W - 200, RxStyle.BODY, RxStyle.TEXT, false, 2);
        button(X + W - 172, y + 11, 120, 30, tr("Отправить", "Send"), true, () -> send(phrase));
        boolean del = inside(mx, my, X + W - 44, y + 11, 30, 30);
        RxStyle.iconButton(ctx, "close", X + W - 44, y + 11, 30, del, false);
        hits.add(new Hit(X + W - 44, y + 11, 30, 30, () -> report(phrases.remove(index), tr("Фраза удалена", "Phrase removed"))));
    }

    private void send(String phrase) {
        if (!target.matches("[A-Za-z0-9_]{3,16}")) { focus = "target"; error(tr("Укажи ник игрока: 3–16 латинских букв, цифр или _.", "Enter the player's name: 3–16 Latin letters, digits or _.")); return; }
        if (phrases.send(phrase, target)) report(true, tr("Отправлено ", "Sent to ") + target);
        else error(tr("Не отправлено: проверь подключение к серверу и длину фразы.", "Not sent: check the server connection and the phrase length."));
    }
    private void add() {
        if (phrases.add(draft)) { draft = ""; report(true, tr("Фраза добавлена", "Phrase added")); offset = Integer.MAX_VALUE; }
        else error(phrases.list().size() >= StaffPhrases.LIMIT ? tr("Максимум 40 фраз.", "At most 40 phrases.")
                : tr("Фраза пустая или уже есть в списке.", "The phrase is empty or already listed."));
    }
    private void saveCommand() {
        if (phrases.command(command)) { command = phrases.command(); report(true, tr("Команда сохранена", "Command saved")); }
        else error(tr("В команде должны быть {player} и {text}, например: msg {player} {text}", "The command needs {player} and {text}, e.g. msg {player} {text}"));
    }
    private void report(boolean ok, String text) { if (ok) { status = text; statusError = false; } else error(tr("Не удалось сохранить фразы", "Could not save phrases")); }
    private void error(String text) { status = text; statusError = true; }

    boolean click(float x, float y) {
        for (int i = hits.size() - 1; i >= 0; i--) { Hit h = hits.get(i); if (inside(x, y, h.x, h.y, h.w, h.h)) { h.action.run(); return true; } }
        focus = "";
        return false;
    }
    boolean scroll(float x, float y, double amount) {
        if (!inside(x, y, X, LIST_Y, W, ROW_STEP * VISIBLE)) return false;
        offset = Math.max(0, offset + (amount > 0 ? -1 : amount < 0 ? 1 : 0));
        return true;
    }
    boolean key(int key, int modifiers) {
        if (key == GLFW.GLFW_KEY_ESCAPE) { if (!focus.isEmpty()) focus = ""; else back.run(); return true; }
        if (focus.isEmpty()) return false;
        boolean ctrl = (modifiers & GLFW.GLFW_MOD_CONTROL) != 0;
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            switch (focus) { case "draft" -> add(); case "command" -> saveCommand(); default -> focus = ""; }
            return true;
        }
        if (key == GLFW.GLFW_KEY_BACKSPACE || key == GLFW.GLFW_KEY_DELETE) {
            String value = value();
            set(ctrl || value.isEmpty() ? "" : value.substring(0, value.offsetByCodePoints(value.length(), -1)));
            return true;
        }
        if (key == GLFW.GLFW_KEY_TAB) { focus = focus.equals("target") ? "draft" : "target"; return true; }
        if (ctrl && key == GLFW.GLFW_KEY_V) {
            String pasted = MinecraftClient.getInstance().keyboard.getClipboard();
            for (int i = 0; i < Math.min(StaffPhrases.MAX_LENGTH, pasted.length()); i++) character(pasted.charAt(i));
            return true;
        }
        return true;
    }
    boolean character(char c) {
        if (focus.isEmpty()) return false;
        if (c < 32 || c == '§') return true;
        String value = value();
        int max = focus.equals("target") ? 16 : focus.equals("command") ? 64 : StaffPhrases.MAX_LENGTH;
        if (focus.equals("target") && !(Character.isLetterOrDigit(c) && c < 128 || c == '_')) return true;
        if (value.length() < max) set(value + c);
        return true;
    }
    private String value() { return switch (focus) { case "target" -> target; case "command" -> command; default -> draft; }; }
    private void set(String value) {
        switch (focus) { case "target" -> target = value; case "command" -> command = value; default -> draft = value; }
    }

    private void input(float x, float y, float w, float h, String id, String value, String placeholder) {
        RxStyle.input(ctx, x, y, w, h, value, placeholder, focus.equals(id));
        hits.add(new Hit(x, y, w, h, () -> focus = id));
    }
    private void button(float x, float y, float w, float h, String title, boolean primary, Runnable action) {
        RxStyle.button(ctx, x, y, w, h, title, primary, inside(mx, my, x, y, w, h));
        hits.add(new Hit(x, y, w, h, action));
    }
    private static boolean inside(float x, float y, float left, float top, float w, float h) { return x >= left && x < left + w && y >= top && y < top + h; }
    private static String tr(String ru, String en) { return StaffConfig.get().text(ru, en); }
}
