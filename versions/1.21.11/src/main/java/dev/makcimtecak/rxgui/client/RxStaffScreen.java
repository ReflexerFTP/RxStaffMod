package dev.makcimtecak.rxgui.client;

import net.glintwein.ui.render.command.Context;
import net.glintwein.ui.data.Bounds;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
import dev.makcimtecak.rxgui.client.feature.StaffConfig;

/** Minecraft owns input; Glintwein draws the solid black panel, the side drawer and the pages. */
public final class RxStaffScreen extends RxCompatScreen {
    private static final float OPEN_MILLIS = 260, DRAWER_MILLIS = 420;
    private static final float CLOSE_MILLIS = 180;
    private final Context canvas = new Context();
    private final StaffContent content = new StaffContent(this);
    private final long openedAt = System.nanoTime();
    private long closingAt;
    private float closeFrom = 1;
    private float offsetX;
    private float offsetY;
    private boolean dragging;
    private float dragX;
    private float dragY;
    private float closeHover;
    private RxCategory selectedCategory = RxCategory.HOME;
    private float markerY = categoryY(RxCategory.HOME);
    private long pageChangedAt = System.nanoTime();
    private float pageMotion;
    private final float[] categoryHover = new float[RxCategory.values().length];
    private long lastFrame = System.nanoTime();

    public RxStaffScreen() {
        super(Text.literal("RxStaff"));
        // Opens where it was last left; panelX/panelY clamp it to the current screen.
        offsetX = StaffConfig.get().panelX;
        offsetY = StaffConfig.get().panelY;
    }

    public static RxStaffScreen category(String name) {
        RxStaffScreen screen = new RxStaffScreen();
        for (RxCategory category : RxCategory.values()) if (category.label().equalsIgnoreCase(name)) screen.selectedCategory = category;
        screen.markerY = screen.categoryY(screen.selectedCategory);
        return screen;
    }
    void navigate(String name) {
        for(RxCategory category:RxCategory.values()) if(category.label().equalsIgnoreCase(name)) {
            selectedCategory=category; content.categoryChanged(); pageChangedAt=System.nanoTime(); dragging=false;
            dev.makcimtecak.rxgui.client.feature.StaffRuntime.sound(); return;
        }
    }
    /** Used by the preview screenshot tour; skips sounds and animations. */
    public void showForTour(String category) {
        navigate(category);
        markerY = categoryY(selectedCategory);
        pageChangedAt = 0;
    }

    /** Preview-only interaction checks use the same coordinates and event handlers as a real pointer. */
    void verifyForTour() {
        if(!dev.makcimtecak.rxgui.client.feature.StaffPreview.TOUR) return;
        RxCategory original=selectedCategory;
        for(RxCategory category:RxCategory.values()) if(category.visible()) {
            float cy=categoryY(category)+17;
            if(cy>=panelHeight()-16) throw new IllegalStateException("Navigation outside panel: "+category);
            tourClick(60,cy);
            if(selectedCategory!=category) throw new IllegalStateException("Navigation click failed: "+category);
        }
        StaffConfig config=StaffConfig.get();
        // Ensure moving to a far corner never makes the panel unreachable.
        float scale=uiScale();
        tourClick(panelWidth()/2,5);
        mouseDragged(100000,100000,GLFW.GLFW_MOUSE_BUTTON_LEFT,100000,100000);
        if(panelX(scale)<0||panelY(scale)<0||(panelX(scale)+panelWidth())*scale>width+.01f
                ||(panelY(scale)+panelHeight())*scale>height+.01f) throw new IllegalStateException("Drag bounds failed");
        mouseReleased(100000,100000,GLFW.GLFW_MOUSE_BUTTON_LEFT);
        if(Math.abs(config.panelX-offsetX)>.01f||Math.abs(config.panelY-offsetY)>.01f) throw new IllegalStateException("Panel position not remembered");
        // Screenshots use the centred panel.
        offsetX=offsetY=config.panelX=config.panelY=0;
        init();
        showForTour(original.label());
        config.save();
        System.out.println("[RxStaff QA] PASS navigation, drag + remembered position");
    }
    private void tourClick(float x,float y) {
        float scale=uiScale();
        mouseClicked((panelX(scale)+x)*scale,(panelY(scale)+slideY(visibility(System.nanoTime()))+y)*scale,GLFW.GLFW_MOUSE_BUTTON_LEFT);
    }
    /** After "reset positions": back to the centre right away. */
    void recenter() { offsetX = offsetY = 0; dragging = false; }
    void openCheckForm() { navigate("Moder"); content.mode(StaffContent.Mode.CHECK, ""); }
    void openPinnedRules() { navigate("Rules"); content.pinnedRules(); }
    void openChatWords() { navigate("Chat"); content.openWordList(); }
    void captureBind(String id) { navigate("Bind"); content.captureBind(id); }

