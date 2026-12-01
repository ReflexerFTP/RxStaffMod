package dev.makcimtecak.rxgui.client;

import dev.makcimtecak.rxgui.client.feature.*;
import net.glintwein.ui.data.BorderRadius;
import net.glintwein.ui.render.command.Context;
import net.glintwein.ui.render.command.DrawRectBuilder;

import java.util.HashMap;
import java.util.Map;

/**
 * Single source of design tokens and controls. Dark minimalism: a solid black panel, near-black opaque cards with
 * hairline borders, one accent colour. Only the accent changes at runtime.
 */
final class RxStyle {
    // Colour tokens (assigned by applyMode; never cache them in static finals elsewhere)
    static int BACKGROUND, SURFACE, SURFACE_RAISED, SURFACE_SUNKEN, INK;
    static int TEXT, MUTED, SUBTLE;
    static int BORDER, BORDER_STRONG, DIVIDER, HIGHLIGHT;
    /** Opaque hairline colours for {@link #frame}: the outline shader draws a heavy halo on black, so borders are rects. */
    static int EDGE, EDGE_STRONG;
    static int SUCCESS, WARNING, DANGER;
    // Type scale
    static final float CAPTION = 10, SMALL = 11, BODY = 12, LABEL = 13.5f, TITLE = 16, HEADING = 22, DISPLAY = 28;
    // Content column shared by every pane
    static final float X = 204, W = 796, FOOTER_Y = 598;

    private static final class Animation {
        float value;
        long touched;
        Animation(float value) { this.value = value; }
    }
    private static final Map<Long, Animation> EASE = new HashMap<>();
    private static long frame = System.nanoTime(), lastPrune;
    private static float frameDelta;
    private static int frameAccent;
    private static boolean light;

    static { applyMode(); }

    private RxStyle() { }

    private static void applyMode() {
        light = false;
        BACKGROUND = 0xFF000000; SURFACE = 0xFF0D0D0F; SURFACE_RAISED = 0xFF17171A; SURFACE_SUNKEN = 0xFF080809; INK = 0xFFFFFFFF;
        TEXT = 0xFFEDEDF0; MUTED = 0xFF9C9CA5; SUBTLE = 0xFF66666F;
        SUCCESS = 0xFF4ADE80; WARNING = 0xFFF5BD5F; DANGER = 0xFFF2727B;
        BORDER = ink(0x10); BORDER_STRONG = ink(0x22); DIVIDER = ink(0x0E); HIGHLIGHT = 0;
        EDGE = 0xFF19191C; EDGE_STRONG = 0xFF26262B;
    }

    /** Call once per frame before drawing; keeps the accent stable within a frame and advances animations. */
    static void beginFrame() {
        long now = System.nanoTime();
        frameDelta = Math.min((now - frame) / 1_000_000_000f, .1f);
        frame = now;
        applyMode();
        frameAccent = StaffTheme.fromId(StaffConfig.get().theme).accent(System.currentTimeMillis());
        if (now - lastPrune > 2_000_000_000L) {
            lastPrune = now;
            EASE.values().removeIf(state -> now - state.touched > 2_000_000_000L);
        }
    }

    static boolean light() { return light; }
    static int accent() { return frameAccent == 0 ? StaffTheme.fromId(StaffConfig.get().theme).accent(System.currentTimeMillis()) : frameAccent; }
    static int alpha(int color, int opacity) { return color & 0xffffff | Math.clamp(opacity, 0, 255) << 24; }
    /** Foreground overlay: white on the dark theme, black on the light one. */
    static int ink(int opacity) { return alpha(light ? 0x000000 : 0xFFFFFF, opacity); }
    /** Readable text colour on a solid fill of {@code color}. */
    static int onColor(int color) {
        double luminance = .2126 * (color >> 16 & 255) + .7152 * (color >> 8 & 255) + .0722 * (color & 255);
        return luminance > 150 ? 0xFF111113 : 0xFFFFFFFF;
    }
    static int mix(int from, int to, float amount) {
        float t = Math.clamp(amount, 0, 1);
        int a = Math.round((from >>> 24) + ((to >>> 24) - (from >>> 24)) * t);
        int r = Math.round((from >> 16 & 255) + ((to >> 16 & 255) - (from >> 16 & 255)) * t);
        int g = Math.round((from >> 8 & 255) + ((to >> 8 & 255) - (from >> 8 & 255)) * t);
        int b = Math.round((from & 255) + ((to & 255) - (from & 255)) * t);
        return a << 24 | r << 16 | g << 8 | b;
    }

