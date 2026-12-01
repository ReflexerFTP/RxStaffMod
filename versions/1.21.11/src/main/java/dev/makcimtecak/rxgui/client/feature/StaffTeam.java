package dev.makcimtecak.rxgui.client.feature;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.text.TextColor;
import net.minecraft.util.Identifier;

import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * rxstaff:team (RxTeam plugin). The server is the authority for permissions; the client only
 * hides what would be refused. Without RxTeam or the rxteam.gui permission the GUI stays closed.
 */
public final class StaffTeam {
    public static final int PROTOCOL = 2;
    public enum State { OFFLINE, WAITING, READY, NO_PLUGIN, DENIED }
    public record Stats(String player, boolean own, String period, long bans, long ipbans, long mutes, long warns, long kicks, long checks, long checksPunished,
                        long resolved, long reports, long onlineMillis, long receivedAt) { }
    public record TopRow(int rank, String name, long value) { }
    public record Top(String kind, String period, List<TopRow> rows, int myRank, long myValue, int total, long receivedAt) { }
    public record Member(String name, String rank, String donate, boolean mod, boolean pending, String version, boolean outdated,
                         boolean afk, String checking, long since) { }
    public record Team(List<Member> members, int withMod, int withoutMod, long receivedAt) { }
    public record ChatLine(String name, String rank, String message, long at) { }
    public record Toast(String icon, String title, String body, long createdAt) { }
    public record ServerInfo(boolean liteBans, boolean checker, boolean reports, String version, String minimumVersion) { }

    public record Payload(String json) implements CustomPayload {
        public static final Id<Payload> ID = new Id<>(Identifier.of("rxstaff", "team"));
        public static final PacketCodec<RegistryByteBuf, Payload> CODEC = new PacketCodec<>() {
            public Payload decode(RegistryByteBuf b) {
                if (b.readableBytes() > 28000) { b.skipBytes(b.readableBytes()); return new Payload("{}"); }
                byte[] bytes = new byte[b.readableBytes()]; b.readBytes(bytes); return new Payload(new String(bytes, StandardCharsets.UTF_8));
            }
            public void encode(RegistryByteBuf b, Payload p) { b.writeBytes(p.json.getBytes(StandardCharsets.UTF_8)); }
        };
        public Id<Payload> getId() { return ID; }
    }

    private static final long LEGACY_AFTER = 3_000_000_000L;
    private static final long SPACING = 120_000_000L, TIMEOUT = 6_000_000_000L, HANDSHAKE = 10_000_000_000L;
    private static State state = State.OFFLINE;
    private static Set<String> permissions = Set.of();
    private static boolean outdated, helloSent;
    private static String minimumVersion = "", serverName = "", rank = "", donate = "";
    private static long serial, joinedAt, lastSent, helloAt;
    private static final Map<Long, Long> pending = new HashMap<>();
    private static final Map<Long, String> pendingAction = new HashMap<>();
    private static final Deque<JsonObject> queue = new ArrayDeque<>();
    private static Stats stats, memberStats;
    private static ServerInfo serverInfo;
    private static String adminStatus = "";
    private static long adminStatusAt;
    private static Top top;
    private static Team team;
    private static final List<ChatLine> chat = new ArrayList<>();
    private static boolean chatLoaded;
    private static int unread;
    private static long chatViewedAt, statusAt;
    private static String chatStatus = "";
    private static final List<Toast> toasts = new ArrayList<>();
    private static final Map<String, Long> wanted = new HashMap<>(), fetched = new HashMap<>();

    private StaffTeam() { }

