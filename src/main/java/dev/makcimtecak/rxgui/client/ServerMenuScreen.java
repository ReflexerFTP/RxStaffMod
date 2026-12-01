package dev.makcimtecak.rxgui.client;

import dev.makcimtecak.rxgui.client.feature.StaffConfig;
import dev.makcimtecak.rxgui.client.feature.StaffRuntime;
import dev.makcimtecak.rxgui.client.feature.StaffServerMenus;
import dev.makcimtecak.rxgui.client.feature.StaffTheme;
import dev.makcimtecak.rxgui.client.feature.StaffStatisticsRuntime;
import dev.makcimtecak.rxgui.client.feature.StaffJournal;
import dev.makcimtecak.rxgui.client.feature.StaffCaseRuntime;
import net.glintwein.ui.data.BorderRadius;
import net.glintwein.ui.render.command.Context;
import net.glintwein.ui.render.command.DrawRectBuilder;
import net.glintwein.ui.render.texture.Sprite;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Live RxReport/RxChecker menus drawn with the same minimal OpenGL UI as the staff panel. */
public final class ServerMenuScreen extends Screen {
    private boolean dragging;
    private float dragX, dragY;
    private static final float W = 1024, H = 640;
    private static final float LIST_X = 20, LIST_W = 568, DETAIL_X = 608, DETAIL_W = 396;
    private static final Pattern NAME_TAG = Pattern.compile("^(?:\\[#]\\s*)?([A-Za-z0-9_]{3,16})$");
    private static final Pattern TITLE_TARGET = Pattern.compile(
            "(?iu)^(?:управление|жалобы на|проверка:|manage|management|reports for|check:)\\s+([A-Za-z0-9_]{3,16})(?:\\s.*)?$");

    private final String serverTitle;
    private final ScreenHandler handler;
    private final StaffServerMenus.Family family;
    private final Context canvas = new Context();
    private final List<Slot> entries = new ArrayList<>();
    private final List<Slot> controls = new ArrayList<>();
    private final List<Hit> hits = new ArrayList<>();
    private int selectedId = -1;
    private int listOffset;
    private int detailOffset;
    private int detailLineCount;
    private int detailVisibleLines;
    private int listVisibleRows;
    private float listTop;
    private long lastClickAt;
    private int lastClickSlot = -1;
    private boolean closed;
    private int accent;
    private Slot tooltip;
    private final StaffConfirmation confirmation = new StaffConfirmation();
    private final java.util.Map<String, String> snapshots = new java.util.HashMap<>();

    public ServerMenuScreen(String title, ScreenHandler handler, StaffServerMenus.Family family) {
        super(Text.literal("RxStaff · " + title));
        this.serverTitle = title;
        this.handler = handler;
        this.family = family;
    }

    public boolean hasCurrentHandler() {
        return client != null && client.player != null && client.player.currentScreenHandler == handler;
    }

