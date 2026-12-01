package dev.makcimtecak.rxgui.client;

import dev.makcimtecak.rxgui.client.feature.StaffConfig;

final class RxLayout {
    static final float WIDTH = 1080, HEIGHT = 708, CONTENT_SCALE = 1;
    static final float CONTENT_X = 24, CONTENT_Y = 12;
    private RxLayout() { }
    static float scale(int width, int height) {
        return scale(width,height,WIDTH,HEIGHT);
    }
    static float scale(int width,int height,float panelW,float panelH) {
        // Use the available screen area for readable labels, independently of Minecraft GUI scale.
        float wanted = Math.min(width * .86f / panelW, height * .88f / panelH) * StaffConfig.get().windowScale;
        return Math.max(.01f, Math.min(wanted, Math.min(width / (panelW+32), height / (panelH+32))));
    }
}
