package dev.makcimtecak.rxgui.client;

import dev.makcimtecak.rxgui.client.feature.*;
import net.glintwein.ui.render.command.Context;
import net.glintwein.ui.data.BorderRadius;
import net.minecraft.client.MinecraftClient;

/** Lightweight native OpenGL overlay. No blur capture or allocations of GPU textures per frame. */
public final class StaffCheckHud {
    private static final Context CANVAS = new Context();
    private StaffCheckHud() { }
    public static boolean visible() {
        MinecraftClient c=MinecraftClient.getInstance();
        return StaffConfig.get().checkHudEnabled&&StaffRuntime.allowed()&&!c.options.hudHidden&&c.getOverlay()==null&&!(c.currentScreen instanceof RxStaffScreen)&&RxFonts.isReady()&&StaffLiveData.check()!=null;
    }
    public static void render() {
        if(!visible())return;
        MinecraftClient client=MinecraftClient.getInstance();
        RxStyle.beginFrame();
        onScreen(()->renderOverlay(client));
    }
    /** Post-render listeners run after Minecraft presents; draw into the window framebuffer, then restore. */
    static void onScreen(Runnable draw) {
        MinecraftClient client=MinecraftClient.getInstance();
        int framebuffer=org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int[] viewport=new int[4]; org.lwjgl.opengl.GL11.glGetIntegerv(org.lwjgl.opengl.GL11.GL_VIEWPORT,viewport);
        com.mojang.blaze3d.opengl.GlStateManager._glBindFramebuffer(org.lwjgl.opengl.GL30.GL_DRAW_FRAMEBUFFER,0);
        com.mojang.blaze3d.opengl.GlStateManager._viewport(0,0,client.getWindow().getFramebufferWidth(),client.getWindow().getFramebufferHeight());
        try { draw.run(); }
        finally {
            com.mojang.blaze3d.opengl.GlStateManager._glBindFramebuffer(org.lwjgl.opengl.GL30.GL_DRAW_FRAMEBUFFER,framebuffer);
            com.mojang.blaze3d.opengl.GlStateManager._viewport(viewport[0],viewport[1],viewport[2],viewport[3]);
        }
    }
    static final float W=314,H=118;
    /** Overlay units per framebuffer pixel, shared with the toasts and the layout editor. */
    public static float scale(MinecraftClient client) {
        return Math.max(.65f,Math.min(client.getWindow().getFramebufferWidth()/1920f,client.getWindow().getFramebufferHeight()/1080f));
    }
    /** Top-left corner: the dragged position (a share of the free space) or the default top-left corner. */
    static float[] position(float sw,float sh) {
        StaffConfig config=StaffConfig.get();
        if(config.hudX>=0&&config.hudY>=0)return new float[]{config.hudX*Math.max(0,sw-W),config.hudY*Math.max(0,sh-H)};
        int corner=config.checkHudCorner;
        return new float[]{corner%2==0?24:Math.max(24,sw-338),corner<2?28:Math.max(28,sh-168)};
    }
    private static void renderOverlay(MinecraftClient client) {
        float scale=scale(client);
        float sw=client.getWindow().getFramebufferWidth()/scale,sh=client.getWindow().getFramebufferHeight()/scale;
        float[] at=position(sw,sh);
        CANVAS.pose().scale(scale); draw(CANVAS,at[0],at[1]); CANVAS.execute();
    }
    static void draw(Context c,float x,float y) {
        var check=StaffLiveData.check(); if(check==null)return;
        // Reminder pulse: a rim behind the opaque card, warning colour at one minute, danger when time is up.
        float pulse=StaffCheckReminder.flash(check.remainingNow());
        if(pulse>0)c.drawRect(x-3,y-3,W+6,H+6,new BorderRadius(15),RxStyle.alpha(StaffCheckReminder.timeUp()?RxStyle.DANGER:RxStyle.WARNING,Math.round(255*pulse)));
        draw(c,x,y,check.player(),check.remainingNow(),check.allocated(),StaffLiveData.checksFresh());
    }
    /** The measured HUD layout; the layout editor draws it with sample values. */
    static void draw(Context c,float x,float y,String player,long remaining,long allocated,boolean fresh) {
        int accent=remaining<=60000&&fresh?RxStyle.WARNING:RxStyle.accent();
        RxStyle.frame(c,x,y,314,118,12,RxStyle.SURFACE,RxStyle.EDGE_STRONG);
        RxIcon.draw(c,"check",x+17,y+16,18,accent);
        RxText.line(c,tr("ПРОВЕРКА","CHECK"),x+44,y+20,171,10,RxStyle.MUTED,true);
        RxText.line(c,fresh?(remaining==0?tr("ВРЕМЯ","TIME"):"LIVE"):tr("СВЯЗЬ?","SYNC?"),x+250,y+20,49,9,accent,true);
        RxText.line(c,player,x+17,y+49,190,18,RxStyle.TEXT,true);
        RxText.line(c,fresh?duration(remaining):"--:--",x+211,y+48,86,20,accent,true);
        c.drawRect(x+17,y+81,280,3,new BorderRadius(1.5f),RxStyle.ink(0x20));
        if(fresh&&remaining>0)c.drawRect(x+17,y+81,280*Math.clamp((float)remaining/Math.max(1,allocated),0,1),3,new BorderRadius(1.5f),accent);
        RxText.line(c,fresh?(remaining==0?tr("Время истекло • выберите вердикт","Time expired • choose a verdict"):tr("Управление: клавиша 0, раздел Модерация","Manage: key 0, Moderation")):tr("Нет актуального ответа сервера","Waiting for a fresh server update"),x+17,y+95,280,9,RxStyle.MUTED,false);
    }
    static String duration(long millis) { long seconds=(millis+999)/1000;return String.format(java.util.Locale.ROOT,"%02d:%02d",seconds/60,seconds%60); }
    private static String tr(String ru,String en) {return StaffConfig.get().text(ru,en);}
}