    public static void initialize() {
        PayloadTypeRegistry.playS2C().register(Payload.ID, Payload.CODEC);
        PayloadTypeRegistry.playC2S().register(Payload.ID, Payload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(Payload.ID, (payload, context) -> receive(payload.json()));
        ClientPlayConnectionEvents.JOIN.register((h, s, c) -> { reset(); joinedAt = System.nanoTime(); });
        ClientPlayConnectionEvents.DISCONNECT.register((h, c) -> reset());
    }

    private static void reset() {
        state = State.OFFLINE; permissions = Set.of(); outdated = helloSent = false; minimumVersion = serverName = rank = donate = "";
        pending.clear(); pendingAction.clear(); queue.clear(); stats = memberStats = null; top = null; team = null; serverInfo = null; adminStatus = "";
        chat.clear(); chatLoaded = false; unread = 0; chatStatus = ""; toasts.clear(); wanted.clear(); fetched.clear();
        joinedAt = System.nanoTime();
    }

    private static boolean previewToast;
    static void previewPush(JsonObject json) { push(json); }

    public static String modVersion() {
        return FabricLoader.getInstance().getModContainer("rxgui").map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("dev");
    }

    public static void tick(MinecraftClient client) {
        if (!StaffRuntime.connected()) { if (state != State.OFFLINE) reset(); return; }
        long now = System.nanoTime();
        if (state == State.OFFLINE) state = State.WAITING;
        boolean channel = StaffPreview.ENABLED || ClientPlayNetworking.canSend(Payload.ID);
        if (!helloSent && channel) {
            JsonObject hello = request("hello");
            hello.addProperty("mod", "rxstaff");
            hello.addProperty("version", modVersion());
            queue.addFirst(hello);
            helloSent = true; helloAt = now;
        }
        // No rxstaff:team registration within 3 s means no RxTeam: fall back to the legacy (pre-RxTeam) behaviour.
        if (state == State.WAITING && (!channel && now - joinedAt > LEGACY_AFTER || helloSent && now - helloAt > HANDSHAKE)) state = State.NO_PLUGIN;
        pending.entrySet().removeIf(entry -> {
            boolean expired = now - entry.getValue() > TIMEOUT;
            if (expired) pendingAction.remove(entry.getKey());
            return expired;
        });
        if (state == State.READY) refresh(now);
        if (!queue.isEmpty() && channel && now - lastSent >= SPACING) {
            JsonObject next = queue.pollFirst();
            pending.put(next.get("request").getAsLong(), now);
            pendingAction.put(next.get("request").getAsLong(), next.get("action").getAsString());
            lastSent = now;
            if (StaffPreview.ENABLED) receive(StaffPreview.team(next).toString());
            else ClientPlayNetworking.send(new Payload(next.toString()));
        }
        long wall = System.currentTimeMillis();
        if (StaffPreview.ENABLED && !previewToast && state == State.READY && now - joinedAt > 8_000_000_000L) { previewToast = true; push(StaffPreview.reportPush()); }
        toasts.removeIf(toast -> wall - toast.createdAt() > 6500);
    }

    /** Panes call {@code want} every frame they are visible; data then refreshes at a calm pace. */
    private static void refresh(long now) {
        for (Map.Entry<String, Long> entry : new ArrayList<>(wanted.entrySet())) {
            if (now - entry.getValue() > 1_500_000_000L) continue;
            String key = entry.getKey();
            long interval = key.startsWith("team") ? 3_000_000_000L : key.startsWith("tops") ? 15_000_000_000L : 10_000_000_000L;
            if (now - fetched.getOrDefault(key, 0L) < interval || inFlight(key.split(":")[0])) continue;
            fetched.put(key, now);
            String[] parts = key.split(":");
            JsonObject request = request(parts[0]);
            if (parts[0].equals("stats")) { request.addProperty("period", parts[1]); if (parts.length > 2) request.addProperty("target", parts[2]); }
            if (parts[0].equals("tops")) { request.addProperty("kind", parts[1]); request.addProperty("period", parts[2]); }
            queue.addLast(request);
        }
    }

    private static boolean inFlight(String action) {
        if (pendingAction.containsValue(action)) return true;
        for (JsonObject queued : queue) if (queued.get("action").getAsString().equals(action)) return true;
        return false;
    }

    public static void wantStats(String period) { if (permitted("stats")) wanted.put("stats:" + period, System.nanoTime()); }
    /** Admin view of another staff member; the server re-checks rxteam.admin. */
    public static void wantMemberStats(String name, String period) {
        if (permitted("admin") && StaffRuntime.validPlayer(name)) wanted.put("stats:" + period + ":" + name, System.nanoTime());
    }
    public static void requestInfo() { if (permitted("admin") && !inFlight("admin.info")) queue.addLast(request("admin.info")); }
    public static void reloadServerConfig() { if (permitted("admin") && !inFlight("admin.reload")) queue.addLast(request("admin.reload")); }
    public static void importHistory(int days) {
        if (!permitted("admin") || inFlight("admin.import")) return;
        JsonObject request = request("admin.import");
        request.addProperty("days", days);
        queue.addLast(request);
        adminStatus = StaffConfig.get().text("Импорт запущен...", "Import started..."); adminStatusAt = System.currentTimeMillis();
    }
    public static void wantTops(String kind, String period) { if (permitted("tops")) wanted.put("tops:" + kind + ":" + period, System.nanoTime()); }
    public static void wantTeam() { if (permitted("team")) wanted.put("team", System.nanoTime()); }
    /** Forces the next refresh of a key, e.g. after the user changes a filter. */
    public static void invalidate(String prefix) { fetched.keySet().removeIf(key -> key.startsWith(prefix)); }

    public static void openChat() {
        chatViewedAt = System.currentTimeMillis();
        unread = 0;
        if (!chatLoaded && permitted("chat") && !inFlight("chat.history")) { chatLoaded = true; queue.addLast(request("chat.history")); }
    }

    public static boolean sendChat(String text) {
        String clean = text == null ? "" : text.strip();
        if (!permitted("chat") || clean.isEmpty() || clean.length() > 256) return false;
        JsonObject request = request("chat.send");
        request.addProperty("text", clean);
        queue.addLast(request);
        return true;
    }

    private static JsonObject request(String action) {
        JsonObject request = new JsonObject();
        request.addProperty("protocol", PROTOCOL);
        request.addProperty("request", ++serial);
        request.addProperty("action", action);
        return request;
    }

    private static void receive(String text) {
        if (!StaffRuntime.connected()) return;
        try {
            JsonObject json = JsonParser.parseString(text).getAsJsonObject();
            if (json.get("protocol").getAsInt() != PROTOCOL) return;
            long id = json.get("request").getAsLong();
            if (id == 0) { push(json); return; }
            if (pending.remove(id) == null) return;
            pendingAction.remove(id);
            String action = json.get("action").getAsString(), status = json.get("status").getAsString();
            if (action.equals("hello")) { hello(json, status); return; }
            // Denied/busy/error replies leave the previous data; the server pushes permission changes itself.
            if (action.startsWith("admin.")) { admin(action, status, json); return; }
            if (!status.equals("ok") && !action.equals("chat.send")) return;
            switch (action) {
                case "stats" -> {
                    Stats next = new Stats(json.has("player") ? clean(json.get("player").getAsString(), 16) : "",
                        !json.has("own") || json.get("own").getAsBoolean(), json.get("period").getAsString(), num(json, "bans"), num(json, "ipbans"), num(json, "mutes"),
                        num(json, "warns"), num(json, "kicks"), num(json, "checks"), num(json, "checksPunished"), num(json, "resolved"),
                        num(json, "reports"), num(json, "onlineMillis"), System.currentTimeMillis());
                    if (next.own()) stats = next; else memberStats = next;
                }
                case "tops" -> {
                    List<TopRow> rows = new ArrayList<>();
                    for (JsonElement element : json.getAsJsonArray("rows")) {
                        JsonObject row = element.getAsJsonObject();
                        rows.add(new TopRow(row.get("rank").getAsInt(), clean(row.get("name").getAsString(), 16), row.get("value").getAsLong()));
                        if (rows.size() >= 10) break;
                    }
                    top = new Top(json.get("kind").getAsString(), json.get("period").getAsString(), List.copyOf(rows),
                            json.get("myRank").getAsInt(), json.get("myValue").getAsLong(), json.get("total").getAsInt(), System.currentTimeMillis());
                }
                case "team" -> {
                    List<Member> members = new ArrayList<>();
                    for (JsonElement element : json.getAsJsonArray("rows")) {
                        JsonObject row = element.getAsJsonObject();
                        String name = row.get("name").getAsString();
                        if (!StaffRuntime.validPlayer(name)) continue;
                        members.add(new Member(name, clean(row.get("rank").getAsString(), 24),
                                row.has("donate") ? clean(row.get("donate").getAsString(), 24) : "", row.get("mod").getAsBoolean(),
                                row.get("pending").getAsBoolean(), clean(row.get("version").getAsString(), 32), row.get("outdated").getAsBoolean(),
                                row.get("afk").getAsBoolean(), clean(row.get("checking").getAsString(), 16), row.get("since").getAsLong()));
                        if (members.size() >= 200) break;
                    }
                    team = new Team(List.copyOf(members), json.get("withMod").getAsInt(), json.get("withoutMod").getAsInt(), System.currentTimeMillis());
                }
                case "chat.history" -> {
                    chat.clear();
                    for (JsonElement element : json.getAsJsonArray("rows")) chat.add(line(element.getAsJsonObject()));
                    trimChat();
                }
                case "chat.send" -> {
                    chatStatus = switch (status) {
                        case "ok" -> "";
                        case "cooldown" -> StaffConfig.get().text("Не так быстро.", "Slow down a little.");
                        case "too_long" -> StaffConfig.get().text("Сообщение слишком длинное.", "Message is too long.");
                        case "denied" -> StaffConfig.get().text("Нет права rxteam.chat.", "Missing rxteam.chat permission.");
                        default -> StaffConfig.get().text("Сообщение не отправлено.", "Message was not sent.");
                    };
                    statusAt = System.currentTimeMillis();
                }
                default -> { }
            }
        } catch (RuntimeException ignored) { }
    }

    private static void admin(String action, String status, JsonObject json) {
        StaffConfig c = StaffConfig.get();
        if (action.equals("admin.info")) {
            if (status.equals("ok")) serverInfo = new ServerInfo(json.get("litebans").getAsBoolean(), json.get("checker").getAsBoolean(),
                    json.get("reports").getAsBoolean(), clean(json.get("version").getAsString(), 32), clean(json.get("minimumVersion").getAsString(), 32));
            return;
        }
        adminStatus = switch (status) {
            case "ok" -> action.equals("admin.import")
                    ? c.text("Импортировано наказаний: ", "Punishments imported: ") + num(json, "count") + c.text(" за ", " for ") + num(json, "days") + c.text(" дн.", " days")
                    : c.text("Конфиг RxTeam перезагружен.", "RxTeam config reloaded.");
            case "unavailable" -> c.text("LiteBans не найден — импорт недоступен.", "LiteBans not found — import unavailable.");
            case "denied" -> c.text("Нет права rxteam.admin.", "Missing rxteam.admin.");
            case "busy" -> c.text("Сервер занят, попробуйте ещё раз.", "Server is busy, try again.");
            default -> c.text("Ошибка на сервере, подробности в консоли.", "Server error, see the console.");
        };
        adminStatusAt = System.currentTimeMillis();
    }

    private static void hello(JsonObject json, String status) {
        if (!status.equals("ok")) { state = State.NO_PLUGIN; return; }
        Set<String> granted = new LinkedHashSet<>();
        for (JsonElement element : json.getAsJsonArray("perms")) granted.add(element.getAsString());
        permissions = Set.copyOf(granted);
        outdated = json.has("outdated") && json.get("outdated").getAsBoolean();
        minimumVersion = json.has("minimumVersion") ? clean(json.get("minimumVersion").getAsString(), 32) : "";
        serverName = json.has("server") ? clean(json.get("server").getAsString(), 32) : "";
        rank = json.has("rank") ? clean(json.get("rank").getAsString(), 24) : "";
        donate = json.has("donate") ? clean(json.get("donate").getAsString(), 24) : "";
        state = permissions.contains("gui") ? State.READY : State.DENIED;
        if (outdated) StaffRuntime.notice(StaffConfig.get().text("Ваша версия мода устарела. Требуется ", "Your mod version is outdated. Required: ") + minimumVersion);
    }

    private static void push(JsonObject json) {
        switch (json.get("push").getAsString()) {
            case "perms" -> {
                Set<String> granted = new LinkedHashSet<>();
                for (JsonElement element : json.getAsJsonArray("perms")) granted.add(element.getAsString());
                permissions = Set.copyOf(granted);
                if (state == State.READY || state == State.DENIED) state = permissions.contains("gui") ? State.READY : State.DENIED;
            }
            case "chat" -> {
                ChatLine line = line(json.getAsJsonObject("row"));
                chat.add(line); trimChat();
                boolean viewing = System.currentTimeMillis() - chatViewedAt < 400;
                if (!viewing) {
                    unread = Math.min(99, unread + 1);
                    MinecraftClient.getInstance().inGameHud.getChatHud().addMessage(chatText(line));
                }
            }
            case "report" -> {
                String target = clean(json.get("target").getAsString(), 16);
                String reason = clean(json.get("reason").getAsString(), 120);
                String reporter = clean(json.get("reporter").getAsString(), 16);
                toasts.add(new Toast("reports", StaffConfig.get().text("Новая жалоба: ", "New report: ") + target,
                        reason + "  —  " + reporter, System.currentTimeMillis()));
                if (toasts.size() > 3) toasts.remove(0);
                StaffSounds.click();
            }
            default -> { }
        }
    }

    private static Text chatText(ChatLine line) {
        int accent = StaffTheme.fromId(StaffConfig.get().theme).accent(System.currentTimeMillis()) & 0xFFFFFF;
        return Text.literal("STAFF ").setStyle(Style.EMPTY.withBold(true).withColor(TextColor.fromRgb(accent)))
                .append(Text.literal("› ").setStyle(Style.EMPTY.withBold(false).withColor(TextColor.fromRgb(0x6E6680))))
                .append(Text.literal(line.rank().isEmpty() ? "" : line.rank() + " ").setStyle(Style.EMPTY.withBold(false).withColor(TextColor.fromRgb(0xD9C9FF))))
                .append(Text.literal(line.name()).setStyle(Style.EMPTY.withBold(false).withColor(TextColor.fromRgb(0xFFFFFF))))
                .append(Text.literal(": " + line.message()).setStyle(Style.EMPTY.withBold(false).withColor(TextColor.fromRgb(0xE8E2F2))));
    }

    private static ChatLine line(JsonObject row) {
        return new ChatLine(clean(row.get("name").getAsString(), 16), clean(row.get("rank").getAsString(), 24),
                clean(row.get("message").getAsString(), 256), row.get("at").getAsLong());
    }

    private static void trimChat() { while (chat.size() > 200) chat.remove(0); }
    private static long num(JsonObject json, String key) { return json.has(key) ? Math.max(0, json.get(key).getAsLong()) : 0; }
    private static String clean(String text, int max) {
        String value = text.replaceAll("[\\p{Cntrl}§]", " ");
        return value.substring(0, Math.min(max, value.length()));
    }

    public static State state() { return state; }
    public static boolean permitted(String id) { return state == State.READY && permissions.contains(id); }
    /** Server without RxTeam: old plugins only, GUI allowed like versions before 2.7. */
    public static boolean legacy() { return state == State.NO_PLUGIN; }
    public static boolean outdated() { return outdated; }
    public static String minimumVersion() { return minimumVersion; }
    public static String serverName() { return serverName; }
    /** Staff rank from RxTeam's staff-groups list (e.g. "Ст.Модер"); empty without RxTeam. */
    public static String rank() { return rank; }
    public static String donate() { return donate; }
    public static Stats stats() { return stats; }
    public static Top top() { return top; }
    public static Stats memberStats() { return memberStats; }
    public static ServerInfo serverInfo() { return serverInfo; }
    public static String adminStatus() { return System.currentTimeMillis() - adminStatusAt < 8000 ? adminStatus : ""; }
    public static Team team() { return team; }
    public static List<ChatLine> chat() { return chat; }
    public static int unread() { return unread; }
    public static String chatStatus() { return System.currentTimeMillis() - statusAt < 4000 ? chatStatus : ""; }
    public static List<Toast> toasts() { return toasts; }
    public static boolean waiting(String action) { return inFlight(action); }

    /** Human readable reason the GUI is closed, or empty when it may open. */
    public static String denialReason() {
        StaffConfig c = StaffConfig.get();
        return switch (state) {
            case READY -> "";
            case WAITING, OFFLINE -> c.text("Ожидание ответа сервера RxTeam...", "Waiting for the RxTeam server...");
            case NO_PLUGIN -> "";
            case DENIED -> c.text("Нет права rxteam.gui — обратитесь к администрации.", "Missing rxteam.gui permission — contact an administrator.");
        };
    }
}