    /** Smoothly approaches {@code target} for a control identified by its rectangle. */
    static float ease(float x, float y, float w, float target) {
        long key = (long) Math.round(x * 4) << 40 ^ (long) Math.round(y * 4) << 20 ^ Math.round(w * 4);
        Animation state = EASE.computeIfAbsent(key, k -> new Animation(target));
        state.value += (target - state.value) * (1 - (float) Math.exp(-frameDelta * 18));
        state.touched = frame;
        return state.value;
    }

    static float radius() { return 12; }
    static float controlRadius() { return 9; }

    /** Rounded fill inside a 1px opaque border, both within the given bounds. */
    static void frame(Context ctx, float x, float y, float w, float h, float radius, int fill, int edge) {
        ctx.drawRect(x, y, w, h, new BorderRadius(radius), edge);
        ctx.drawRect(x + 1, y + 1, w - 2, h - 2, new BorderRadius(Math.max(0, radius - 1)), fill);
    }

    static void surface(Context ctx, float x, float y, float w, float h) {
        frame(ctx, x, y, w, h, radius(), SURFACE, EDGE);
    }
    static void raised(Context ctx, float x, float y, float w, float h) {
        ctx.drawRect(DrawRectBuilder.fromXYWH(x, y, w, h).radius(radius()).color(SURFACE_RAISED));
    }
    static void sunken(Context ctx, float x, float y, float w, float h) {
        frame(ctx, x, y, w, h, controlRadius(), SURFACE_SUNKEN, EDGE);
    }
    /** "Active" card: same surface, stronger border in the accent colour. */
    static void tinted(Context ctx, float x, float y, float w, float h, int accent) {
        frame(ctx, x, y, w, h, radius(), mix(SURFACE, accent, .08f), mix(EDGE, accent, .28f));
    }
    /** A card whose border and fill follow the pointer smoothly; returns whether it is hovered. */
    static boolean hoverCard(Context ctx, float x, float y, float w, float h, boolean hover, boolean active) {
        float amount = ease(x, y, w, hover ? 1 : 0);
        frame(ctx, x, y, w, h, radius(), mix(SURFACE, SURFACE_RAISED, amount), active ? mix(EDGE, accent(), .6f) : mix(EDGE, EDGE_STRONG, amount));
        return hover;
    }
    static void divider(Context ctx, float x, float y, float w) { ctx.drawRect(x, y, w, 1, DIVIDER); }

    enum Tone { NORMAL, PRIMARY, DANGER, GHOST }

    static void button(Context ctx, float x, float y, float w, float h, String label, boolean selected, boolean hover) {
        button(ctx, x, y, w, h, label, selected ? Tone.PRIMARY : Tone.NORMAL, hover, true);
    }

