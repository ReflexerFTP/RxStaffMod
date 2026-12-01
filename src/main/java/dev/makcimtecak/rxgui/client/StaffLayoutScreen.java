package dev.makcimtecak.rxgui.client;

import dev.makcimtecak.rxgui.client.feature.*;
import net.glintwein.ui.data.BorderRadius;
import net.glintwein.ui.render.command.Context;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/** Drag the check HUD and the report notices to any place on screen; positions are saved as a share of the screen. */
public final class StaffLayoutScreen extends Screen {
    private enum Part { NONE, HUD, TOASTS }
    private final Context canvas = new Context();
    private Part dragging = Part.NONE;
    private float grabX, grabY;
    private boolean saved;

    public StaffLayoutScreen() { super(Text.literal("RxStaff HUD")); }

    @Override
    public void render(DrawContext graphics, int mouseX, int mouseY, float delta) {
        if (!RxFonts.isReady() || client == null) return;
        graphics.draw();
        RxStyle.beginFrame();
        float scale = StaffCheckHud.scale(client);
        float sw = sw(), sh = sh(), mx = unit(mouseX), my = unit(mouseY);
        canvas.pose().scale(scale);
        canvas.drawRect(0, 0, sw, sh, new BorderRadius(0), 0x66000000);
        float[] hud = StaffCheckHud.position(sw, sh), toast = StaffToasts.position(sw, sh);
        boolean overHud = dragging == Part.HUD || dragging == Part.NONE && inside(mx, my, hud[0], hud[1], StaffCheckHud.W, StaffCheckHud.H);
        boolean overToast = dragging == Part.TOASTS || dragging == Part.NONE && !overHud && inside(mx, my, toast[0], toast[1], StaffToasts.W, StaffToasts.H);
        part(hud[0], hud[1], StaffCheckHud.W, StaffCheckHud.H, "HUD проверки", overHud);
        StaffCheckHud.draw(canvas, hud[0], hud[1], "Cheater_228", 9 * 60_000 + 41_000, 15 * 60_000, true);
        part(toast[0], toast[1], StaffToasts.W, StaffToasts.H, "Уведомления о жалобах", overToast);
        StaffToasts.draw(canvas, new StaffTeam.Toast("reports", "Новая жалоба", "Cheater_228: читы", System.currentTimeMillis()), toast[0], toast[1]);

        float cw = 470, ch = 150, cx = (sw - cw) / 2, cy = cardY(sw, sh, hud, toast);
        RxStyle.frame(canvas, cx, cy, cw, ch, 16, RxStyle.BACKGROUND, RxStyle.EDGE_STRONG);
        RxText.line(canvas, "Расположение HUD", cx + 24, cy + 22, cw - 48, RxStyle.TITLE, RxStyle.TEXT, true);
        RxText.paragraph(canvas, "Перетащи HUD проверки и уведомления мышью. Положение сохранится для любого размера окна.",
                cx + 24, cy + 50, cw - 48, RxStyle.SMALL, RxStyle.MUTED, false, 2);
        RxStyle.button(canvas, cx + 24, cy + ch - 52, 200, 32, "Готово", RxStyle.Tone.PRIMARY, inside(mx, my, cx + 24, cy + ch - 52, 200, 32), true);
        RxStyle.button(canvas, cx + cw - 224, cy + ch - 52, 200, 32, "По умолчанию", RxStyle.Tone.GHOST, inside(mx, my, cx + cw - 224, cy + ch - 52, 200, 32), true);
        canvas.execute();
    }

    /** The help card sits in the middle unless an element is there; then at the top or the bottom. */
    private static float cardY(float sw, float sh, float[] hud, float[] toast) {
        float cw = 470, ch = 150, cx = (sw - cw) / 2;
        for (float y : new float[]{(sh - ch) / 2, 40, sh - ch - 40}) {
            boolean clear = !overlaps(cx, y, cw, ch, hud[0], hud[1], StaffCheckHud.W, StaffCheckHud.H)
                    && !overlaps(cx, y, cw, ch, toast[0], toast[1], StaffToasts.W, StaffToasts.H);
            if (clear) return y;
        }
        return (sh - ch) / 2;
    }
    private static boolean overlaps(float ax, float ay, float aw, float ah, float bx, float by, float bw, float bh) {
        return ax < bx + bw + 30 && bx < ax + aw + 30 && ay < by + bh + 30 && by < ay + ah + 30;
    }

