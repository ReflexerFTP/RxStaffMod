package dev.makcimtecak.rxgui.client;

import dev.makcimtecak.rxgui.client.feature.StaffConfig;
import dev.makcimtecak.rxgui.client.feature.StaffPreview;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.ScreenshotRecorder;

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
    private static boolean verified;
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

    static void tick(MinecraftClient client) {
        if (!active() || !RxFonts.isReady() || client.getOverlay() != null) return;
        if (--wait > 0) return;
        if(index>=0&&!verified) {
            screen.verifyForTour();
            verified=true;
            wait=12;
            return;
        }
        if (index >= 0) {
            Step done = STEPS.get(index);
            int error=org.lwjgl.opengl.GL11.glGetError();
            if(error!=org.lwjgl.opengl.GL11.GL_NO_ERROR) throw new IllegalStateException("OpenGL error in "+done.file()+": "+error);
            ScreenshotRecorder.saveScreenshot(new File(DIR), "rxtour-" + String.format("%02d", index) + "-" + done.file() + ".png",
                    client.getFramebuffer(), message -> { });
            System.out.println("[RxStaff QA] Screenshot "+index+": "+done.file());
        }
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
