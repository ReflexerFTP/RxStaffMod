package dev.makcimtecak.rxgui.client.feature;

import java.util.Locale;

/** ARGB accents. Mono (the default) follows the light/dark mode: white on dark, black on light. Spectrum cycles hues. */
public enum StaffTheme {
    MONO("mono", "Монохром", "Monochrome", 0xFFF2F2F3, 0xFF141416),
    VIOLET("violet", "Фиалка", "Violet", 0xFF9C7BFF, 0xFF6D4AE0),
    OCEAN("ocean", "Океан", "Ocean", 0xFF5AB2F5, 0xFF1F7BC8),
    ROSE("rose", "Роза", "Rose", 0xFFF28BB8, 0xFFD24A86),
    MINT("mint", "Мята", "Mint", 0xFF5FD9B2, 0xFF1E9E78),
    SPECTRUM("spectrum", "Спектр RGB", "RGB spectrum", 0xFF9566FF, 0xFF65CBF3);

    private final String id;
    private final String labelRu;
    private final String labelEn;
    private final int dark;
    private final int light;

    /** {@code dark} is used on the dark theme, {@code light} (a deeper shade) on the light one for contrast. */
    StaffTheme(String id, String labelRu, String labelEn, int dark, int light) {
        this.id = id;
        this.labelRu = labelRu;
        this.labelEn = labelEn;
        this.dark = dark;
        this.light = light;
    }

    public String id() { return id; }
    public String labelRu() { return labelRu; }
    public String labelEn() { return labelEn; }
    public String label(boolean english) { return english ? labelEn : labelRu; }

    public int accent(long milliseconds) {
        boolean lightMode = StaffConfig.get().lightTheme();
        if (this == SPECTRUM) return hue(Math.floorMod(milliseconds, 12_000L) / 12_000f, lightMode);
        return lightMode ? light : dark;
    }

    public static StaffTheme fromId(String id) {
        if (id == null) return MONO;
        return switch (id.toLowerCase(Locale.ROOT)) {
            case "violet" -> VIOLET;
            case "spectrum", "rgb" -> SPECTRUM;
            case "ocean", "blue" -> OCEAN;
            case "rose", "ember" -> ROSE;
            case "mint", "emerald" -> MINT;
            default -> MONO;
        };
    }

    private static int hue(float hue, boolean lightMode) {
        float h = hue * 6;
        int sector = (int) h;
        float f = h - sector;
        float low = lightMode ? 0.12f : 0.38f, high = lightMode ? 0.78f : 1f;
        float q = high - (high - low) * f, t = low + (high - low) * f;
        return switch (sector % 6) {
            case 0 -> rgb(high, t, low);
            case 1 -> rgb(q, high, low);
            case 2 -> rgb(low, high, t);
            case 3 -> rgb(low, q, high);
            case 4 -> rgb(t, low, high);
            default -> rgb(high, low, q);
        };
    }

    private static int rgb(float r, float g, float b) {
        return 0xFF000000 | Math.round(r * 255) << 16 | Math.round(g * 255) << 8 | Math.round(b * 255);
    }
}
