package dev.makcimtecak.rxgui.client.feature;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import java.io.*;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.Channels;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Discord Rich Presence through Discord's local IPC socket, without a native library: the RxS logo, a round icon
 * of the staff group, the version and the time on duty. Images are linked by URL, so nothing is uploaded to the
 * Developer Portal. Nicknames of checked players are never shown.
 */
public final class StaffDiscord {
    private static final String CLIENT_ID = "1577465625045897266";
    private static final String IMAGES = "https://raw.githubusercontent.com/ReflexerFTP/RxStaffMod/main/docs/rpc/";
    private static final String PROJECT = "https://github.com/ReflexerFTP/RxStaffMod";
    private static final long RETRY_MILLIS = 15_000;
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "RxStaff Discord");
        thread.setDaemon(true);
        return thread;
    });
    private static final AtomicBoolean BUSY = new AtomicBoolean();
    private static volatile String status = "off", sent = "", lastReply = "";
    private static volatile long retryAt;
    private static Pipe pipe; // worker thread only
    private static long sessionStart;
    private static int ticks;

    private StaffDiscord() { }

    /** "off", "on", "no-discord" or an error message from Discord. */
    public static String status() { return status; }
    /** Discord's answer to the last update, for tests. */
    public static String lastReply() { return lastReply; }

    /** Client tick: rebuilds the presence every two seconds and sends it only when it changed. */
    public static void tick(MinecraftClient client) {
        if (++ticks % 40 != 0) return;
        boolean wanted = StaffConfig.get().discordStatusEnabled && StaffRuntime.allowed();
        if (wanted && sessionStart == 0) sessionStart = System.currentTimeMillis() / 1000;
        if (!wanted) sessionStart = 0;
        String activity = wanted ? activity().toString() : "";
        boolean retry = wanted && !status.equals("on") && System.currentTimeMillis() >= retryAt;
        if (activity.equals(sent) && !retry) return;
        if (!BUSY.compareAndSet(false, true)) return;
        sent = activity;
        WORKER.execute(() -> { try { apply(activity); } finally { BUSY.set(false); } });
    }

    /** On game exit: clear the presence so Discord does not keep showing it. */
    public static void shutdown() {
        WORKER.execute(() -> apply(""));
    }

    private static JsonObject activity() {
        StaffJournal.Shift shift = StaffJournal.get().activeShift(StaffStatisticsRuntime.moderatorId());
        String details = StaffPreview.ENABLED ? "Демо RxStaff"
                : StaffLiveData.check() != null ? "Проводит проверку"
                : shift != null ? "На смене" : "Модерирует InfinityBox";
        String[] version = version();
        String rank = StaffTeam.rank().isEmpty() ? "Персонал" : StaffTeam.rank();
        JsonObject activity = new JsonObject();
        activity.addProperty("type", 0);
        activity.addProperty("details", details);
        activity.addProperty("state", "RxStaff " + version[0] + " · " + rank);
        JsonObject timestamps = new JsonObject();
        // Discord counts up from here: the shift when one runs, otherwise the time on the server.
        timestamps.addProperty("start", shift != null ? shift.started() / 1000 : sessionStart);
        activity.add("timestamps", timestamps);
        JsonObject assets = new JsonObject();
        assets.addProperty("large_image", IMAGES + "rxs.png");
        assets.addProperty("large_text", "RxStaff " + version[0] + " для Minecraft " + version[1]);
        assets.addProperty("small_image", IMAGES + "rank-" + rankIcon(rank) + ".png");
        assets.addProperty("small_text", rank);
        activity.add("assets", assets);
        JsonArray buttons = new JsonArray();
        JsonObject button = new JsonObject();
        button.addProperty("label", "RxStaff на GitHub");
        button.addProperty("url", PROJECT);
        buttons.add(button);
        activity.add("buttons", buttons);
        return activity;
    }

    /** Group name to icon: "Ст.Модер" → senior-moder; unknown groups get the neutral RX icon. */
    public static String rankIcon(String rank) {
        String key = rank.toLowerCase(Locale.ROOT).replace('ё', 'е').replaceAll("[^\\p{L}]", "");
        if (key.startsWith("адм") || key.startsWith("admin") || key.equals("owner") || key.startsWith("владел")) return "admin";
        if (key.startsWith("деп") || key.startsWith("зам")) return "deputy-curator";
        if (key.contains("куратор") || key.contains("curator")) return "curator";
        if (key.startsWith("ст") && key.contains("модер") || key.contains("seniormod")) return "senior-moder";
        if (key.contains("модер") || key.startsWith("mod")) return "moder";
        if (key.startsWith("стстаж") || key.startsWith("старшийстаж") || key.contains("seniortrainee")) return "senior-trainee";
        if (key.contains("стаж") || key.contains("trainee") || key.contains("intern")) return "trainee";
        if (key.contains("хелп") || key.contains("помощ") || key.contains("helper")) return "helper";
        return "staff";
    }

    /** {"2.12.0", "1.21.4"} from the mod version "2.12.0+mc1.21.4". */
    private static String[] version() {
        String full = FabricLoader.getInstance().getModContainer("rxgui")
                .map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse("?");
        int plus = full.indexOf('+');
        return plus < 0 ? new String[]{full, "?"} : new String[]{full.substring(0, plus), full.substring(plus + 1).replaceFirst("^mc", "").replace("-preview", "")};
    }

    /** Worker thread: connect when needed and set (or clear, for "") the activity. */
    private static void apply(String activity) {
        try {
            if (activity.isEmpty()) {
                if (pipe != null) { request(null); close(); }
                status = "off";
                return;
            }
            if (pipe == null) {
                pipe = Pipe.open();
                if (pipe == null) { status = "no-discord"; failed(); return; }
                JsonObject hello = new JsonObject();
                hello.addProperty("v", 1);
                hello.addProperty("client_id", CLIENT_ID);
                pipe.write(0, hello.toString());
                JsonObject ready = JsonParser.parseString(pipe.read()).getAsJsonObject();
                if (!"READY".equals(ready.has("evt") && !ready.get("evt").isJsonNull() ? ready.get("evt").getAsString() : "")) {
                    status = ready.has("message") ? ready.get("message").getAsString() : "Discord отклонил подключение";
                    close(); failed(); return;
                }
            }
            JsonObject reply = request(JsonParser.parseString(activity).getAsJsonObject());
            boolean error = reply.has("evt") && !reply.get("evt").isJsonNull() && reply.get("evt").getAsString().equals("ERROR");
            status = error ? reply.getAsJsonObject("data").get("message").getAsString() : "on";
            if (error) failed();
        } catch (IOException | RuntimeException e) {
            close();
            // Discord explains a refused connection (e.g. an unknown application id) in its close frame.
            String message = e.getMessage();
            status = message != null && message.startsWith("Discord: ") ? message.substring(9) : "no-discord";
            failed();
        }
    }

    private static JsonObject request(JsonObject activity) throws IOException {
        JsonObject args = new JsonObject();
        args.addProperty("pid", ProcessHandle.current().pid());
        args.add("activity", activity);
        JsonObject frame = new JsonObject();
        frame.addProperty("cmd", "SET_ACTIVITY");
        frame.add("args", args);
        frame.addProperty("nonce", UUID.randomUUID().toString());
        pipe.write(1, frame.toString());
        String reply = pipe.read();
        lastReply = reply;
        return JsonParser.parseString(reply).getAsJsonObject();
    }

    /** Try again later, and resend the presence then. */
    private static void failed() { retryAt = System.currentTimeMillis() + RETRY_MILLIS; sent = ""; }

    private static void close() {
        if (pipe != null) { try { pipe.close(); } catch (IOException ignored) { } }
        pipe = null;
    }

    /** One Discord IPC connection: frames are little-endian opcode and length, then UTF-8 JSON. */
    private static final class Pipe implements Closeable {
        private final DataInputStream in;
        private final OutputStream out;
        private final Closeable handle;

        private Pipe(InputStream in, OutputStream out, Closeable handle) {
            this.in = new DataInputStream(in); this.out = out; this.handle = handle;
        }

        static Pipe open() {
            boolean windows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
            for (int i = 0; i < 10; i++) {
                try {
                    if (windows) {
                        RandomAccessFile file = new RandomAccessFile("\\\\.\\pipe\\discord-ipc-" + i, "rw");
                        return new Pipe(new FileInputStream(file.getFD()), new FileOutputStream(file.getFD()), file);
                    }
                    for (Path path : unixPaths(i)) {
                        if (!Files.exists(path)) continue;
                        SocketChannel channel = SocketChannel.open(StandardProtocolFamily.UNIX);
                        channel.connect(UnixDomainSocketAddress.of(path));
                        return new Pipe(Channels.newInputStream(channel), Channels.newOutputStream(channel), channel);
                    }
                } catch (IOException | RuntimeException ignored) { }
            }
            return null;
        }

        /** Usual socket folders, including Flatpak and Snap Discord. */
        private static List<Path> unixPaths(int index) {
            List<Path> paths = new ArrayList<>();
            for (String variable : new String[]{"XDG_RUNTIME_DIR", "TMPDIR", "TMP", "TEMP"}) {
                String dir = System.getenv(variable);
                if (dir == null || dir.isEmpty()) continue;
                for (String sub : new String[]{"", "app/com.discordapp.Discord/", "snap.discord/"}) paths.add(Path.of(dir, sub + "discord-ipc-" + index));
            }
            paths.add(Path.of("/tmp/discord-ipc-" + index));
            return paths;
        }

        void write(int opcode, String json) throws IOException {
            byte[] payload = json.getBytes(StandardCharsets.UTF_8);
            ByteBuffer frame = ByteBuffer.allocate(8 + payload.length).order(ByteOrder.LITTLE_ENDIAN);
            frame.putInt(opcode).putInt(payload.length).put(payload);
            out.write(frame.array());
            out.flush();
        }

        String read() throws IOException {
            byte[] header = new byte[8];
            in.readFully(header);
            ByteBuffer buffer = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
            int opcode = buffer.getInt(), length = buffer.getInt();
            if (length < 0 || length > 1 << 20) throw new IOException("Bad Discord frame");
            byte[] payload = new byte[length];
            in.readFully(payload);
            if (opcode == 2) throw new IOException("Discord: " + new String(payload, StandardCharsets.UTF_8));
            return new String(payload, StandardCharsets.UTF_8);
        }

        @Override public void close() throws IOException { handle.close(); }
    }
}
