package dev.makcimtecak.rxgui.client;

import net.glintwein.ui.data.BorderRadius;
import net.glintwein.ui.render.command.Context;
import net.glintwein.ui.render.command.DrawRectBuilder;

/** A single outline icon family, drawn at native resolution without raster scaling. Every category has its own glyph. */
final class RxIcon {
    private RxIcon() { }
    /** Lucide codepoints in the bundled rx-icons MTSDF atlas. */
    private static int glyph(String name) {
        return switch (name.toLowerCase(java.util.Locale.ROOT)) {
            case "home", "overview" -> 0xe105;
            case "moder", "gavel" -> 0xe0e3;
            case "check", "verdict" -> 0xe53c;
            case "holder", "hand" -> 0xe1d7;
            case "rules", "book" -> 0xe063;
            case "chat", "muted" -> 0xe11b;
            case "reports", "flag" -> 0xe0d6;
            case "bind", "keyboard" -> 0xe284;
            case "visuals", "palette" -> 0xe1dd;
            case "players", "person" -> 0xe19f;
            case "team", "people" -> 0xe1a4;
            case "staffchat", "bubbles" -> 0xe412;
            case "trophy", "tops" -> 0xe377;
            case "statistics", "chart" -> 0xe2a3;
            case "shifts", "clock" -> 0xe08b;
            case "copier", "copy" -> 0xe0a2;
            case "search" -> 0xe155;
            case "send" -> 0xe156;
            case "arrow" -> 0xe04d;
            case "back" -> 0xe04c;
            case "close" -> 0xe1b2;
            case "tick" -> 0xe070;
            case "plug", "mod" -> 0xe383;
            case "warning" -> 0xe193;
            case "refresh" -> 0xe149;
            case "star" -> 0xe17a;
            case "shield", "brand" -> 0xe1ff;
            case "sun" -> 0xe17c;
            case "moon" -> 0xe122;
            case "settings" -> 0xe158;
            default -> 0xe15c;
        };
    }