    @Override public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) { }
    @Override public boolean shouldPause() { return false; }

    @Override
    public void render(DrawContext graphics, int mouseX, int mouseY, float delta) {
        if (!StaffRuntime.allowed() || !StaffConfig.get().checkEnabled || !hasCurrentHandler()) { close(); return; }
        if (!RxFonts.isReady()) return;
        refreshItems();
        RxStyle.beginFrame();
        accent = StaffTheme.fromId(StaffConfig.get().theme).accent(System.currentTimeMillis());
        tooltip = null;
        float scale = uiScale(), x = panelX(scale), y = panelY(scale);
        float localX = mouseX / scale - x, localY = mouseY / scale - y;
        float pixelScale = (float) client.getWindow().getScaleFactor() * scale;
        graphics.draw();
        begin(pixelScale, x, y);
        canvas.drawShadow(net.glintwein.ui.render.command.DrawShadowBuilder.fromXYWH(0,10,W,H).radius(new BorderRadius(16)).color(0x90000000).blurRadius(28));
        canvas.execute();
        // Solid minimal panel; the blurred glass backdrop was removed in 2.7.
        begin(pixelScale, x, y);
        RxStyle.frame(canvas, 0, 0, W, H, 16, RxStyle.BACKGROUND, RxStyle.EDGE);
        canvas.drawRect(20,55,W-40,1,RxStyle.DIVIDER);
        RxStyle.iconTile(canvas,"shield",18,12,32,accent);
        label("RxStaff", 62, 18, 17, RxStyle.TEXT, true);
        label(fit(serverTitle, 560, 14), 154, 20, 14, RxStyle.TEXT, true);
        label(family == StaffServerMenus.Family.REPORTS ? "RxReport" : "RxChecker", 856, 22, 10, RxStyle.MUTED, false);
        hits.clear();
        button(970, 13, 34, 30, "x", this::close, localX, localY);
        drawControls(localX, localY);
        drawEntries(localX, localY);
        drawDetails(localX, localY);
        label(tr("Колесо - прокрутка | ЛКМ - выбрать | Двойной ЛКМ - открыть | ПКМ - управление",
                "Scroll to browse | Click to select | Double-click to open | Right-click to manage"),
                20, 619, 9, RxStyle.MUTED, false);
        if (confirmation.active()) confirmation.draw(canvas, localX, localY);
        else drawTooltip(localX, localY);
        canvas.execute();
    }

    private void refreshItems() {
        entries.clear();
        controls.clear();
        int containerSize = Math.max(0, handler.slots.size() - 36);
        for (Slot slot : handler.slots) {
            if (slot.id >= containerSize || slot.getStack().isEmpty()) continue;
            String name = clean(slot.getStack().getName().getString());
            if (name.isBlank()) continue;
            if (family == StaffServerMenus.Family.CHECKS || isData(slot.getStack())) entries.add(slot);
            else controls.add(slot);
        }
        if (controls.size() > 18) {
            entries.addAll(controls.subList(18, controls.size()));
            controls.subList(18, controls.size()).clear();
        }
        if (selected() == null && !entries.isEmpty()) { selectedId = entries.getFirst().id; detailOffset = 0; }
        listOffset = Math.clamp(listOffset, 0, Math.max(0, entries.size() - Math.max(1, listVisibleRows)));
        if (family == StaffServerMenus.Family.REPORTS) for (Slot slot : entries) {
            String player = targetPlayer(slot);
            String heading = clean(slot.getStack().getName().getString());
            String body = String.join("\n", lore(slot.getStack()));
            String key = player + "|" + heading;
            if (!player.isBlank() && !body.isBlank() && !body.equals(snapshots.get(key))) {
                snapshots.put(key, body);
                StaffJournal.get().report(StaffStatisticsRuntime.moderatorId(), StaffStatisticsRuntime.server(), player, serverTitle + " / " + heading, body);
            }
        }
    }

    private boolean isData(ItemStack stack) {
        return stack.isOf(Items.NAME_TAG) || stack.isOf(Items.PLAYER_HEAD) || stack.isOf(Items.PAPER);
    }

    private void drawControls(float mx, float my) {
        label(tr("ФИЛЬТРЫ И ДЕЙСТВИЯ", "FILTERS & ACTIONS"), LIST_X, 75, 9, RxStyle.MUTED, true);
        final float gap = 6, buttonW = (LIST_W - gap * 2) / 3;
        int controlRows = (controls.size() + 2) / 3;
        // Unusual configurations with more controls keep the remaining items in
        // the scrollable list instead of losing access to their real server slots.
        for (int i = 0; i < Math.min(18, controls.size()); i++) {
            Slot slot = controls.get(i);
            float x = LIST_X + i % 3 * (buttonW + gap), y = 94 + i / 3 * 31;
            String name = clean(slot.getStack().getName().getString());
            button(x, y, buttonW, 25, fit(name, buttonW - 15, 10), () -> clickSlot(slot, 0), mx, my);
            if (inside(mx, my, x, y, buttonW, 25)) tooltip = slot;
        }
        listTop = 100 + Math.max(1, controlRows) * 31;
        label(entries.isEmpty() ? tr("ОЖИДАНИЕ ДАННЫХ", "WAITING FOR DATA")
                        : family == StaffServerMenus.Family.REPORTS ? tr("ИГРОКИ / ЖАЛОБЫ", "PLAYERS / REPORTS")
                        : tr("РЕШЕНИЕ ПО ПРОВЕРКЕ", "CHECK VERDICT"), LIST_X, listTop, 9, RxStyle.MUTED, true);
        listTop += 23;
    }

    private void drawEntries(float mx, float my) {
        float available = 605 - listTop;
        listVisibleRows = Math.max(1, (int) (available / 57));
        listOffset = Math.clamp(listOffset, 0, Math.max(0, entries.size() - listVisibleRows));
        if (entries.isEmpty()) {
            label(tr("Нет записей для выбранного периода.", "No entries for this period."), LIST_X + 12, listTop + 18, 13, RxStyle.TEXT, false);
            label(tr("Обнови список или выбери другой фильтр.", "Refresh or choose another filter."), LIST_X + 12, listTop + 41, 11, RxStyle.MUTED, false);
            return;
        }
        for (int row = 0; row < listVisibleRows && listOffset + row < entries.size(); row++) {
            Slot slot = entries.get(listOffset + row);
            float y = listTop + row * 57;
            boolean active = slot.id == selectedId, hover = inside(mx, my, LIST_X, y, LIST_W, 50);
            canvas.drawRect(DrawRectBuilder.fromXYWH(LIST_X, y, LIST_W, 50).radius(new BorderRadius(7))
                    .color(active ? alpha(accent, 0x35) : hover ? RxStyle.ink(0x1A) : RxStyle.SURFACE).outline(active ? alpha(accent, 0x77) : RxStyle.ink(0x16), 0.7f));
            if (active) canvas.drawRect(LIST_X, y + 12, 3, 25, new BorderRadius(1), accent);
            label(fit(clean(slot.getStack().getName().getString()), LIST_W - 58, 12), LIST_X + 13, y + 8, 12, RxStyle.TEXT, true);
            List<String> lore = lore(slot.getStack());
            String note = lore.stream().filter(line -> !line.isBlank()).findFirst().orElse(tr("Выбрать решение", "Select verdict"));
            label(fit(note, LIST_W - 58, 10), LIST_X + 13, y + 29, 10, RxStyle.MUTED, false);
            hits.add(new Hit(LIST_X, y, LIST_W - 40, 50, button -> selectOrClick(slot, button)));
            button(LIST_X + LIST_W - 35, y + 9, 27, 31, ">", () -> clickSlot(slot, 0), mx, my);
        }
        if (entries.size() > listVisibleRows) {
            float track = listVisibleRows * 57f - 7;
            float thumb = track * listVisibleRows / entries.size();
            float pos = (track - thumb) * listOffset / Math.max(1f, entries.size() - listVisibleRows);
            canvas.drawRect(LIST_X + LIST_W + 5, listTop, 2, track, RxStyle.ink(0x19));
            canvas.drawRect(LIST_X + LIST_W + 5, listTop + pos, 2, thumb, new BorderRadius(1), accent);
        }
    }

    private void drawDetails(float mx, float my) {
        RxStyle.frame(canvas, DETAIL_X, 74, DETAIL_W, 532, 9, RxStyle.SURFACE, RxStyle.EDGE);
        Slot selected = selected();
        if (selected == null) {
            label(tr("Выбери игрока или жалобу", "Select a player or report"), DETAIL_X + 18, 96, 14, RxStyle.TEXT, true);
            int row = 0;
            for (String line : wrap(tr("Статистика игрока открывается через ПКМ по игроку в списке жалоб.",
                    "Right-click a player in the reports list to open their statistics."), DETAIL_W - 36, 12)) {
                label(line, DETAIL_X + 18, 140 + row++ * 19, 12, RxStyle.MUTED, false);
            }
            detailLineCount = 0;
            return;
        }
        label(fit(clean(selected.getStack().getName().getString()), DETAIL_W - 36, 15), DETAIL_X + 18, 94, 15, RxStyle.TEXT, true);
        label(tr("ДАННЫЕ СЕРВЕРА", "SERVER DATA"), DETAIL_X + 18, 122, 9, RxStyle.MUTED, true);
        List<String> lines = new ArrayList<>();
        for (String line : lore(selected.getStack())) {
            if (!line.isBlank()) lines.addAll(wrap(line, DETAIL_W - 40, 12));
        }
        if (lines.isEmpty()) lines.add(tr("Без дополнительного описания", "No additional description"));
        detailLineCount = lines.size();
        float detailStep = RxText.size(12) + 5;
        detailVisibleLines = Math.max(1, (int) (323 / detailStep));
        detailOffset = Math.clamp(detailOffset, 0, Math.max(0, lines.size() - detailVisibleLines));
        for (int i = 0; i < detailVisibleLines && i + detailOffset < lines.size(); i++)
            label(lines.get(i + detailOffset), DETAIL_X + 18, 145 + i * detailStep, 12, RxStyle.TEXT, false);
        if (lines.size() > detailVisibleLines) label("[scroll] " + (detailOffset + 1) + " / " + lines.size(), DETAIL_X + 18, 475, 9, RxStyle.MUTED, false);
        String player = targetPlayer(selected);
        if (!player.isBlank() && StaffConfig.get().checkEnabled && family == StaffServerMenus.Family.REPORTS) {
            button(DETAIL_X + 18, 496, DETAIL_W - 36, 29,
                    tr("Вызвать на проверку: ", "Start check: ") + player, () -> openCheck(player), mx, my);
        }
        button(DETAIL_X + 18, 537, (DETAIL_W - 43) / 2, 31,
                family == StaffServerMenus.Family.CHECKS ? tr("Применить решение", "Apply verdict") : tr("Открыть / применить", "Open / apply"),
                () -> clickSlot(selected, 0), mx, my);
        if (family == StaffServerMenus.Family.REPORTS) {
            button(DETAIL_X + 25 + (DETAIL_W - 43) / 2, 537, (DETAIL_W - 43) / 2, 31,
                    tr("Управление / ПКМ", "Manage / RMB"), () -> clickSlot(selected, 1), mx, my);
        }
    }

    private void selectOrClick(Slot slot, int button) {
        if (button == 1) { clickSlot(slot, 1); return; }
        if (button != 0) return;
        long now = System.nanoTime();
        boolean doubleClick = selectedId == slot.id && lastClickSlot == slot.id && now - lastClickAt < 350_000_000L;
        if (selectedId != slot.id) detailOffset = 0;
        selectedId = slot.id;
        lastClickSlot = slot.id;
        lastClickAt = now;
        if (doubleClick) { lastClickSlot = -1; clickSlot(slot, 0); }
    }

    private void clickSlot(Slot slot, int button) {
        if (!StaffRuntime.allowed() || !StaffConfig.get().checkEnabled || !hasCurrentHandler() || client.interactionManager == null) return;
        if (family == StaffServerMenus.Family.CHECKS && !targetPlayer(slot).isBlank()) {
            ItemStack original = slot.getStack().copy();
            String details = lore(original).stream().filter(line -> line.toLowerCase(java.util.Locale.ROOT).contains("бан") || line.toLowerCase(java.util.Locale.ROOT).contains("ban"))
                    .findFirst().orElse(tr("Проверь описание решения", "Review the verdict description"));
            confirmation.open(targetPlayer(slot), clean(original.getName().getString()), details, "", () -> {
                // Server inventories may change while the confirmation is open.
                if (hasCurrentHandler() && ItemStack.areEqual(original, slot.getStack())) sendSlot(slot, button);
                else StaffRuntime.notice(tr("Меню изменилось. Выбери решение заново.", "The menu changed. Select the verdict again."));
            });
            return;
        }
        sendSlot(slot, button);
    }

    private void sendSlot(Slot slot, int button) {
        if (!StaffRuntime.allowed() || !StaffConfig.get().checkEnabled || !hasCurrentHandler() || client.interactionManager == null) return;
        StaffServerMenus.touch();
        if (family == StaffServerMenus.Family.CHECKS)
            StaffStatisticsRuntime.checkVerdict(targetPlayer(slot), slot.getStack().getName().getString(), lore(slot.getStack()));
        client.interactionManager.clickSlot(handler.syncId, slot.id, button, SlotActionType.PICKUP, client.player);
    }

    private void openCheck(String player) {
        if (!StaffRuntime.allowed() || !StaffConfig.get().checkEnabled || !player.matches("[A-Za-z0-9_]{3,16}")) return;
        close();
        StaffRuntime.openCheckTarget(player);
    }

    private String targetPlayer(Slot slot) {
        Matcher title = TITLE_TARGET.matcher(clean(serverTitle));
        if (title.matches()) return title.group(1);
        ItemStack stack = slot.getStack();
        if (stack.isOf(Items.NAME_TAG) || stack.isOf(Items.PLAYER_HEAD)) {
            Matcher name = NAME_TAG.matcher(clean(stack.getName().getString()));
            if (name.matches()) return name.group(1);
        }
        return "";
    }

    private Slot selected() {
        for (Slot slot : entries) if (slot.id == selectedId) return slot;
        return null;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        float scale = uiScale(), x = (float) mouseX / scale - panelX(scale), y = (float) mouseY / scale - panelY(scale);
        if (confirmation.active()) { if (button == 0) confirmation.click(x, y); return true; }
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit hit = hits.get(i);
            if (inside(x, y, hit.x, hit.y, hit.w, hit.h)) { hit.action.run(button); return true; }
        }
        // The title bar moves the window; its position is remembered for the next menu.
        if (button == 0 && inside(x, y, 0, 0, W, 56)) { dragging = true; dragX = (float) mouseX / scale; dragY = (float) mouseY / scale; return true; }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (!dragging || button != 0) return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
        float scale = uiScale(), cx = (float) mouseX / scale, cy = (float) mouseY / scale;
        StaffConfig config = StaffConfig.get();
        config.menuX += cx - dragX; config.menuY += cy - dragY;
        dragX = cx; dragY = cy;
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (dragging && button == 0) { dragging = false; StaffConfig.get().save(); return true; }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (confirmation.active()) return true;
        float scale = uiScale(), x = (float) mouseX / scale - panelX(scale), y = (float) mouseY / scale - panelY(scale);
        int steps = verticalAmount > 0 ? -1 : verticalAmount < 0 ? 1 : 0;
        if (inside(x, y, DETAIL_X, 74, DETAIL_W, 532)) {
            detailOffset = Math.clamp(detailOffset + steps * 2, 0, Math.max(0, detailLineCount - detailVisibleLines));
            return true;
        }
        if (inside(x, y, LIST_X, listTop, LIST_W + 8, 605 - listTop)) {
            listOffset = Math.clamp(listOffset + steps * 2, 0, Math.max(0, entries.size() - listVisibleRows));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (confirmation.active()) return confirmation.key(keyCode);
        if (keyCode == GLFW.GLFW_KEY_ESCAPE || RxGuiClient.matchesOpenKey(keyCode, scanCode)) { close(); return true; }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        StaffServerMenus.clear();
        if (hasCurrentHandler()) client.player.closeHandledScreen();
        if (client != null && client.currentScreen == this) client.setScreen(null);
    }

    @Override public void removed() { canvas.reset(); hits.clear(); }

    private void button(float x, float y, float w, float h, String text, Runnable action, float mx, float my) {
        boolean hover = inside(mx, my, x, y, w, h);
        RxStyle.button(canvas,x,y,w,h,safeGlyphs(text),false,hover);
        hits.add(new Hit(x, y, w, h, button -> { if (button == 0) action.run(); }));
    }

    private void drawTooltip(float mouseX, float mouseY) {
        if (tooltip == null) return;
        List<String> lines = new ArrayList<>(wrap(clean(tooltip.getStack().getName().getString()), 328, 11));
        for (String line : lore(tooltip.getStack())) if (!line.isBlank()) lines.addAll(wrap(line, 328, 11));
        float step=RxText.size(11)+6;
        int count = Math.min(18, lines.size());
        float height = count * step + 18;
        float x = Math.clamp(mouseX + 12, 12, W - 364), y = Math.clamp(mouseY + 14, 62, H - height - 12);
        RxStyle.frame(canvas, x, y, 350, height, 7, RxStyle.SURFACE_RAISED, RxStyle.EDGE_STRONG);
        for (int row = 0; row < count; row++) RxText.line(canvas,lines.get(row),x+11,y+9+row*step,328,11,row==0?RxStyle.TEXT:RxStyle.MUTED,row==0);
    }

    private void label(String text, float x, float y, float size, int color, boolean bold) {
        RxText.line(canvas, safeGlyphs(text), x, y, Math.max(0, W - 20 - x), size, color, bold);
    }

    private static String clean(String value) { return safeGlyphs(value.replaceAll("(?i)§[0-9a-fk-orx]", "")).strip(); }
    private static List<String> lore(ItemStack stack) {
        LoreComponent lore = stack.get(DataComponentTypes.LORE);
        if (lore == null) return List.of();
        return lore.lines().stream().map(line -> clean(line.getString())).toList();
    }

    private String fit(String text, float width, float size) {
        return RxText.fit(safeGlyphs(text), width, size);
    }

    private List<String> wrap(String text, float width, float size) {
        return RxText.wrap(safeGlyphs(text), width, size);
    }

    private String tr(String ru, String en) { return StaffConfig.get().text(ru, en); }
    private float uiScale() { return RxLayout.scale(width, height, W, H); }
    /** Centred plus the remembered drag offset, kept fully on screen. */
    private float panelX(float scale) {
        float max = Math.max(0, (width / scale - W) / 2 - 16);
        StaffConfig config = StaffConfig.get();
        config.menuX = Math.clamp(config.menuX, -max, max);
        return (width / scale - W) / 2 + config.menuX;
    }
    private float panelY(float scale) {
        float max = Math.max(0, (height / scale - H) / 2 - 16);
        StaffConfig config = StaffConfig.get();
        config.menuY = Math.clamp(config.menuY, -max, max);
        return (height / scale - H) / 2 + config.menuY;
    }
    private void begin(float scale, float x, float y) { canvas.pose().scale(scale); canvas.pose().translate(x, y); }
    private static boolean inside(float x, float y, float bx, float by, float w, float h) { return x >= bx && x < bx + w && y >= by && y < by + h; }
    private static int alpha(int color, int alpha) { return (color & RxStyle.ink(0x00)) | alpha << 24; }
    private static String safeGlyphs(String value) {
        StringBuilder result = new StringBuilder(value.length());
        value.codePoints().forEach(code -> {
            if ((code >= 32 && code <= 126) || (code >= 1024 && code <= 1119)) result.appendCodePoint(code);
            else if (code == 0x2026) result.append("...");
            else if (code == 0x2014 || code == 0x2013) result.append('-');
            else if (code == 0x00B7 || code == 0x2022 || code == 0x258C) result.append('|');
            else if (code == 0x2192 || code == 0x203A) result.append('>');
            else if (code == 0x2190 || code == 0x2039) result.append('<');
            else if (code == 0x2714 || code == 0x2713) result.append('+');
            else if (code == 0x2718 || code == 0x2716 || code == 0x00D7) result.append('x');
            else if (Character.isWhitespace(code)) result.append(' ');
            else result.append('?');
        });
        return result.toString();
    }
    private interface MouseAction { void run(int button); }
    private record Hit(float x, float y, float w, float h, MouseAction action) { }
}
