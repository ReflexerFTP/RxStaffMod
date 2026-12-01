package dev.makcimtecak.rxgui.client;

import dev.makcimtecak.rxgui.client.feature.*;
import net.glintwein.ui.data.BorderRadius;
import net.glintwein.ui.render.command.Context;
import net.glintwein.ui.render.command.DrawShadowBuilder;
import java.util.ArrayList;
import java.util.List;

/**
 * The window frame: a solid black panel, a floating side drawer with captioned groups (icon + label rows, a tinted
 * pill for the active section, count badges) and a quiet header with the server, language and close controls.
 */
final class RxShell {
    static final float DRAWER_X = 10, DRAWER_Y = 10, DRAWER_W = 224;
    static final float DRAWER_RIGHT = DRAWER_X + DRAWER_W;
    /** Content coordinates use X=204; this shifts them to start 34px right of the drawer. */
    static final float CONTENT_X = DRAWER_RIGHT + 34 - RxStyle.X;
    static final float WIDTH = DRAWER_RIGHT + 34 + RxStyle.W + 28, HEIGHT = 680, HEADER = 56, RADIUS = 18;
    private static final float DRAWER_H = HEIGHT - 2 * DRAWER_Y, DRAWER_RADIUS = 14;
    private static final float ROW_X = DRAWER_X + 8, ROW_W = DRAWER_W - 16, ROW = 36, STEP = 38, NAV_TOP = 76, CAPTION = 30;
    private static final float PROFILE_Y = DRAWER_Y + DRAWER_H - 58;
    private static final RxCategory[][] GROUPS = {
            {RxCategory.HOME, RxCategory.MODER, RxCategory.REPORTS, RxCategory.CHAT, RxCategory.RULES},
            {RxCategory.STAFFCHAT, RxCategory.TEAM},
            {RxCategory.STATISTICS, RxCategory.SHIFTS, RxCategory.BIND, RxCategory.VISUALS}};

    private RxShell() { }

    static void drawPanel(Context c) {
        c.drawShadow(DrawShadowBuilder.fromXYWH(0, 14, WIDTH, HEIGHT).radius(new BorderRadius(RADIUS)).color(0x80000000).blurRadius(44));
        RxStyle.frame(c, 0, 0, WIDTH, HEIGHT, RADIUS, RxStyle.BACKGROUND, RxStyle.EDGE);
    }

    /**
     * @param drawer 0..1 opening progress of the side drawer: it slides in from the left and its rows follow in turn
     */
    static void drawChrome(Context c, RxCategory selected, float[] hover, float markerY, float closeHover, float mx, float my, float drawer) {
        header(c, closeHover, mx, my);
        c.pose().pushMatrix();
        c.pose().translate(-(1 - drawer) * 26, 0);
        c.pushOpacity(drawer);
        RxStyle.frame(c, DRAWER_X, DRAWER_Y, DRAWER_W, DRAWER_H, DRAWER_RADIUS, RxStyle.SURFACE, RxStyle.EDGE);
        brand(c);
        // The active pill glides between rows instead of jumping.
        c.drawRect(ROW_X, markerY, ROW_W, ROW, new BorderRadius(10), RxStyle.alpha(RxStyle.accent(), 0x26));
        String[] captions = {null, tr("Команда", "Team"), tr("Инструменты", "Tools")};
        int index = 0;
        for (List<RxCategory> group : groups()) {
            String caption = captions[Math.min(GROUPS.length - 1, groupIndex(group.get(0)))];
            if (caption != null) RxStyle.section(c, caption, ROW_X + 12, categoryY(group.get(0)) - 21, ROW_W - 24);
            for (RxCategory category : group) row(c, category, category == selected, hover[category.ordinal()], stagger(drawer, index++));
        }
        profile(c);
        c.popOpacity();
        c.pose().popMatrix();
    }

