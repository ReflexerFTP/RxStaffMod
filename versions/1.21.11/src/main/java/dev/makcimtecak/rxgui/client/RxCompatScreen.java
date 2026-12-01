package dev.makcimtecak.rxgui.client;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.input.MouseInput;
import net.minecraft.text.Text;

/** Bridges the 1.21.11 input records and deferred GUI drawing to our OpenGL UI. */
public abstract class RxCompatScreen extends Screen {
    private int cursorX, cursorY;
    private float frameDelta;
    protected RxCompatScreen(Text title) { super(title); }

    @Override public final void render(DrawContext context, int x, int y, float delta) {
        cursorX = x; cursorY = y; frameDelta = delta;
    }
    public final void renderNativeFrame() {
        // A resize can arrive between UI ticks, including while the game is paused.
        // Refresh Glintwein's pixel projection before the deferred native pass.
        net.glintwein.ui.GlobalUIState.updateUIScale();
        int framebuffer = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int[] viewport = new int[4];
        org.lwjgl.opengl.GL11.glGetIntegerv(org.lwjgl.opengl.GL11.GL_VIEWPORT, viewport);
        // The GPU command encoder can leave an offscreen target bound after presenting.
        com.mojang.blaze3d.opengl.GlStateManager._glBindFramebuffer(org.lwjgl.opengl.GL30.GL_DRAW_FRAMEBUFFER, 0);
        com.mojang.blaze3d.opengl.GlStateManager._viewport(0, 0, client.getWindow().getFramebufferWidth(), client.getWindow().getFramebufferHeight());
        try { renderNative(cursorX, cursorY, frameDelta); }
        finally {
            com.mojang.blaze3d.opengl.GlStateManager._glBindFramebuffer(org.lwjgl.opengl.GL30.GL_DRAW_FRAMEBUFFER, framebuffer);
            com.mojang.blaze3d.opengl.GlStateManager._viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
        }
    }
    protected abstract void renderNative(int x, int y, float delta);

    @Override public final boolean keyPressed(KeyInput input) {
        return keyPressed(input.key(), input.scancode(), input.modifiers());
    }
    public boolean keyPressed(int key, int scan, int mods) { return super.keyPressed(new KeyInput(key, scan, mods)); }
    @Override public final boolean charTyped(CharInput input) {
        boolean handled = false;
        for (char ch : input.asString().toCharArray()) handled |= charTyped(ch, input.modifiers());
        return handled;
    }
    public boolean charTyped(char ch, int mods) { return super.charTyped(new CharInput(ch, mods)); }
    @Override public final boolean mouseClicked(Click click, boolean doubleClick) { return mouseClicked(click.x(), click.y(), click.button()); }
    public boolean mouseClicked(double x, double y, int button) { return super.mouseClicked(click(x, y, button), false); }
    @Override public final boolean mouseReleased(Click click) { return mouseReleased(click.x(), click.y(), click.button()); }
    public boolean mouseReleased(double x, double y, int button) { return super.mouseReleased(click(x, y, button)); }
    @Override public final boolean mouseDragged(Click click, double dx, double dy) { return mouseDragged(click.x(), click.y(), click.button(), dx, dy); }
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) { return super.mouseDragged(click(x, y, button), dx, dy); }
    private static Click click(double x, double y, int button) { return new Click(x, y, new MouseInput(button, 0)); }
}