    static void draw(Context ctx, String name, float x, float y, float size, int color) {
        var font = RxFonts.icons();
        if (font != null) {
            // Glyphs fill exactly one em, so a size×size box at (x, y).
            ctx.drawText(font, new String(Character.toChars(glyph(name))), x, y, size, color);
            return;
        }
        ctx.pose().pushMatrix(); ctx.pose().translate(x, y); ctx.pose().scale(size / 24f);
        switch (name.toLowerCase(java.util.Locale.ROOT)) {
            case "home", "overview" -> { box(ctx, 3, 3, 7, 7, 2, color); box(ctx, 14, 3, 7, 7, 2, color); box(ctx, 3, 14, 7, 7, 2, color); box(ctx, 14, 14, 7, 7, 2, color); }
            case "shield", "brand" -> { path(ctx, color, 12,2, 21,6, 20,15, 17,19, 12,22, 7,19, 4,15, 3,6, 12,2); path(ctx, color, 8,12, 11,15, 16,9); }
            // Gavel: moderation actions.
            case "moder", "gavel" -> { path(ctx, color, 6,9, 11,4, 16,9, 11,14, 6,9); line(ctx, 13.5f,11.5f, 21,19, color); line(ctx, 3,21, 13,21, color); }
            // Magnifier with tick: player check.
            case "check", "verdict" -> { box(ctx, 3, 3, 14, 14, 7, color); line(ctx, 15, 15, 21, 21, color); path(ctx, color, 7,10, 9.5f,12.5f, 13.5f,7.5f); }
            case "holder", "hand" -> { line(ctx,8,13,8,5,color); line(ctx,11,12,11,3,color); line(ctx,14,12,14,4,color); line(ctx,17,13,17,7,color);
                path(ctx,color,8,13,8,16,11,21,17,21,19,17,19,11,17,13); path(ctx,color,8,13,5,11,4,13,8,18); }
            case "rules", "book" -> { box(ctx, 5, 3, 15, 19, 3, color); line(ctx, 8,3,8,22,color); line(ctx, 11,8,17,8,color); line(ctx,11,12,17,12,color); }
            case "chat", "muted" -> { path(ctx,color,5,3,19,3,21,5,21,15,19,17,10,17,4,22,4,17,2,15,2,5,5,3); line(ctx,7,8,16,8,color); line(ctx,7,12,13,12,color); }
            // Flag: incoming reports.
            case "reports", "flag" -> { line(ctx,5,3,5,22,color); path(ctx,color,5,4,10,2,14,5,19,3,19,13,14,15,10,12,5,14); }
            case "bind", "keyboard" -> { box(ctx,2,5,20,15,3,color); for (int i=0;i<4;i++) { line(ctx,5+i*4,9,5.5f+i*4,9,color); line(ctx,5+i*4,13,5.5f+i*4,13,color); } line(ctx,8,17,16,17,color); }
            case "visuals", "palette" -> { box(ctx,3,3,18,18,9,color); box(ctx,7,7,2,2,1,color); box(ctx,14,6,2,2,1,color); box(ctx,16,12,2,2,1,color); line(ctx,7,17,12,17,color); }
            case "players", "person" -> { box(ctx,8,2,8,8,4,color); path(ctx,color,3,22,3,18,6,14,18,14,21,18,21,22); }
            // Two people: the online staff team.
            case "team", "people" -> { box(ctx,4,4,7,7,3.5f,color); path(ctx,color,1,21,1,18,3,15,12,15,14,18,14,21); box(ctx,14,3,6,6,3,color); path(ctx,color,16,13,21,13,23,16,23,19); }
            // Two overlapping bubbles: staff chat.
            case "staffchat", "bubbles" -> { path(ctx,color,3,3,15,3,16,4,16,11,15,12,8,12,4,16,4,12,3,12,2,11,2,4,3,3);
                path(ctx,color,18,8,21,8,22,9,22,16,21,17,20,17,20,21,16,17,10,17,9,16,9,15); }
            case "trophy", "tops" -> { path(ctx,color,7,3,17,3,17,9,15,13,12,14,9,13,7,9,7,3); path(ctx,color,7,5,3,5,3,7,5,10,7,10); path(ctx,color,17,5,21,5,21,7,19,10,17,10);
                line(ctx,12,14,12,18,color); line(ctx,8,21,16,21,color); line(ctx,9,18,15,18,color); }
            case "statistics", "chart" -> { line(ctx,3,21,22,21,color); box(ctx,5,12,3,6,1,color); box(ctx,11,7,3,11,1,color); box(ctx,17,3,3,15,1,color); }
            case "shifts", "clock" -> { box(ctx,2,2,20,20,10,color); path(ctx,color,12,6,12,12,17,15); }
            case "copier", "copy" -> { box(ctx,8,8,13,13,3,color); path(ctx,color,4,16,3,16,3,3,16,3,16,4); }
            case "search" -> { box(ctx,3,3,13,13,6.5f,color); line(ctx,15,15,22,22,color); }
            case "send" -> path(ctx,color,3,11,21,3,14,21,11,13,3,11,11,13,21,3);
            case "arrow" -> path(ctx,color,5,12,20,12,14,6,20,12,14,18);
            case "back" -> path(ctx,color,19,12,4,12,10,6,4,12,10,18);
            case "close" -> { line(ctx,6,6,18,18,color); line(ctx,18,6,6,18,color); }
            case "tick" -> path(ctx,color,4,12,10,18,21,6);
            case "plug", "mod" -> { path(ctx,color,8,2,8,7); path(ctx,color,16,2,16,7); path(ctx,color,5,7,19,7,19,11,16,15,8,15,5,11,5,7); line(ctx,12,15,12,22,color); }
            case "warning" -> { path(ctx,color,12,3,22,20,2,20,12,3); line(ctx,12,9,12,14,color); line(ctx,12,17,12,17.5f,color); }
            case "refresh" -> { path(ctx,color,20,8,17,4,11,3,6,6,4,11); path(ctx,color,20,3,20,8,15,8); path(ctx,color,4,16,7,20,13,21,18,18,20,13); path(ctx,color,4,21,4,16,9,16); }
            case "star" -> path(ctx,color,12,2,15,8,22,9,17,14,18,21,12,18,6,21,7,14,2,9,9,8,12,2);
            default -> { box(ctx,4,4,16,16,5,color); line(ctx,8,12,16,12,color); }
        }
        ctx.pose().popMatrix();
    }
    private static void box(Context c,float x,float y,float w,float h,float r,int color) { c.drawRect(DrawRectBuilder.fromXYWH(x,y,w,h).radius(new BorderRadius(r)).outline(color,1.6f)); }
    private static void line(Context c,float x,float y,float x2,float y2,int color) { c.drawLine(x,y,x2,y2,1.7f,new BorderRadius(.85f),color); }
    private static void path(Context c,int color,float... points) { for(int i=2;i<points.length;i+=2) line(c,points[i-2],points[i-1],points[i],points[i+1],color); }
}
