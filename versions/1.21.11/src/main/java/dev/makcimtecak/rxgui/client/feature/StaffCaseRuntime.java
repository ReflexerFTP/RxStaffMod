package dev.makcimtecak.rxgui.client.feature;

import dev.makcimtecak.rxgui.client.RxStaffScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import java.util.*;

/** Session-bound chat selections and confirmed RxChecker lifecycle events. */
public final class StaffCaseRuntime {
    public record Capture(String id, String owner, String server, String player, long time, String message) { }
    private static final Map<String, Capture> captures = new LinkedHashMap<>();
    private static String connectedOwner = "", connectedServer = "", lastToken = "";
    private StaffCaseRuntime() { }
    public static void joined() { clear(); connectedOwner = StaffStatisticsRuntime.moderatorId(); connectedServer = StaffStatisticsRuntime.server(); }
    public static void tick() {
        if (StaffRuntime.allowed()) {
            connectedOwner = StaffStatisticsRuntime.moderatorId(); connectedServer = StaffStatisticsRuntime.server();
            StaffJournal.get().pulse(connectedOwner);
        } else if (!connectedOwner.isEmpty()) disconnected();
    }
    public static void disconnected() {
        if (!connectedOwner.isEmpty()) StaffJournal.get().disconnect(connectedOwner, connectedServer);
        connectedOwner = ""; connectedServer = ""; clear();
    }
    public static void clear() { captures.clear(); lastToken = ""; }
    public static String capture(String player, Text message) {
        String id = UUID.randomUUID().toString();
        captures.put(id, new Capture(id, StaffStatisticsRuntime.moderatorId(), StaffStatisticsRuntime.server(), player, System.currentTimeMillis(), message.getString()));
        while (captures.size() > 1000) captures.remove(captures.keySet().iterator().next());
        lastToken = id; return id;
    }
    public static Capture selected(String id) {
        Capture c = captures.get(id);
        return c != null && c.owner.equals(StaffStatisticsRuntime.moderatorId()) && c.server.equals(StaffStatisticsRuntime.server()) ? c : null;
    }
    public static String lastToken() { return lastToken; }
    public static boolean saveEvidence(String token, String reason, String punishmentId) {
        Capture c = selected(token); if (!StaffRuntime.allowed() || c == null) return false;
        return StaffJournal.get().evidence(c.id, c.owner, c.server, c.player, c.time, c.message, reason, punishmentId) != null;
    }
    public static void attachEvidence(String token, StaffRule rule, String player) {
        attachEvidence(token, rule.command(player).orElse(""), rule.title(StaffConfig.get().english()), player);
    }
    public static void attachEvidence(String token, String sent, String reason, String player) {
        Capture c = selected(token); if (c == null || !c.player.equalsIgnoreCase(player)) return;
        String command = sent.replaceFirst("^/", "");
        String punishment = StaffStatistics.get().entries(c.owner, c.server).stream().filter(e -> e.player().equalsIgnoreCase(player)
                && e.command().equals(command) && System.currentTimeMillis() - e.createdAt() < 5000).map(StaffPunishment::id).findFirst().orElse("");
        saveEvidence(token, reason, punishment);
    }
    public static void serverMessage(Text message, boolean overlay) {
        if (overlay || !StaffRuntime.allowed()) return;
        var event = StaffCheckFeedback.parse(message.getString()); if (event == null) return;
        String owner = StaffStatisticsRuntime.moderatorId(), server = StaffStatisticsRuntime.server();
        if (event.status().equals("active")) StaffJournal.get().startCheck(owner, server, event.player());
        else {
            StaffJournal.get().endCheck(owner, server, event.player(), event.status());
            StaffConfig config = StaffConfig.get();
            if (config.checkEnabled && config.resetReportsAfterCheck) StaffReportReset.request(event.player());
        }
    }
}
