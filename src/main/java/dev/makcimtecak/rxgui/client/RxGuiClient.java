package dev.makcimtecak.rxgui.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.glintwein.Glintwein;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;
import dev.makcimtecak.rxgui.client.feature.StaffRuntime;
import dev.makcimtecak.rxgui.client.feature.StaffSounds;
import dev.makcimtecak.rxgui.client.feature.StaffTeam;

public final class RxGuiClient implements ClientModInitializer {
    private static KeyBinding openKey;
    private static long deniedNoticeAt;

    @Override
    public void onInitializeClient() {
        StaffRuntime.initialize();
        dev.makcimtecak.rxgui.client.feature.StaffLive.initialize();
        StaffTeam.initialize();
        StaffMarks.register();
        net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback.EVENT.register((context, tickCounter) -> {
            if (StaffCheckHud.visible()) { context.draw(); StaffCheckHud.render(); }
            if (StaffToasts.visible()) { context.draw(); StaffToasts.render(); }
        });
        openKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.rxgui.open", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_0, "key.categories.rxgui"));

        // Glintwein creates its renderer only after Minecraft's OpenGL context is ready.
        Glintwein.addInitListener(() -> {
            RxFonts.load();
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            dev.makcimtecak.rxgui.client.feature.StaffDiscord.shutdown();
            RxFonts.dispose();
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            StaffTeam.tick(client);
            StaffRuntime.tick(client);
            dev.makcimtecak.rxgui.client.feature.StaffDiscord.tick(client);
            dev.makcimtecak.rxgui.client.feature.StaffLive.tick(client);
            if (dev.makcimtecak.rxgui.client.feature.StaffPreview.ENABLED) StaffPreviewTour.tick(client);
            while (openKey.wasPressed()) {
                if (client.currentScreen != null || !RxFonts.isReady()) continue;
                if (StaffRuntime.allowed()) {
                    client.setScreen(new RxStaffScreen());
                    StaffSounds.open();
                } else if (StaffRuntime.connected() && System.currentTimeMillis() - deniedNoticeAt > 3000) {
                    // Explain why nothing opened instead of failing silently.
                    deniedNoticeAt = System.currentTimeMillis();
                    StaffRuntime.notice(StaffTeam.denialReason());
                }
            }
        });
    }

    static boolean matchesOpenKey(int keyCode, int scanCode) {
        return openKey != null && openKey.matchesKey(keyCode, scanCode);
    }

    static String openKeyLabel() {
        return openKey == null ? "0" : openKey.getBoundKeyLocalizedText().getString();
    }
}
