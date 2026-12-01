package dev.makcimtecak.rxgui.client.feature;

import dev.makcimtecak.rxgui.client.ServerMenuScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;

import java.util.Locale;

/** Uses the plugins' existing, permission-checked vanilla inventory protocol. */
public final class StaffServerMenus {
    public enum Family { REPORTS, CHECKS }

    private static Family expected;
    private static long expiresAt;
    private static final long TIMEOUT_NANOS = 45_000_000_000L;

    private StaffServerMenus() { }

    public static void expectReports() { expect(Family.REPORTS); }
    public static void expectChecks() { expect(Family.CHECKS); }

    private static void expect(Family family) {
        if (!StaffConfig.get().checkEnabled) { clear(); return; }
        expected = family;
        touch();
    }

    public static void touch() { expiresAt = System.nanoTime() + TIMEOUT_NANOS; }

    public static void clear() {
        expected = null;
        expiresAt = 0;
    }

    public static void tick(MinecraftClient client) {
        if (!StaffRuntime.allowed() || !StaffConfig.get().checkEnabled || client.player == null) {
            if (client.currentScreen instanceof ServerMenuScreen screen) screen.close();
            clear();
            return;
        }
        if (client.currentScreen instanceof ServerMenuScreen screen) {
            if (!screen.hasCurrentHandler()) {
                client.setScreen(null);
                clear();
            } else {
                // An already-open server menu remains usable while it is visible.
                touch();
            }
            return;
        }
        if (expected == null) return;
        if (System.nanoTime() > expiresAt) {
            clear();
            return;
        }
        if (!(client.currentScreen instanceof GenericContainerScreen screen)) return;
        String title = screen.getTitle().getString();
        int containerSize = screen.getScreenHandler().getRows() * 9;
        if ((containerSize != 27 && containerSize != 54) || !matches(title, expected)) {
            clear();
            return;
        }
        ServerMenuScreen custom = new ServerMenuScreen(title, screen.getScreenHandler(), expected);
        // setScreen calls HandledScreen.removed() and handler.onClosed(). Keep
        // the live handler and its synchronization ID intact while changing its view.
        client.currentScreen = custom;
        custom.init(client, client.getWindow().getScaledWidth(), client.getWindow().getScaledHeight());
        touch();
    }

    private static boolean matches(String title, Family family) {
        String normalized = title.replaceAll("§[0-9a-fk-orx]", "").strip().toLowerCase(Locale.ROOT);
        if (family == Family.CHECKS) {
            return normalized.startsWith("проверка") || normalized.startsWith("check");
        }
        return normalized.startsWith("жалобы") || normalized.startsWith("управление ")
                || normalized.startsWith("удалить жалобы") || normalized.startsWith("reports")
                || normalized.startsWith("report ") || normalized.startsWith("manage ")
                || normalized.startsWith("management ") || normalized.startsWith("delete reports");
    }
}
