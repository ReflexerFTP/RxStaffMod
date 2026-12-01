package dev.makcimtecak.rxgui.client.feature;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.Style;
import net.minecraft.text.Text;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Captures this client's actions and the server's actual punishment feedback. */
public final class StaffStatisticsRuntime {
    private static final Pattern DAYS = Pattern.compile("(?iu)([1-9][0-9]*)\\s*(?:дн|день|дней|days?)");
    private StaffStatisticsRuntime() { }

    public static void initialize() {
        StaffStatistics.get();
        ClientSendMessageEvents.COMMAND.register(StaffStatisticsRuntime::outgoingCommand);
        ClientReceiveMessageEvents.GAME.register(StaffStatisticsRuntime::serverMessage);
        ClientTickEvents.END_CLIENT_TICK.register(client -> StaffStatistics.get().tick());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> StaffStatistics.get().disconnect());
    }

    public static void outgoingCommand(String command) {
        if (!StaffRuntime.allowed()) return;
        StaffStatistics.get().recordCommand(command, moderatorId(), moderatorName(), server());
    }

    public static void serverMessage(Text message, boolean overlay) {
        if (overlay || !StaffRuntime.allowed()) return;
        String body = message.getString();
        // Player text and quoted commands are not server acknowledgments.
        if (body.contains("➭") || body.strip().startsWith("[ᴍsɢ]")) return;
        StaffStatistics.get().observeMessage(feedbackText(message), moderatorId(), moderatorName(), server());
    }

    public static String feedbackText(Text message) {
        Set<String> hoverText = new LinkedHashSet<>();
        message.visit((Style style, String part) -> {
            HoverEvent hover = style.getHoverEvent();
            Text value = hover == null ? null : hover.getValue(HoverEvent.Action.SHOW_TEXT);
            if (value != null && !value.getString().isBlank()) hoverText.add(value.getString());
            return Optional.empty();
        }, Style.EMPTY);
        return message.getString() + (hoverText.isEmpty() ? "" : "\n" + String.join("\n", hoverText));
    }

    public static void checkVerdict(String player, String title, List<String> lore) {
        if (!StaffRuntime.allowed() || !StaffRuntime.validPlayer(player)) return;
        String details = String.join("\n", lore).replaceAll("(?i)§[0-9a-fk-orx]", "");
        String lower = details.toLowerCase(Locale.ROOT);
        if (!lower.contains("бан") && !lower.contains("ban")) return;
        Matcher days = DAYS.matcher(details);
        if (!days.find()) return; // No guessed duration for a renamed or unknown menu item.
        String reason = title.replaceAll("(?i)§[0-9a-fk-orx]", "").replaceAll("^\\[[^]]*]\\s*", "").strip();
        for (String line : lore) {
            int index = line.toLowerCase(Locale.ROOT).indexOf("причина:");
            if (index >= 0) { reason = line.substring(index + "причина:".length()).strip(); break; }
        }
        StaffStatistics.get().recordVerdict(player, reason, days.group(1) + "d", lower.contains("ip"),
                moderatorId(), moderatorName(), server());
    }

    public static String moderatorId() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null) return client.player.getUuidAsString();
        return client.getSession().getUuidOrNull() == null ? java.util.UUID.nameUUIDFromBytes(
                ("OfflinePlayer:" + moderatorName()).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString()
                : client.getSession().getUuidOrNull().toString();
    }

    public static String moderatorName() {
        MinecraftClient client = MinecraftClient.getInstance();
        return client.player != null ? client.player.getGameProfile().getName() : client.getSession().getUsername();
    }

    public static String server() {
        var server = MinecraftClient.getInstance().getCurrentServerEntry();
        return server == null || server.address == null ? "" : server.address.strip().toLowerCase(Locale.ROOT);
    }
}