    static void button(Context ctx, float x, float y, float w, float h, String label, Tone tone, boolean hover, boolean enabled) {
        float amount = ease(x, y, w, hover && enabled ? 1 : 0);
        int fill, color;
        switch (tone) {
            case PRIMARY -> {
                int accent = accent();
                fill = mix(accent, mix(accent, ink(255), .5f), amount * .18f);
                color = onColor(accent);
            }
            case DANGER -> {
                fill = mix(DANGER, ink(255), amount * .1f);
                color = 0xFFFFFFFF;
            }
            case GHOST -> {
                fill = mix(BACKGROUND, SURFACE_RAISED, amount);
                color = mix(MUTED, TEXT, amount);
            }
            default -> {
                fill = mix(SURFACE_RAISED, mix(SURFACE_RAISED, ink(255), .06f), amount);
                color = mix(MUTED, TEXT, .35f + .65f * amount);
            }
        }
        if (!enabled) { fill = SURFACE_SUNKEN; color = SUBTLE; }
        if (tone == Tone.GHOST) frame(ctx, x, y, w, h, controlRadius(), fill, mix(EDGE, EDGE_STRONG, amount));
        else ctx.drawRect(DrawRectBuilder.fromXYWH(x, y, w, h).radius(controlRadius()).color(fill));
        float size = h < 29 ? SMALL : BODY;
        float padding = w < 60 ? 6 : 12;
        String fitted = RxText.fit(label, w - 2 * padding, size);
        float textX = x + (w - RxText.width(fitted, size)) / 2;
        RxText.line(ctx, fitted, textX, RxFonts.centeredTextY(y + h / 2, RxText.size(size)), w - (textX - x), size, color,
                tone == Tone.PRIMARY || tone == Tone.DANGER);
    }

    /** Icon-only square button (theme switch, close, pager arrows). */
    static void iconButton(Context ctx, String icon, float x, float y, float size, boolean hover, boolean active) {
        float amount = ease(x, y, size, hover || active ? 1 : 0);
        if (amount > .01f) ctx.drawRect(x, y, size, size, new BorderRadius(controlRadius()), ink(Math.round((active ? 16 : 10) * amount)));
        float icon16 = Math.min(18, size * .5f);
        RxIcon.draw(ctx, icon, x + (size - icon16) / 2, y + (size - icon16) / 2, icon16, mix(MUTED, TEXT, amount));
    }

    static void input(Context ctx, float x, float y, float w, float h, String value, boolean active) {
        input(ctx, x, y, w, h, value, "", active);
    }

    /** Placeholder is visibly dimmer than a value; the caret sits after the text instead of shifting it. */
    static void input(Context ctx, float x, float y, float w, float h, String value, String placeholder, boolean active) {
        float amount = ease(x, y, w, active ? 1 : 0);
        frame(ctx, x, y, w, h, controlRadius(), SURFACE_SUNKEN, mix(EDGE, mix(EDGE, accent(), .75f), amount));
        float size = h < 32 ? SMALL + .5f : BODY;
        float textY = RxFonts.centeredTextY(y + h / 2, RxText.size(size));
        boolean empty = value == null || value.isEmpty();
        String shown = empty ? placeholder : value;
        // Long values scroll left so the caret stays visible.
        float limit = w - 28;
        if (!empty && RxText.width(shown, size) > limit) {
            int start = 0;
            while (start < shown.length() - 1 && RxText.width("..." + shown.substring(start), size) > limit) start++;
            shown = "..." + shown.substring(start);
        }
        RxText.line(ctx, shown, x + 13, textY, limit, size, empty ? SUBTLE : TEXT, false);
        if (active && System.currentTimeMillis() % 1000 < 560) {
            float caret = x + 13 + (empty ? 0 : Math.min(limit, RxText.width(shown, size))) + 1;
            ctx.drawRect(caret, y + h / 2 - RxText.size(size) * .62f, 1.4f, RxText.size(size) * 1.24f, TEXT);
        }
    }

    /** Quiet square with the icon; the accent is only a colour on the glyph. */
    static void iconTile(Context ctx, String name, float x, float y, float size, int accent) {
        ctx.drawRect(DrawRectBuilder.fromXYWH(x, y, size, size).radius(Math.min(10, size * .28f)).color(mix(SURFACE, accent, .14f)));
        float icon = size * .5f;
        RxIcon.draw(ctx, name, x + (size - icon) / 2, y + (size - icon) / 2, icon, accent);
    }

