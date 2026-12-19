package dev.makcimtecak.rxgui.client.feature;

import com.google.gson.*;
import dev.makcimtecak.rxgui.client.RxStaffScreen;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;
import java.nio.charset.StandardCharsets;

/** Versioned UTF-8 JSON plugin channels understood by Bukkit and both Fabric builds. */
public final class StaffLive {
    private static long serial;
    private static final long[] pending = new long[2], sent = new long[2], next = new long[2];
    private static int page, sort, filter;
    private static boolean connected;
    private record Deferred(String action, StaffLiveData.Report report) { }
    private static int checkMinutes;
    private static String checkAction = "";
    private static Deferred deferred;
    private static long reportsReadyAt;
    /* Period scan: newest-first pages until the period starts (RxReport has no date filter of its own). */
    private static final int MAX_SCAN_PAGES = 10;
    private static int scanPage;
    private static final java.util.Map<String, StaffLiveData.Report> scanRows = new java.util.LinkedHashMap<>();
    private static boolean wasViewing;
    /** The pending report request belongs to StaffReportReset, so its answer must not move the visible queue. */
    private static boolean resetting;
    private StaffLive() { }
    public record Checks(String json) implements CustomPayload {
        public static final Id<Checks> ID = new Id<>(Identifier.of("rxstaff", "checks"));
        public static final PacketCodec<RegistryByteBuf, Checks> CODEC = new PacketCodec<>() {
            public Checks decode(RegistryByteBuf b) { return new Checks(read(b)); }
            public void encode(RegistryByteBuf b, Checks p) { b.writeBytes(p.json.getBytes(StandardCharsets.UTF_8)); }
        };
        public Id<Checks> getId() { return ID; }
    }
    public record Reports(String json) implements CustomPayload {
        public static final Id<Reports> ID = new Id<>(Identifier.of("rxstaff", "reports"));
        public static final PacketCodec<RegistryByteBuf, Reports> CODEC = new PacketCodec<>() {
            public Reports decode(RegistryByteBuf b) { return new Reports(read(b)); }
            public void encode(RegistryByteBuf b, Reports p) { b.writeBytes(p.json.getBytes(StandardCharsets.UTF_8)); }
        };
        public Id<Reports> getId() { return ID; }
    }
    private static String read(RegistryByteBuf b) {
        if (b.readableBytes() > 28000) { b.skipBytes(b.readableBytes()); return "{}"; }
        byte[] bytes = new byte[b.readableBytes()]; b.readBytes(bytes); return new String(bytes, StandardCharsets.UTF_8);
    }
    public static void initialize() {
        PayloadTypeRegistry.playS2C().register(Checks.ID, Checks.CODEC);
        PayloadTypeRegistry.playC2S().register(Checks.ID, Checks.CODEC);
        PayloadTypeRegistry.playS2C().register(Reports.ID, Reports.CODEC);
        PayloadTypeRegistry.playC2S().register(Reports.ID, Reports.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(Checks.ID, (p, c) -> receive(0, p.json));
        ClientPlayNetworking.registerGlobalReceiver(Reports.ID, (p, c) -> receive(1, p.json));
        ClientPlayConnectionEvents.JOIN.register((h, s, c) -> reset());
        ClientPlayConnectionEvents.DISCONNECT.register((h, c) -> reset());
    }
    public static void reset() {
        for (int i = 0; i < 2; i++) { pending[i] = next[i] = sent[i] = 0; }
        page = sort = filter = 0; connected = false; deferred = null; reportsReadyAt = 0; StaffLiveData.clear();
        scanPage = 0; scanRows.clear(); resetting = false; StaffReportReset.clear();
    }
    public static void tick(MinecraftClient client) {
        if (!StaffRuntime.allowed()) { if (connected) reset(); return; }
        connected = true;
        boolean viewing = client.currentScreen instanceof RxStaffScreen;
        StaffLiveData.viewing(viewing);
        if (viewing && !wasViewing) { scanPage = 0; scanRows.clear(); }
        wasViewing = viewing;
        long now = System.nanoTime();
        for (int i = 0; i < 2; i++) {
            if (!supported(i)) { StaffLiveData.unavailable(i == 0); pending[i] = 0; if (i == 1) { deferred = null; resetting = false; StaffReportReset.clear(); } continue; }
            if (pending[i] != 0 && now - sent[i] > 5_000_000_000L) {
                pending[i] = 0;
                if (i == 1 && resetting) { resetting = false; StaffReportReset.failed(); }
            }
            if (i == 1 && deferred != null) {
                if (pending[i] == 0 && now >= reportsReadyAt) {
                    Deferred request = deferred; deferred = null; send(i, request.action(), request.report());
                }
                continue;
            }
            if (i == 1 && !StaffReportReset.idle()) {
                if (pending[i] == 0 && now >= reportsReadyAt) sendReset(StaffReportReset.next());
                continue;
            }
            // The queue is polled while the panel is open, and slowly while closed only for player marks with others nearby.
            if (i == 1 && !(client.currentScreen instanceof RxStaffScreen) && !marksWanted(client)) continue;
            if (pending[i] == 0 && now >= next[i]) send(i, "snapshot", null);
        }
    }
    private static boolean marksWanted(MinecraftClient client) {
        return StaffConfig.get().playerMarksEnabled && client.world != null && client.world.getPlayers().size() > 1;
    }
    public static boolean busy() { return pending[1] != 0 || deferred != null; }
    /** Changes the period and starts a fresh scan; 0 returns to the plain server queue. */
    public static void period(int value) {
        StaffLiveData.period(value);
        scanPage = 0; scanRows.clear();
        if (busy()) return;
        send(1, "snapshot", null);
    }
    public static void browse(int requestedPage, int requestedSort, int requestedFilter) {
        // The period list is already complete on the client: paging, sorting and filters need no request.
        if (StaffLiveData.periodWanted()) { StaffLiveData.view(requestedPage, requestedSort, requestedFilter); return; }
        if (busy()) return;
        page = Math.max(0, requestedPage); sort = Math.clamp(requestedSort, 0, 2); filter = Math.clamp(requestedFilter, 0, 2);
        send(1, "snapshot", null);
    }
    public static boolean action(String action, StaffLiveData.Report report) {
        if (busy() || !StaffLiveData.reportsFresh() || !java.util.Set.of("claim", "release", "resolve").contains(action)) return false;
        return send(1, action, report);
    }
    /** RxChecker 1.3+: addtime/stop over the channel, answered with a fresh snapshot. Older servers fall back to commands. */
    public static boolean checkAction(String action, int minutes) {
        if (!StaffLiveData.checkActions() || pending[0] != 0 || !java.util.Set.of("addtime", "stop").contains(action)) return false;
        checkAction = action; checkMinutes = minutes;
        return send(0, action, null);
    }
    private static boolean supported(int i) { return StaffPreview.ENABLED || ClientPlayNetworking.canSend(i == 0 ? Checks.ID.id() : Reports.ID.id()); }
    private static boolean lastAction;

    /** One page of a period scan arrived: keep paging back in time, or publish the finished list. */
    private static void scanStep(boolean afterAction) {
        if (afterAction) { scanPage = 0; scanRows.clear(); deferred = new Deferred("snapshot", null); return; }
        java.util.List<StaffLiveData.Report> raw = StaffLiveData.rawReports();
        long since = StaffLiveData.serverTime() - StaffLiveData.periodMillis();
        for (StaffLiveData.Report report : raw) scanRows.putIfAbsent(report.id(), report);
        boolean reachedStart = raw.isEmpty() || raw.getLast().lastAt() < since;
        boolean lastPage = StaffLiveData.rawPage() + 1 >= StaffLiveData.rawPages();
        if (!reachedStart && !lastPage && scanPage + 1 < MAX_SCAN_PAGES) { scanPage++; deferred = new Deferred("snapshot", null); return; }
        StaffLiveData.publishPeriod(scanRows.values().stream().filter(report -> report.lastAt() >= since).toList(), !reachedStart && !lastPage);
        scanPage = 0; scanRows.clear();
    }

    private static boolean send(int i, String action, StaffLiveData.Report report) {
        if (!StaffRuntime.allowed() || !supported(i)) return false;
        // Respect Bukkit's rate limit even when a click follows a snapshot reply immediately.
        if (i == 1 && System.nanoTime() < reportsReadyAt) { deferred = new Deferred(action, report); return true; }
        JsonObject request = new JsonObject();
        request.addProperty("protocol", 1); request.addProperty("request", ++serial); request.addProperty("action", action);
        if (i == 0 && !action.equals("snapshot")) { request.addProperty("minutes", checkMinutes); checkAction = ""; }
        if (i == 1) {
            boolean scan = StaffLiveData.periodWanted();
            request.addProperty("page", scan ? scanPage : page);
            request.addProperty("sort", scan ? 1 : sort);
            request.addProperty("filter", scan ? 0 : filter);
            if (report != null) { request.addProperty("target", report.id()); request.addProperty("through", report.lastId()); }
        }
        pending[i] = serial; sent[i] = System.nanoTime();
        if (i == 1 && !action.equals("snapshot")) lastAction = true;
        if (i == 1) reportsReadyAt = sent[i] + 300_000_000L;
        // Checks: every second only while one runs (HUD timer); otherwise a slow heartbeat notices a new check.
        boolean open = MinecraftClient.getInstance().currentScreen instanceof RxStaffScreen;
        next[i] = sent[i] + (i == 0 ? (StaffLiveData.check() != null ? 1_000_000_000L : open ? 2_000_000_000L : 5_000_000_000L) : open ? 3_000_000_000L : 10_000_000_000L);
        transmit(i, request);
        return true;
    }
    /** Newest first and unfiltered, whatever the moderator is looking at. */
    private static void sendReset(StaffReportReset.Request step) {
        JsonObject request = new JsonObject();
        request.addProperty("protocol", 1); request.addProperty("request", ++serial); request.addProperty("action", step.action());
        request.addProperty("page", step.page()); request.addProperty("sort", 1); request.addProperty("filter", 0);
        if (step.report() != null) { request.addProperty("target", step.report().id()); request.addProperty("through", step.report().lastId()); }
        pending[1] = serial; sent[1] = System.nanoTime(); reportsReadyAt = sent[1] + 300_000_000L; resetting = true;
        transmit(1, request);
    }
    private static void resetAnswer(JsonObject response) {
        resetting = false; pending[1] = 0; reportsReadyAt = System.nanoTime() + 250_000_000L;
        try {
            StaffReportReset.answer(response.get("status").getAsString(), StaffLiveData.rows(response), response.has("pages") ? response.get("pages").getAsInt() : 1);
        } catch (RuntimeException e) { StaffReportReset.failed(); }
        // The queue changed: refresh what is on screen right away.
        if (StaffReportReset.idle()) { scanPage = 0; scanRows.clear(); next[1] = System.nanoTime(); }
    }
    private static void transmit(int i, JsonObject request) {
        if (StaffPreview.ENABLED) receive(i, (i == 0 ? StaffPreview.checks(request) : StaffPreview.reports(request, StaffStatisticsRuntime.moderatorId())).toString());
        else ClientPlayNetworking.send(i == 0 ? new Checks(request.toString()) : new Reports(request.toString()));
    }
    private static void receive(int i, String text) {
        if (!StaffRuntime.allowed() || pending[i] == 0) return;
        try {
            JsonObject response = JsonParser.parseString(text).getAsJsonObject();
            if (response.get("request").getAsLong() != pending[i]) return;
            if (i == 1 && resetting) { resetAnswer(response); return; }
            if (StaffLiveData.accept(i == 0, response)) {
                pending[i] = 0;
                if (i == 1) {
                    reportsReadyAt = System.nanoTime() + 250_000_000L;
                    String status = response.has("status") ? response.get("status").getAsString() : "";
                    boolean action = lastAction;
                    lastAction = false;
                    // After claim/release/resolve the queue changed: start the period scan again from the newest.
                    if (StaffLiveData.periodWanted()) { if (action) scanStep(true); else if (status.equals("ok")) scanStep(false); }
                    else page = StaffLiveData.rawPage();
                }
            }
        } catch (RuntimeException ignored) { }
    }
}
