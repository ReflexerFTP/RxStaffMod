package dev.makcimtecak.rxgui.client;

import net.glintwein.ui.data.Bounds;
import net.glintwein.ui.render.command.Context;
import java.util.ArrayList;
import java.util.List;

/** Shared text measurements and bounds for the supplied regular/semibold atlases. */
final class RxText {
    private RxText() { }
    /** Nunito's x-height is smaller than Inter's; 4% keeps body text as readable as before. */
    static float size(float base) { return base * 1.04f * dev.makcimtecak.rxgui.client.feature.StaffConfig.get().textScale; }

    static String safe(String text) {
        if (text == null) return "";
        StringBuilder value = new StringBuilder();
        // The atlas has no middle dot or bullet: " · " separators read best as commas.
        text.replaceAll("(?i)§[0-9a-fk-orx]", "").replace(" · ", ", ").replace(" • ", ", ").codePoints().forEach(c -> {
            if (c >= 32 && c <= 126 || c >= 1024 && c <= 1119) value.appendCodePoint(c);
            else switch (c) {
                case 0x2026 -> value.append("...");
                case 0x2014, 0x2013 -> value.append('-');
                case 0x2192, 0x203A -> value.append('>');
                case 0x00B7, 0x2022 -> value.append(',');
                case 0x258C -> value.append('|');
                case 0x1D00 -> value.append('а'); case 0x029C -> value.append('н');
                case 0x1D07 -> value.append('е'); case 0x1D0F -> value.append('о');
                case 0x1D18 -> value.append('р'); case 0x1D1B -> value.append('т');
                case 0x1D0D -> value.append('м'); case 0x1D0B -> value.append('к');
                default -> value.append(' ');
            }
        });
        return value.toString();
    }

    static float width(String text, float size) {
        return Math.max(RxFonts.regular().getWidth(text, size(size)), RxFonts.semibold().getWidth(text, size(size)));
    }

    /** Every label is fitted every frame; most are identical frame to frame, so remember recent results. */
    private static final java.util.Map<String, String> FIT = new java.util.LinkedHashMap<>(512, .75f, true) {
        @Override protected boolean removeEldestEntry(java.util.Map.Entry<String, String> eldest) { return size() > 1024; }
    };

    static String fit(String raw, float limit, float size) {
        if (limit <= 0) return "";
        String key = raw + '\u0000' + Math.round(limit * 4) + '\u0000' + size(size);
        String cached = FIT.get(key);
        if (cached != null) return cached;
        String text = safe(raw);
        String result;
        if (width(text, size) <= limit) result = text;
        else {
            String suffix = width("...", size) <= limit ? "..." : "";
            // Binary search instead of trimming one character at a time.
            int low = 0, high = text.length();
            while (low < high) {
                int mid = (low + high + 1) / 2;
                if (width(text.substring(0, mid) + suffix, size) <= limit) low = mid; else high = mid - 1;
            }
            result = text.substring(0, low).stripTrailing() + suffix;
        }
        FIT.put(key, result);
        return result;
    }

    static List<String> wrap(String raw, float limit, float size) {
        List<String> lines = new ArrayList<>();
        if (limit <= 0) return lines;
        for (String paragraph : raw.split("\\R", -1)) {
            String line = "";
            for (String part : safe(paragraph).strip().split("\\s+")) {
                if (part.isEmpty()) continue;
                if (!line.isEmpty() && width(line + " " + part, size) > limit) { lines.add(line); line = ""; }
                while (width(part, size) > limit && !part.isEmpty()) {
                    int end = 1;
                    while (end < part.length() && width(part.substring(0, end + 1), size) <= limit) end++;
                    lines.add(part.substring(0, end)); part = part.substring(end);
                }
                line = line.isEmpty() ? part : line + " " + part;
            }
            if (!line.isEmpty()) lines.add(line);
        }
        return lines;
    }

    static void line(Context ctx, String text, float x, float y, float limit, float size, int color, boolean bold) {
        if (ctx.pushScissor(Bounds.fromXYWH(x, y - 2, limit, size(size) * 1.5f + 4))) {
            ctx.drawText(bold ? RxFonts.semibold() : RxFonts.regular(), fit(text, limit, size), x, y, size(size), color);
            ctx.popScissor();
        }
    }

    static void paragraph(Context ctx, String text, float x, float y, float limit, float size, int color, boolean bold, int maxLines) {
        List<String> lines = wrap(text, limit, size);
        for (int index = 0; index < Math.min(lines.size(), maxLines); index++) {
            String line = lines.get(index);
            if (index == maxLines - 1 && lines.size() > maxLines) line = fit(line + " ...", limit, size);
            line(ctx, line, x, y + index * (size(size) + 5), limit, size, color, bold);
        }
    }
}
