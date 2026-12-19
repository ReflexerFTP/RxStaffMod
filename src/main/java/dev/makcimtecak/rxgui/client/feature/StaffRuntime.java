package dev.makcimtecak.rxgui.client.feature;

import com.mojang.brigadier.arguments.StringArgumentType;
import dev.makcimtecak.rxgui.client.RxStaffScreen;
import dev.makcimtecak.rxgui.client.ServerMenuScreen;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.hit.EntityHitResult;
import org.lwjgl.glfw.GLFW;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Collection;
import java.util.ArrayList;
import java.util.List;

/** All server-facing operations share the same connection and feature gate. */
public final class StaffRuntime {
    private static final Map<String, Boolean> DOWN = new HashMap<>();
    private static boolean wasAllowed;

    private StaffRuntime() { }

    public static void initialize() {
        StaffConfig.get();
        StaffRules.all();
        StaffChatLexicon.get();
        StaffStatisticsRuntime.initialize();
        StaffJournal.get();
        ClientReceiveMessageEvents.GAME.register(StaffCaseRuntime::serverMessage);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> StaffCaseRuntime.disconnected());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear(client));
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            DOWN.clear();
            StaffServerMenus.clear();
            StaffCaseRuntime.joined();
        });
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registry) -> dispatcher.register(
                ClientCommandManager.literal("rxstaff").then(ClientCommandManager.literal("mute")
                        .then(ClientCommandManager.argument("player", StringArgumentType.word()).executes(context -> {
                            openMute(StringArgumentType.getString(context, "player"));
                            return 1;
                        }).then(ClientCommandManager.argument("message", StringArgumentType.word()).executes(context -> {
                            openMute(StringArgumentType.getString(context, "player"), StringArgumentType.getString(context, "message")); return 1;
                        }))))
));
        ClientReceiveMessageEvents.ALLOW_CHAT.register((message, signed, sender, params, timestamp) -> {
            if (!allowed()) return true;
            String player = sender != null && validPlayer(sender.getName()) ? sender.getName()
                    : StaffChatFormat.findPlayer(message.getString(), onlinePlayers());
            if (player == null) return true;
            Text decorated = playerMessage(message, player);
            if (decorated == message) return true;
            MinecraftClient.getInstance().inGameHud.getChatHud().addMessage(decorated);
            return false;
        });
        // Paper chat plugins can send all public chat as GameMessage packets.
        // Modify that path in place, preserving vanilla delivery and other styles.
        ClientReceiveMessageEvents.MODIFY_GAME.register((message, overlay) -> {
            if (overlay || !allowed()) return message;
            String player = StaffChatFormat.findPlayer(message.getString(), onlinePlayers());
            return player == null ? message : playerMessage(message, player);
        });
    }

    private static Text playerMessage(Text message, String player) {
        StaffConfig config = StaffConfig.get();
        String token = StaffCaseRuntime.capture(player, message);
        StaffNicknames.seen(onlinePlayers(), System.currentTimeMillis());
        Text visible = StaffChatHighlight.apply(message, player, config.chatHighlightEnabled ? StaffChatLexicon.get() : null,
                config.chatAdsEnabled, config.chatFloodEnabled, token);
        return StaffChatMessages.decorate(visible, player, config.mutedEnabled,
                StaffTheme.fromId(config.theme).accent(System.currentTimeMillis()), token);
    }

    public static Collection<String> onlinePlayers() {
        MinecraftClient client = MinecraftClient.getInstance();
        Collection<String> players = new ArrayList<>();
        if (client.getNetworkHandler() != null) client.getNetworkHandler().getPlayerList()
                .forEach(entry -> players.add(entry.getProfile().getName()));
        // A moderator in vanish may be absent from the tab list, but their own
        // player profile is still authoritative for their outgoing public chat.
        if (client.player != null) players.add(client.player.getGameProfile().getName());
        return players;
    }

    public static boolean matchesServer(String name, String address) {
        return (name != null && name.toLowerCase(Locale.ROOT).contains("infinitybox"))
                || (address != null && address.toLowerCase(Locale.ROOT).contains("infinitybox"));
    }

    /** Connected to InfinityBox; says nothing about permissions. */
    public static boolean connected() {
        MinecraftClient client = MinecraftClient.getInstance();
        ServerInfo server = client.getCurrentServerEntry();
        if (StaffPreview.TOUR) return true;
        if (StaffPreview.ENABLED) return client.player != null && client.getNetworkHandler() != null;
        return client.player != null && client.getNetworkHandler() != null && !client.isInSingleplayer()
                && server != null && matchesServer(server.name, server.address);
    }

    /**
     * With RxTeam on the server every feature needs the server-granted rxteam.gui permission.
     * Without RxTeam (servers still on RxChecker/RxReport 1.2) the mod behaves as before: InfinityBox only, no team sections.
     */
    public static boolean allowed() {
        return connected() && (StaffTeam.permitted("gui") || StaffTeam.legacy());
    }

    public static boolean validPlayer(String player) {
        return player != null && player.matches("[A-Za-z0-9_]{3,16}");
    }

    public static boolean enabled(String id) {
        StaffConfig c = StaffConfig.get();
        return switch (id) {
            case "highlight" -> c.chatHighlightEnabled;
            case "check" -> c.checkEnabled;
            case "holder" -> c.holderEnabled;
            case "rules" -> true;
            case "phrases" -> c.checkEnabled;
            case "staffchat" -> StaffTeam.permitted("chat");
            default -> false;
        };
    }

    public static void tick(MinecraftClient client) {
        StaffCaseRuntime.tick();
        boolean active = allowed();
        if (!active) {
            if (wasAllowed) clear(client);
            wasAllowed = false;
            return;
        }
        wasAllowed = true;
        StaffServerMenus.tick(client);
        StaffCheckReminder.tick();
        long window = client.getWindow().getHandle();
        for (String id : new String[]{"holder", "check", "phrases", "rules", "staffchat"}) {
            int key = StaffConfig.get().binds.getOrDefault(id, -1);
            boolean down = key >= GLFW.GLFW_KEY_SPACE && key <= GLFW.GLFW_KEY_LAST
                    && GLFW.glfwGetKey(window, key) == GLFW.GLFW_PRESS;
            boolean previous = DOWN.getOrDefault(id, false);
            DOWN.put(id, down);
            if (id.equals("holder") && client.currentScreen instanceof RxStaffScreen screen && screen.isHolder()) {
                if (!down || !enabled(id)) screen.close();
            }
            if (!enabled(id) || !down || previous || client.currentScreen != null) continue;
            switch (id) {
                case "holder" -> {
                    if (client.crosshairTarget instanceof EntityHitResult hit
                            && hit.getEntity() instanceof PlayerEntity player && player != client.player) {
                        client.setScreen(RxStaffScreen.holder(player.getGameProfile().getName()));
                        sound();
                    }
                }
                case "check" -> openReports();
                case "rules" -> client.setScreen(RxStaffScreen.category("Rules"));
                case "phrases" -> { client.setScreen(RxStaffScreen.phrases()); sound(); }
                case "staffchat" -> { client.setScreen(RxStaffScreen.category("StaffChat")); sound(); }
                default -> { }
            }
        }
    }

    private static void clear(MinecraftClient client) {
        DOWN.clear();
        StaffServerMenus.clear();
        if (client.currentScreen instanceof ServerMenuScreen screen) screen.close();
        else if (client.currentScreen instanceof RxStaffScreen) client.setScreen(null);
    }

    public static void openMute(String player) {
        openMute(player, "");
    }

    public static void openMute(String player, String token) {
        if (!allowed() || !StaffConfig.get().mutedEnabled) return;
        if (!validPlayer(player)) return;
        closeContainer();
        MinecraftClient.getInstance().setScreen(RxStaffScreen.mute(player, token));
        sound();
    }

    public static void openReports() {
        if (!allowed() || !StaffConfig.get().checkEnabled) return;
        closeContainer();
        MinecraftClient.getInstance().setScreen(null);
        StaffServerMenus.expectReports();
        sendCommand("reports");
    }

    public static void openChecks() {
        if (!allowed() || !StaffConfig.get().checkEnabled) return;
        closeContainer();
        MinecraftClient.getInstance().setScreen(null);
        StaffServerMenus.expectChecks();
        sendCommand("check menu");
    }

    public static void openCheckTarget(String player) {
        if (!allowed() || !StaffConfig.get().checkEnabled || !validPlayer(player)) return;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player.currentScreenHandler != client.player.playerScreenHandler) client.player.closeHandledScreen();
        client.setScreen(RxStaffScreen.check(player));
    }

    public static boolean startCheck(String player, int minutes) {
        return StaffConfig.get().checkEnabled && validPlayer(player) && minutes >= 1 && minutes <= 60
                && sendCommand("check start " + player + " " + minutes);
    }

    public static boolean punish(StaffRule rule, String player, boolean mute) {
        if (!allowed() || !(mute ? StaffConfig.get().mutedEnabled : StaffConfig.get().holderEnabled)) return false;
        if (rule.chat() != mute) return false;
        return rule.command(player).map(StaffRuntime::sendCommand).orElse(false);
    }

    /** Mute for several chat rules at once; one rule sends its usual command. */
    public static boolean punishMute(List<StaffRule> rules, String player) {
        if (!allowed() || !StaffConfig.get().mutedEnabled) return false;
        return StaffRule.muteCommand(rules, player).map(StaffRuntime::sendCommand).orElse(false);
    }

    public static boolean sendCommand(String command) {
        if (!allowed() || command == null || command.contains("\n") || command.contains("\r")) return false;
        String clean = command.trim();
        if (clean.startsWith("/")) clean = clean.substring(1);
        if (clean.isEmpty() || clean.length() > 256) return false;
        // Preview never talks to a server: show what would have been sent instead.
        if (StaffPreview.ENABLED) { notice("[Preview] /" + clean); return true; }
        MinecraftClient.getInstance().getNetworkHandler().sendChatCommand(clean);
        return true;
    }

    public static void sound() {
        StaffSounds.click();
    }

    public static void closeContainer() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.currentScreen instanceof ServerMenuScreen screen) screen.close();
        else if (client.player != null && client.player.currentScreenHandler != client.player.playerScreenHandler)
            client.player.closeHandledScreen();
    }

    public static void notice(String message) {
        MinecraftClient.getInstance().inGameHud.getChatHud().addMessage(Text.literal("[RxStaff] " + message));
    }
}