    private static void row(Context c, RxCategory category, boolean active, float hover, float appear) {
        float y = categoryY(category);
        c.pushOpacity(appear);
        if (!active && hover > .01f) c.drawRect(ROW_X, y, ROW_W, ROW, new BorderRadius(10), RxStyle.ink(Math.round(10 * hover)));
        int accent = RxStyle.accent();
        int label = active ? RxStyle.mix(accent, 0xFFFFFFFF, .35f) : RxStyle.mix(RxStyle.MUTED, RxStyle.TEXT, hover);
        int icon = active ? accent : RxStyle.mix(RxStyle.SUBTLE, RxStyle.TEXT, hover);
        RxIcon.draw(c, category == RxCategory.VISUALS ? "settings" : category.icon(), ROW_X + 13, y + 9, 18, icon);
        int count = count(category);
        float badgeW = count > 0 ? Math.max(18, RxText.width(badge(count), 10) + 10) : 0;
        RxText.line(c, category.title(), ROW_X + 44, RxFonts.centeredTextY(y + ROW / 2, RxText.size(13)), ROW_W - 56 - badgeW, 13, label, active);
        if (count > 0) {
            float bx = ROW_X + ROW_W - 12 - badgeW, by = y + (ROW - 18) / 2;
            c.drawRect(bx, by, badgeW, 18, new BorderRadius(9), RxStyle.SUCCESS);
            String text = badge(count);
            RxText.line(c, text, bx + (badgeW - RxText.width(text, 10)) / 2, RxFonts.centeredTextY(by + 9, RxText.size(10)), badgeW, 10, 0xFF0B0B0C, true);
        }
        c.popOpacity();
    }

    /** Rows fade in one after another while the drawer slides in. */
    private static float stagger(float drawer, int index) {
        return Math.clamp(drawer * 1.6f - index * .045f, 0, 1);
    }

    private static int count(RxCategory category) {
        return switch (category) {
            case STAFFCHAT -> StaffTeam.unread();
            case REPORTS -> StaffLiveData.reportsFresh() ? StaffLiveData.waitingAll() : 0;
            default -> 0;
        };
    }
    private static String badge(int count) { return count > 99 ? "99+" : String.valueOf(count); }

    private static void brand(Context c) {
        float x = DRAWER_X + 16, y = DRAWER_Y + 16;
        c.drawRect(x, y, 32, 32, new BorderRadius(10), RxStyle.alpha(RxStyle.accent(), 0x22));
        RxIcon.draw(c, "shield", x + 8, y + 8, 16, RxStyle.accent());
        // Second line follows the title's real height, so large text sizes never overlap.
        RxText.line(c, "RxStaff", x + 44, y + 1, 150, 14.5f, RxStyle.TEXT, true);
        RxText.line(c, tr("Панель персонала", "Staff workspace"), x + 44, y + 3 + RxText.size(14.5f) * 1.08f, 150, 10.5f, RxStyle.SUBTLE, false);
    }

    /** Moderator, rank and shift state at the foot of the drawer. */
    private static void profile(Context c) {
        float x = DRAWER_X + 16, y = PROFILE_Y;
        c.drawRect(DRAWER_X + 14, y - 10, DRAWER_W - 28, 1, RxStyle.DIVIDER);
        String name = StaffStatisticsRuntime.moderatorName();
        String initial = name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(java.util.Locale.ROOT);
        c.drawRect(x, y + 4, 32, 32, new BorderRadius(16), RxStyle.SURFACE_RAISED);
        RxText.line(c, initial, x + 16 - RxText.width(initial, 13) / 2, RxFonts.centeredTextY(y + 20, RxText.size(13)), 20, 13, RxStyle.TEXT, true);
        var shift = StaffJournal.get().activeShift(StaffStatisticsRuntime.moderatorId());
        RxStyle.frame(c, x + 22, y + 26, 12, 12, 6, shift == null ? RxStyle.SUBTLE : RxStyle.SUCCESS, RxStyle.SURFACE);
        String rank = StaffTeam.rank().isEmpty() ? tr("Персонал", "Staff") : StaffTeam.rank();
        RxText.line(c, name, x + 44, y + 5, DRAWER_W - 76, 12.5f, RxStyle.TEXT, true);
        RxText.line(c, shift == null ? rank : rank + ", " + tr("на смене", "on shift"), x + 44, y + 7 + RxText.size(12.5f) * 1.08f, DRAWER_W - 76, 10.5f, RxStyle.SUBTLE, false);
    }

