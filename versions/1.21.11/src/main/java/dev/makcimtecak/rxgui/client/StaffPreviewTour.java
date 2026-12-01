package dev.makcimtecak.rxgui.client;

import dev.makcimtecak.rxgui.client.feature.StaffConfig;
import dev.makcimtecak.rxgui.client.feature.StaffPreview;
import net.minecraft.client.MinecraftClient;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Preview build + {@code -Drxstaff.tour=<gameDir>} only: opens the panel on the title screen, walks every section,
 * a few accents and large English text, saves screenshots to {@code <gameDir>/screenshots/rxtour-*.png} and quits.
 * Used to review the UI without clicking through it by hand. Release jars never run this.
 */
public final class StaffPreviewTour {
    private static final String DIR = System.getProperty("rxstaff.tour");
    private record Step(String category, String file, boolean english, float textScale, float windowScale, String accent) {
        Step(String category, String file) { this(category, file, false, 1, 1, "violet"); }
    }
    private static final List<Step> STEPS = new ArrayList<>();
    private static int index = -1, wait = 90;
    private static boolean verified, shotRequested;
    private static String pendingShot;
    private static RxStaffScreen screen;

    private StaffPreviewTour() { }

    public static boolean active() { return StaffPreview.ENABLED && DIR != null; }

    static {
        String[] all = {"Overview", "Moder", "Reports", "Chat", "Rules", "StaffChat", "Team", "Statistics", "Shifts", "Bind", "Visuals"};
        for (String category : all) STEPS.add(new Step(category, "ru-" + category));
        for (String accent : new String[]{"mono", "ocean", "rose"}) STEPS.add(new Step("Overview", "accent-" + accent + "-Overview", false, 1, 1, accent));
        for (float window : new float[]{.8f, 1.3f}) for (String category : new String[]{"Overview", "Rules", "Visuals", "Team"})
            STEPS.add(new Step(category, "large-" + Math.round(window * 100) + "-" + category, false, 1.25f, window, "violet"));
        if(Boolean.getBoolean("rxstaff.tour.quick")) STEPS.removeIf(s -> !List.of("Overview","Visuals","Rules","Team").contains(s.category()));
    }

    /**
     * 1.21.11 draws the panel into the window after Minecraft's own frame, so a screenshot of the game
     * framebuffer would miss it. Read the window's back buffer right after the native pass instead.
     */
    static void afterNativeFrame() {
        String name = pendingShot;
        if (!active() || name == null) return;
        var window = MinecraftClient.getInstance().getWindow();
        int width = window.getFramebufferWidth(), height = window.getFramebufferHeight();
        int previous = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER_BINDING);
        java.nio.ByteBuffer pixels = org.lwjgl.BufferUtils.createByteBuffer(width * height * 4);
        org.lwjgl.opengl.GL30.glBindFramebuffer(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER, 0);
        org.lwjgl.opengl.GL11.glReadBuffer(org.lwjgl.opengl.GL11.GL_BACK);
        org.lwjgl.opengl.GL11.glPixelStorei(org.lwjgl.opengl.GL11.GL_PACK_ALIGNMENT, 1);
        org.lwjgl.opengl.GL11.glReadPixels(0, 0, width, height, org.lwjgl.opengl.GL11.GL_RGBA, org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE, pixels);
        org.lwjgl.opengl.GL30.glBindFramebuffer(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER, previous);
        java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(width, height, java.awt.image.BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
            int i = ((height - 1 - y) * width + x) * 4;
            image.setRGB(x, y, (pixels.get(i) & 0xFF) << 16 | (pixels.get(i + 1) & 0xFF) << 8 | pixels.get(i + 2) & 0xFF);
        }
        try {
            File dir = new File(DIR, "screenshots");
            dir.mkdirs();
            javax.imageio.ImageIO.write(image, "png", new File(dir, name));
        } catch (java.io.IOException e) { throw new IllegalStateException("Cannot save " + name, e); }
        System.out.println("[RxStaff QA] Screenshot " + index + ": " + name);
        pendingShot = null;
    }

    static void tick(MinecraftClient client) {
        if (!active() || !RxFonts.isReady() || client.getOverlay() != null) return;
        if (index >= STEPS.size() || --wait > 0) return;
        if(index>=0&&!verified) {
            screen.verifyForTour();
            verified=true;
            wait=12;
            return;
        }
        if (index >= 0 && !shotRequested) {
            Step done = STEPS.get(index);
            int error=org.lwjgl.opengl.GL11.glGetError();
            if(error!=org.lwjgl.opengl.GL11.GL_NO_ERROR) throw new IllegalStateException("OpenGL error in "+done.file()+": "+error);
            pendingShot = "rxtour-" + String.format("%02d", index) + "-" + done.file() + ".png";
            shotRequested = true;
            return;
        }
        if (pendingShot != null) return; // taken by the next native frame
        shotRequested = false;
        index++;
        if (index >= STEPS.size()) { System.out.println("[RxStaff QA] PASS all "+STEPS.size()+" views"); client.scheduleStop(); return; }
        Step step = STEPS.get(index);
        StaffConfig config = StaffConfig.get();
        config.textScale = step.textScale();
        config.theme = step.accent();
        config.windowScale = step.windowScale();
        config.soundsEnabled = false;
        if (!(client.currentScreen instanceof RxStaffScreen current) || current != screen || index%12==0) {
            screen = new RxStaffScreen();
            client.setScreen(screen);
        }
        screen.showForTour(step.category());
        verified=false;
        wait = 24;
    }
}
