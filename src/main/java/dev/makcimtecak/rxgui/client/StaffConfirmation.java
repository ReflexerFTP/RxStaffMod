package dev.makcimtecak.rxgui.client;

import dev.makcimtecak.rxgui.client.feature.*;
import net.glintwein.ui.render.command.Context;
import org.lwjgl.glfw.GLFW;

/** Keeps the selected target fixed; only a separate deliberate click dispatches the action. */
final class StaffConfirmation {
    private static final float X = RxStyle.X, W = RxStyle.W, Y = 96, H = 480, BUTTON_Y = Y + H - 72;
    private String player = "", reason = "", duration = "", evidence = "";
    private Runnable action;
    private long opened;
    boolean active() { return action != null; }
    void open(String player, String reason, String duration, String evidence, Runnable action) {
        this.player = player; this.reason = reason; this.duration = duration; this.evidence = evidence;
        this.action = action; opened = System.currentTimeMillis();
    }
    void cancel() { action = null; }
    void draw(Context ctx, float mx, float my) {
        int accent = RxStyle.accent();
        RxStyle.frame(ctx, X, Y, W, H, 14, RxStyle.SURFACE_RAISED, RxStyle.mix(RxStyle.EDGE, RxStyle.DANGER, .45f));
        RxStyle.iconTile(ctx, "warning", X + 28, Y + 28, 44, RxStyle.DANGER);
        RxText.line(ctx, tr("Подтверждение наказания", "Confirm punishment"), X + 88, Y + 30, W - 120, RxStyle.HEADING, RxStyle.TEXT, true);
        RxText.line(ctx, tr("Проверьте ник, правило и срок — команда уйдёт на сервер сразу.", "Check the player, rule and duration — the command is sent immediately."),
                X + 88, Y + 62, W - 120, RxStyle.BODY, RxStyle.MUTED, false);
        RxStyle.divider(ctx, X + 28, Y + 100, W - 56);
        RxStyle.section(ctx, tr("Игрок", "Player"), X + 28, Y + 120, 200);
        RxText.line(ctx, player, X + 28, Y + 138, 360, RxStyle.DISPLAY, RxStyle.TEXT, true);
        RxStyle.section(ctx, tr("Наказание / срок", "Punishment / duration"), X + 420, Y + 120, 300);
        RxText.line(ctx, duration, X + 420, Y + 142, W - 450, RxStyle.TITLE + 2, RxStyle.DANGER, true);
        RxStyle.section(ctx, tr("Правило", "Rule"), X + 28, Y + 194, 200);
        RxText.paragraph(ctx, reason, X + 28, Y + 212, W - 56, RxStyle.LABEL, RxStyle.TEXT, true, 3);
        if (!evidence.isBlank()) {
            RxStyle.sunken(ctx, X + 28, Y + 286, W - 56, 100);
            RxStyle.section(ctx, tr("Сообщение-доказательство", "Evidence message"), X + 44, Y + 298, 300);
            RxText.paragraph(ctx, evidence, X + 44, Y + 318, W - 88, RxStyle.BODY, RxStyle.MUTED, false, 3);
        }
        boolean ready = System.currentTimeMillis() - opened >= 250;
        RxStyle.button(ctx, X + 28, BUTTON_Y, 320, 46, tr("Подтвердить наказание", "Confirm punishment"), RxStyle.Tone.DANGER,
                inside(mx, my, X + 28, BUTTON_Y, 320, 46), ready);
        RxStyle.button(ctx, X + 360, BUTTON_Y, 200, 46, tr("Отмена  (Esc)", "Cancel  (Esc)"), RxStyle.Tone.GHOST,
                inside(mx, my, X + 360, BUTTON_Y, 200, 46), true);
    }
    boolean click(float x, float y) {
        if (!active()) return false;
        if (y >= BUTTON_Y && y < BUTTON_Y + 46) {
            if (x >= X + 360 && x < X + 560) cancel();
            else if (x >= X + 28 && x < X + 348 && System.currentTimeMillis() - opened >= 250) {
                Runnable pending = action; cancel(); pending.run();
            }
        }
        return true;
    }
    boolean key(int key) { if (!active()) return false; if (key == GLFW.GLFW_KEY_ESCAPE) cancel(); return true; }
    private static boolean inside(float mx, float my, float x, float y, float w, float h) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    private String tr(String ru, String en) { return StaffConfig.get().text(ru, en); }
}