    /** Accent rim behind a draggable element (the element itself is opaque) and its caption. */
    private void part(float x, float y, float w, float h, String label, boolean active) {
        int accent = RxStyle.accent();
        canvas.drawRect(x - 3, y - 3, w + 6, h + 6, new BorderRadius(15), active ? accent : RxStyle.alpha(accent, 0x70));
        float lw = RxText.width(label, 10) + 18;
        float ly = y > 30 ? y - 26 : y + h + 8;
        canvas.drawRect(x, ly, lw, 20, new BorderRadius(10), RxStyle.alpha(accent, active ? 0xFF : 0xB0));
        RxText.line(canvas, label, x + 9, RxFonts.centeredTextY(ly + 10, RxText.size(10)), lw, 10, RxStyle.onColor(accent), true);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return super.mouseClicked(mouseX, mouseY, button);
        float mx = unit(mouseX), my = unit(mouseY), sw = sw(), sh = sh();
        float[] hud = StaffCheckHud.position(sw, sh), toast = StaffToasts.position(sw, sh);
        float cw = 470, ch = 150, cx = (sw - cw) / 2, cy = cardY(sw, sh, hud, toast);
        if (inside(mx, my, cx + 24, cy + ch - 52, 200, 32)) { StaffRuntime.sound(); close(); return true; }
        if (inside(mx, my, cx + cw - 224, cy + ch - 52, 200, 32)) {
            StaffConfig config = StaffConfig.get();
            config.hudX = config.hudY = config.toastX = config.toastY = -1;
            config.checkHudCorner = 0;
            StaffRuntime.sound();
            return true;
        }
        if (inside(mx, my, hud[0], hud[1], StaffCheckHud.W, StaffCheckHud.H)) { dragging = Part.HUD; grabX = mx - hud[0]; grabY = my - hud[1]; }
        else if (inside(mx, my, toast[0], toast[1], StaffToasts.W, StaffToasts.H)) { dragging = Part.TOASTS; grabX = mx - toast[0]; grabY = my - toast[1]; }
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (dragging == Part.NONE) return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
        float sw = sw(), sh = sh(), x = unit(mouseX) - grabX, y = unit(mouseY) - grabY;
        StaffConfig config = StaffConfig.get();
        if (dragging == Part.HUD) {
            config.hudX = share(x, sw - StaffCheckHud.W); config.hudY = share(y, sh - StaffCheckHud.H);
        } else {
            config.toastX = share(x, sw - StaffToasts.W); config.toastY = share(y, sh - StaffToasts.H);
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        dragging = Part.NONE;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) { close(); return true; }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    /** Saves and returns to the Appearance page. */
    @Override
    public void close() {
        if (!saved) { saved = true; StaffConfig.get().save(); }
        if (client != null) client.setScreen(RxStaffScreen.category("Visuals"));
    }

    @Override public void removed() { canvas.reset(); if (!saved) { saved = true; StaffConfig.get().save(); } }
    @Override public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) { }
    @Override public boolean shouldPause() { return false; }

    private float unit(double guiCoordinate) {
        return (float) (guiCoordinate * client.getWindow().getScaleFactor() / StaffCheckHud.scale(client));
    }
    private float sw() { return client.getWindow().getFramebufferWidth() / StaffCheckHud.scale(client); }
    private float sh() { return client.getWindow().getFramebufferHeight() / StaffCheckHud.scale(client); }
    private static float share(float value, float free) { return free <= 0 ? 0 : Math.clamp(value / free, 0, 1); }
    private static boolean inside(float x, float y, float left, float top, float w, float h) { return x >= left && x < left + w && y >= top && y < top + h; }
}