    public static RxStaffScreen mute(String player) {
        return mute(player, "");
    }
    public static RxStaffScreen mute(String player, String token) {
        RxStaffScreen screen = category("Chat");
        screen.content.mode(StaffContent.Mode.MUTE, player);
        screen.content.evidenceToken(token);
        // One detected rule opens the list on it; several (insult + caps...) are ticked for one combined mute.
        String rule = dev.makcimtecak.rxgui.client.feature.StaffChatHighlight.suggestedRule(token);
        if (rule != null) screen.content.suggestRule(rule);
        screen.content.pickRules(dev.makcimtecak.rxgui.client.feature.StaffChatHighlight.preselected(token));
        return screen;
    }

    public static RxStaffScreen phrases() {
        RxStaffScreen screen = category("Moder");
        screen.content.openPhrases("");
        return screen;
    }

    public static RxStaffScreen holder(String player) {
        RxStaffScreen screen = category("Moder");
        screen.content.mode(StaffContent.Mode.HOLDER, player);
        return screen;
    }

    public static RxStaffScreen check(String player) {
        RxStaffScreen screen = category("Moder");
        screen.content.mode(StaffContent.Mode.CHECK, player);
        return screen;
    }

    public boolean isHolder() { return content.isHolder(); }
    /** Rules ticked for a combined mute (tests). */
    public java.util.List<String> pickedRules() { return content.pickedRules(); }

    public static RxStaffScreen reports( dev.makcimtecak.rxgui.client.feature.StaffJournal.Shift shift) {
        RxStaffScreen screen = category("Statistics"); screen.content.report(shift); return screen;
    }

    @Override
    protected void init() {
        // The remembered position is clamped to the new screen size when drawn; only cancel a drag.
        dragging = false;
    }