    /** Pill with a faint fill; width adapts to the text unless a minimum is given. */
    static float badge(Context ctx, String text, float x, float y, float minWidth, int color) {
        float w = Math.max(minWidth, RxText.width(RxText.safe(text), CAPTION) + 16);
        frame(ctx, x, y, w, 20, 10, mix(SURFACE, color, .12f), mix(EDGE, color, .4f));
        float textX = x + (w - RxText.width(RxText.fit(text, w - 12, CAPTION), CAPTION)) / 2;
        RxText.line(ctx, text, textX, RxFonts.centeredTextY(y + 10, RxText.size(CAPTION)), w - (textX - x), CAPTION, color, true);
        return w;
    }

    static void heading(Context ctx, String title, String description) {
        RxText.line(ctx, title, X, 72, W, HEADING, TEXT, true);
        RxText.line(ctx, description, X, 106, W, BODY, MUTED, false);
    }

    /** Small caps section label used above groups of controls. */
    static void section(Context ctx, String label, float x, float y, float w) {
        RxText.line(ctx, label.toUpperCase(java.util.Locale.ROOT), x, y, w, CAPTION, SUBTLE, true);
    }

    static void toggle(Context ctx, float x, float y, boolean on) {
        float t = ease(x, y, 40, on ? 1 : 0);
        int accent = accent();
        ctx.drawRect(DrawRectBuilder.fromXYWH(x, y, 40, 22).radius(11).color(mix(ink(light ? 30 : 34), accent, t)));
        ctx.drawRect(x + 3 + 18 * t, y + 3, 16, 16, new BorderRadius(8), mix(light ? 0xFFFFFFFF : 0xFFB8B8BF, onColor(accent) == 0xFFFFFFFF ? 0xFFFFFFFF : 0xFF111113, t));
    }

    static void scrollbar(Context ctx, float x, float y, float height, int offset, int maximum) {
        if (maximum <= 0) return;
        float thumb = Math.max(24, height / (maximum + 1));
        ctx.drawRect(x, y + (height - thumb) * offset / maximum, 3, thumb, new BorderRadius(1.5f), ink(70));
    }

    /** Metric card: caption, large value, optional icon and hint. */
    static void metric(Context ctx, float x, float y, float w, float h, String caption, String value, String icon, String hint) {
        surface(ctx, x, y, w, h);
        if (icon != null) RxIcon.draw(ctx, icon, x + w - 34, y + 18, 16, SUBTLE);
        RxText.line(ctx, caption, x + 18, y + 18, w - 64, SMALL + .5f, MUTED, false);
        // Value sits under the caption; the hint is pinned to the bottom with its own breathing room.
        RxText.line(ctx, value, x + 18, y + 38, w - 36, DISPLAY, TEXT, true);
        if (hint != null && !hint.isEmpty()) RxText.line(ctx, hint, x + 18, y + h - 22, w - 36, CAPTION, SUBTLE, false);
    }

    /** Centered icon, title and explanation for lists with nothing to show. */
    static void empty(Context ctx, float x, float y, float w, float h, String icon, String title, String body) {
        float cy = y + h / 2 - 44;
        RxIcon.draw(ctx, icon, x + w / 2 - 14, cy, 28, SUBTLE);
        float tw = RxText.width(RxText.fit(title, w - 40, TITLE), TITLE);
        RxText.line(ctx, title, x + (w - tw) / 2, cy + 44, w - 40, TITLE, TEXT, true);
        java.util.List<String> lines = RxText.wrap(body, Math.min(w - 60, 460), BODY);
        for (int i = 0; i < Math.min(3, lines.size()); i++) {
            float lw = RxText.width(lines.get(i), BODY);
            RxText.line(ctx, lines.get(i), x + (w - lw) / 2, cy + 72 + i * (RxText.size(BODY) + 5), w - 40, BODY, MUTED, false);
        }
    }

    /** Status line shared by panes; one position for every page. */
    static void status(Context ctx, String text, int color) {
        if (text == null || text.isEmpty()) return;
        ctx.drawRect(X, FOOTER_Y + 4, 6, 6, new BorderRadius(3), color);
        RxText.line(ctx, text, X + 14, FOOTER_Y, W - 14, SMALL, mix(color, TEXT, .4f), false);
    }
}
