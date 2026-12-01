package dev.makcimtecak.rxgui.client;

import java.io.IOException;
import java.io.InputStream;
import java.util.Objects;
import net.glintwein.Glintwein;
import net.glintwein.ui.render.command.Context;
import net.glintwein.ui.render.font.GigaFont;

/** Nunito distance-field atlases (soft rounded sans), shared by all screen instances. */
final class RxFonts {
    private static GigaFont regular;
    private static GigaFont medium;
    private static GigaFont semibold;
    private static GigaFont icons;

    private RxFonts() { }

    static void load() {
        if (isReady()) {
            return;
        }
        try {
            regular = loadAtlas("rx-regular-v3");
            medium = loadAtlas("rx-medium-v3");
            semibold = loadAtlas("rx-semibold-v3");
            // Lucide icons as an MTSDF atlas: crisp at every size, unlike thin GL lines.
            try { icons = loadAtlas("rx-icons"); } catch (RuntimeException missing) { icons = null; }
        } catch (RuntimeException exception) {
            dispose();
            throw exception;
        }
    }

    private static GigaFont loadAtlas(String name) {
        String path = "/assets/rxgui/fonts/" + name;
        try (InputStream json = resource(path + ".json");
             InputStream png = resource(path + ".png")) {
            return Glintwein.loadFont(json, png);
        } catch (IOException e) {
            throw new IllegalStateException("Unable to load RxStaff font: " + name, e);
        }
    }

    private static InputStream resource(String path) {
        return Objects.requireNonNull(RxFonts.class.getResourceAsStream(path), "Missing font asset: " + path);
    }

    static boolean isReady() {
        return regular != null && medium != null && semibold != null;
    }

    static GigaFont regular() {
        return regular;
    }

    static GigaFont semibold() {
        return semibold;
    }

    static GigaFont icons() {
        return icons;
    }

    static GigaFont medium() {
        return medium;
    }

    static GigaFont forText(String text, int weight) {
        // The same font metrics and weight are used for Cyrillic and Latin.
        return weight <= 400 ? regular : weight <= 500 ? medium : semibold;
    }

    static float centeredTextY(float centerY, float size) {
        // Nunito: ascender (1.011 em) minus half the cap height (0.705 em) puts capitals on the centre line.
        return centerY - 0.6585f * size;
    }

    static float trackedWidth(GigaFont font, String text, float size) {
        return font.getWidth(text, size) + size * 0.015f * Math.max(0, text.length() - 1);
    }

    static void drawTracked(Context context, GigaFont font, String text,
                            float x, float y, float size, int color) {
        // UiFontStyle.MEDIUM/SEMIBOLD use 0.015 em tracking in the reference.
        // Its supplied atlases have no kerning pairs, so drawing glyphs in turn
        // matches the original shaped pen positions without changing metrics.
        for (int index = 0; index < text.length(); index++) {
            String glyph = text.substring(index, index + 1);
            context.drawText(font, glyph, x, y, size, color);
            x += font.getWidth(glyph, size) + size * 0.015f;
        }
    }

    static void dispose() {
        if (regular != null) {
            regular.dispose();
            regular = null;
        }
        if (medium != null) {
            medium.dispose();
            medium = null;
        }
        if (semibold != null) {
            semibold.dispose();
            semibold = null;
        }
        if (icons != null) {
            icons.dispose();
            icons = null;
        }
    }
}
