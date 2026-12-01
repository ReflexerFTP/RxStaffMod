package dev.makcimtecak.rxgui.client;

import dev.makcimtecak.rxgui.client.feature.*;
import net.glintwein.ui.data.BorderRadius;
import net.glintwein.ui.render.command.Context;
import net.minecraft.client.MinecraftClient;

import java.util.List;

/** Short-lived top-right notices (new reports). Same native overlay approach as {@link StaffCheckHud}. */
final class StaffToasts {
    private static final Context CANVAS = new Context();
    static final float W = 330, H = 64;
    private StaffToasts() { }

    static boolean visible() {
        MinecraftClient c = MinecraftClient.getInstance();
        return StaffRuntime.allowed() && !c.options.hudHidden && RxFonts.isReady() && !StaffTeam.toasts().isEmpty()
                && !(c.currentScreen instanceof RxStaffScreen);
    }

    static void render() {
        MinecraftClient client = MinecraftClient.getInstance();
        RxStyle.beginFrame();
        float scale = StaffCheckHud.scale(client);
        float sw = client.getWindow().getFramebufferWidth() / scale, sh = client.getWindow().getFramebufferHeight() / scale;
        float[] at = position(sw, sh);
        // A stack placed in the lower half grows upwards so it stays on screen.
        float step = at[1] > sh / 2 ? -(H + 10) : H + 10;
        CANVAS.pose().scale(scale);
        List<StaffTeam.Toast> toasts = StaffTeam.toasts();
        long now = System.currentTimeMillis();
        for (int i = 0; i < toasts.size(); i++) {
            StaffTeam.Toast toast = toasts.get(toasts.size() - 1 - i);
            float age = (now - toast.createdAt()) / 1000f;
            float in = Math.clamp(age / .25f, 0, 1), out = Math.clamp((6.5f - age) / .4f, 0, 1);
            float t = Math.min(in, out);
            float x = at[0] + (1 - in) * 40, y = at[1] + i * step;
            CANVAS.pushOpacity(t);
            draw(CANVAS, toast, x, y);
            CANVAS.popOpacity();
        }
        CANVAS.execute();
    }

    /** Top-left of the newest notice: the dragged position or the default top-right corner, below a top-right HUD. */
    static float[] position(float sw, float sh) {
        StaffConfig config = StaffConfig.get();
        if (config.toastX >= 0 && config.toastY >= 0) return new float[]{config.toastX * Math.max(0, sw - W), config.toastY * Math.max(0, sh - H)};
        boolean hudTopRight = config.checkHudEnabled && config.hudX < 0 && config.checkHudCorner == 1 && StaffLiveData.check() != null;
        return new float[]{sw - W - 24, hudTopRight ? 160 : 28};
    }

    static void draw(Context c, StaffTeam.Toast toast, float x, float y) {
        int accent = RxStyle.accent();
        RxStyle.frame(c, x, y, W, H, 12, RxStyle.SURFACE, RxStyle.EDGE_STRONG);
        c.drawRect(x, y + 12, 3, H - 24, new BorderRadius(1.5f), accent);
        RxStyle.iconTile(c, toast.icon(), x + 16, y + 14, 36, accent);
        RxText.line(c, toast.title(), x + 64, y + 15, W - 80, 12.5f, RxStyle.TEXT, true);
        RxText.line(c, toast.body(), x + 64, y + 37, W - 80, 10.5f, RxStyle.MUTED, false);
    }
}