    /** Server state on the left, a drag hint and close on the right. The free header area moves the window. */
    private static void header(Context c, float closeHover, float mx, float my) {
        float closeX = WIDTH - 48;
        RxStyle.iconButton(c, "close", closeX, 12, 32, closeHover > .5f, false);
        String hint = tr("Перетащи окно за верх", "Drag the top to move");
        float hw = RxText.width(hint, 10);
        RxText.line(c, hint, closeX - 16 - hw, RxFonts.centeredTextY(28, RxText.size(10)), hw + 4, 10, RxStyle.SUBTLE, false);
        serverChip(c, DRAWER_RIGHT + 34, 18, closeX - 40 - hw - (DRAWER_RIGHT + 34));
    }

    static String headerAt(float x, float y) {
        if (y < 12 || y > 44) return null;
        if (x >= WIDTH - 48 && x < WIDTH - 16) return "close";
        return null;
    }
    static boolean overClose(float x, float y) { return "close".equals(headerAt(x, y)); }

    private static void serverChip(Context c, float x, float y, float available) {
        if (available < 60) return;
        StaffTeam.State state = StaffTeam.state();
        boolean legacy = StaffTeam.legacy();
        int color = state == StaffTeam.State.READY ? (StaffTeam.outdated() ? RxStyle.WARNING : RxStyle.SUCCESS) : legacy ? RxStyle.SUBTLE : RxStyle.WARNING;
        String text = StaffTeam.outdated() ? tr("мод устарел", "mod outdated") : legacy ? tr("без RxTeam", "no RxTeam")
                : StaffTeam.serverName().isEmpty() ? "InfinityBox" : StaffTeam.serverName();
        text = RxText.fit(text, available - 30, 10.5f);
        float w = RxText.width(text, 10.5f) + 30;
        RxStyle.frame(c, x, y, w, 22, 11, RxStyle.SURFACE, RxStyle.EDGE);
        c.drawRect(x + 10, y + 8, 6, 6, new BorderRadius(3), color);
        RxText.line(c, text, x + 22, RxFonts.centeredTextY(y + 11, RxText.size(10.5f)), w - 26, 10.5f, RxStyle.MUTED, false);
    }

    private static List<List<RxCategory>> groups() {
        List<List<RxCategory>> groups = new ArrayList<>();
        for (RxCategory[] group : GROUPS) {
            List<RxCategory> visible = new ArrayList<>();
            for (RxCategory category : group) if (category.visible()) visible.add(category);
            if (!visible.isEmpty()) groups.add(visible);
        }
        return groups;
    }
    private static int groupIndex(RxCategory category) {
        for (int g = 0; g < GROUPS.length; g++) for (RxCategory item : GROUPS[g]) if (item == category) return g;
        return 0;
    }
    static float categoryY(RxCategory category) {
        float y = NAV_TOP;
        boolean first = true;
        for (List<RxCategory> group : groups()) {
            if (!first || groupIndex(group.get(0)) > 0) y += CAPTION;
            first = false;
            for (RxCategory item : group) { if (item == category) return y; y += STEP; }
        }
        return NAV_TOP;
    }
    static RxCategory categoryAt(float x, float y) {
        if (x < ROW_X || x > ROW_X + ROW_W) return null;
        for (List<RxCategory> group : groups()) for (RxCategory category : group)
            if (y >= categoryY(category) && y < categoryY(category) + ROW) return category;
        return null;
    }
    private static String tr(String ru, String en) { return StaffConfig.get().text(ru, en); }
}