    @Override
    protected void renderNative(int mouseX, int mouseY, float delta) {
        if (!RxFonts.isReady() || client == null) {
            return;
        }
        RxStyle.beginFrame();
        // A permission revoked while the panel is open hides its section; fall back to the overview.
        if (!selectedCategory.visible()) navigate(RxCategory.HOME.label());
        long now = System.nanoTime();
        float visibility = visibility(now);
        if (closingAt != 0 && visibility <= 0) {
            client.setScreen(null);
            return;
        }

        float scale = uiScale();
        float x = panelX(scale);
        float y = panelY(scale) + slideY(visibility);
        float localX = mouseX / scale - x, localY = mouseY / scale - y;
        boolean hovered = overClose(localX, localY);
        float elapsed = Math.min((now - lastFrame) / 1_000_000_000f, 0.1f);
        float smoothing = 1 - (float) Math.exp(-elapsed * 18);
        closeHover += ((hovered ? 1 : 0) - closeHover) * smoothing;
        RxCategory hoveredCategory = categoryAt(localX, localY);
        for (int index = 0; index < categoryHover.length; index++) {
            float target = hoveredCategory != null && hoveredCategory.ordinal() == index ? 1 : 0;
            categoryHover[index] += (target - categoryHover[index]) * smoothing;
        }
        lastFrame = now;
        markerY += (categoryY(selectedCategory)-markerY)*(1-(float)Math.exp(-elapsed*22));
        float pageProgress=pageChangedAt==0?1:Math.clamp((now-pageChangedAt)/160_000_000f,0,1);
        pageMotion=6*(1-pageProgress)*(1-pageProgress);

        // Flush Minecraft's batch before switching to Glintwein shaders. Its Context
        // uses framebuffer pixels, so account for Minecraft's GUI scale exactly once.
        float pixelScale = (float) client.getWindow().getScaleFactor() * scale;

        beginPass(pixelScale, x, y, visibility);
        RxShell.drawPanel(canvas);
        RxShell.drawChrome(canvas, selectedCategory, categoryHover, markerY, closeHover, localX, localY, drawer(now));
        canvas.execute();

        beginPass(pixelScale, x, y, visibility);
        canvas.pose().translate(contentOffsetX(),RxLayout.CONTENT_Y+pageMotion);
        canvas.pose().scale(RxLayout.CONTENT_SCALE);
        canvas.pushOpacity(.35f+.65f*pageProgress);
        if(canvas.pushScissor(Bounds.fromXYWH(RxStyle.X-1,56,RxStyle.W+2,570))) {
            content.draw(canvas, selectedCategory, contentX(localX), contentY(localY));
            canvas.popScissor();
        }
        canvas.popOpacity();
        canvas.execute();
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        // Keep the world visible around the panel. Without a world a fresh panorama avoids
        // feedback/accumulation; 1.21.11 submits it before our native pass.
        if (client != null && client.world == null) renderPanoramaBackground(context, delta);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (content.key(keyCode, scanCode, modifiers)) return true;
        if (keyCode == GLFW.GLFW_KEY_ESCAPE || RxGuiClient.matchesOpenKey(keyCode, scanCode)) {
            close();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override public boolean charTyped(char chr, int modifiers) {
        return content.character(chr) || super.charTyped(chr, modifiers);
    }

    @Override public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if(closingAt!=0) return true;
        float scale = uiScale();
        float x=contentX((float)mouseX/scale-panelX(scale));
        float y=contentY((float)mouseY/scale-panelY(scale)-slideY(visibility(System.nanoTime())));
        return (overContent(x,y)&&content.scroll(x,y,verticalAmount))
                || super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (closingAt != 0) {
            return true;
        }
        float scale = uiScale();
        float localX = (float) mouseX / scale - panelX(scale);
        float localY = (float) mouseY / scale - panelY(scale)
                - slideY(visibility(System.nanoTime()));
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            if(content.modal()) { content.click(contentX(localX),contentY(localY)); return true; }
            String control = RxShell.headerAt(localX, localY);
            if (control != null) {
                if (control.equals("close")) close();
                dev.makcimtecak.rxgui.client.feature.StaffRuntime.sound();
                return true;
            }
            RxCategory clickedCategory = categoryAt(localX, localY);
            if (clickedCategory != null) {
                navigate(clickedCategory.label());
                return true;
            }
            if (overContent(contentX(localX),contentY(localY))&&content.click(contentX(localX), contentY(localY))) return true;
            if (localX >= 0 && localX <= panelWidth()
                    && localY >= 0 && localY < RxShell.HEADER) {
                dragging = true;
                dragX = (float) mouseX / scale;
                dragY = (float) mouseY / scale;
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (dragging && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            float scale = uiScale();
            float currentX = (float) mouseX / scale;
            float currentY = (float) mouseY / scale;
            offsetX += currentX - dragX;
            offsetY += currentY - dragY;
            dragX = currentX;
            dragY = currentY;
            // Keep the entire panel reachable, even when dragged to a screen edge.
            float maxX = Math.max(0, (width / scale - panelWidth()) / 2 - 16);
            float maxY = Math.max(0, (height / scale - panelHeight()) / 2 - 16);
            offsetX = Math.clamp(offsetX, -maxX, maxX);
            offsetY = Math.clamp(offsetY, -maxY, maxY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && dragging) {
            dragging = false;
            StaffConfig config = StaffConfig.get();
            config.panelX = offsetX;
            config.panelY = offsetY;
            config.save();
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public void close() {
        if (closingAt == 0) {
            long now = System.nanoTime();
            closeFrom = visibility(now);
            closingAt = now;
            dragging = false;
            dev.makcimtecak.rxgui.client.feature.StaffSounds.close();
        }
    }

    @Override
    public void removed() {
        dragging = false;
        canvas.reset();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    private float visibility(long now) {
        if (closingAt != 0) {
            float progress = Math.clamp((now - closingAt) / 1_000_000f / CLOSE_MILLIS, 0, 1);
            return closeFrom * (1 - progress * progress);
        }
        float progress = Math.clamp((now - openedAt) / 1_000_000f / OPEN_MILLIS, 0, 1);
        return 1 - (1 - progress) * (1 - progress);
    }

    private float uiScale() {
        // Same proportions as the reference, independent of Minecraft's GUI scale.
        return RxLayout.scale(width, height, panelWidth(), panelHeight());
    }
    /** Side drawer opening: starts a moment after the panel, eased out. */
    private float drawer(long now) {
        float progress = Math.clamp(((now - openedAt) / 1_000_000f - 60) / DRAWER_MILLIS, 0, 1);
        return 1 - (1 - progress) * (1 - progress) * (1 - progress);
    }
    private float panelWidth() { return RxShell.WIDTH; }
    private float panelHeight() { return RxShell.HEIGHT; }
    private float contentOffsetX() { return RxShell.CONTENT_X; }
    private float categoryY(RxCategory category) { return RxShell.categoryY(category); }
    private RxCategory categoryAt(float x, float y) { return RxShell.categoryAt(x, y); }
    private boolean overClose(float x, float y) { return RxShell.overClose(x, y); }

    private float slideY(float visibility) {
        return (1 - visibility) * 12;
    }
    private float contentX(float x) { return (x-contentOffsetX())/RxLayout.CONTENT_SCALE; }
    private float contentY(float y) { return (y-RxLayout.CONTENT_Y-pageMotion)/RxLayout.CONTENT_SCALE; }
    private static boolean overContent(float x,float y) { return x>=RxStyle.X&&x<RxStyle.X+RxStyle.W&&y>=56&&y<626; }

    private void beginPass(float pixelScale, float x, float y, float visibility) {
        canvas.pose().scale(pixelScale);
        canvas.pose().translate(x, y);
        canvas.pushOpacity(visibility);
    }

    private float panelX(float scale) {
        float max = Math.max(0, (width / scale - panelWidth()) / 2 - 16);
        offsetX = Math.clamp(offsetX, -max, max);
        return (width / scale - panelWidth()) / 2 + offsetX;
    }

    private float panelY(float scale) {
        float max = Math.max(0, (height / scale - panelHeight()) / 2 - 16);
        offsetY = Math.clamp(offsetY, -max, max);
        return (height / scale - panelHeight()) / 2 + offsetY;
    }
}
