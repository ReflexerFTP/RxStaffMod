package dev.makcimtecak.rxgui.client.feature;

import com.google.gson.*;
import net.fabricmc.loader.api.FabricLoader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/**
 * Ready-made phrases for staff checks, kept in config/rxstaff/check-phrases.json. RxChecker forwards only the
 * checked player's chat to the moderator, so a phrase goes back as a private message through {@link #command()}.
 */
public final class StaffPhrases {
    public static final String DEFAULT_COMMAND = "msg {player} {text}";
    public static final int LIMIT = 40, MAX_LENGTH = 200;
    private static final List<String> DEFAULTS = List.of(
            "Здравствуйте! Вы вызваны на проверку на читы. Не выходите с сервера: выход считается отказом.",
            "Скачайте AnyDesk с сайта anydesk.com и отправьте мне в чат его ID (9 цифр).",
            "Примите подключение в AnyDesk и ничего не закрывайте, пока идёт проверка.",
            "Признание сейчас уменьшает срок наказания. Используете читы?",
            "Осталось {time}. Если не ответите, это будет считаться отказом от проверки.",
            "Проверка окончена, нарушений не найдено. Спасибо за терпение, приятной игры!");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static StaffPhrases instance;
    private final Path file;
    private final List<String> phrases = new ArrayList<>(DEFAULTS);
    private String command = DEFAULT_COMMAND;
    private int revision;

    public static synchronized StaffPhrases get() {
        if (instance == null) instance = new StaffPhrases(FabricLoader.getInstance().getConfigDir().resolve("rxstaff/check-phrases.json"));
        return instance;
    }

    private StaffPhrases(Path file) {
        this.file = file;
        if (!Files.isRegularFile(file)) return;
        try {
            JsonElement json = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
            if (!json.isJsonObject()) throw new IOException("Expected an object");
            JsonObject root = json.getAsJsonObject();
            if (root.has("command") && root.get("command").isJsonPrimitive()) {
                String saved = clean(root.get("command").getAsString());
                if (validCommand(saved)) command = saved;
            }
            if (root.has("phrases") && root.get("phrases").isJsonArray()) {
                phrases.clear();
                for (JsonElement value : root.getAsJsonArray("phrases")) {
                    if (phrases.size() >= LIMIT) break;
                    if (value.isJsonPrimitive()) { String text = clean(value.getAsString()); if (!text.isEmpty()) phrases.add(text); }
                }
            }
        } catch (Exception e) {
            System.err.println("[RxStaff] Cannot read check phrases: " + e.getMessage());
        }
    }

    public synchronized List<String> list() { return List.copyOf(phrases); }
    public synchronized String command() { return command; }
    public synchronized int revision() { return revision; }

    public synchronized boolean add(String input) {
        String text = clean(input);
        if (text.length() < 2 || phrases.size() >= LIMIT || phrases.contains(text)) return false;
        phrases.add(text);
        return save();
    }
    public synchronized boolean remove(int index) {
        if (index < 0 || index >= phrases.size()) return false;
        phrases.remove(index);
        return save();
    }
    public synchronized boolean command(String input) {
        String value = clean(input);
        if (value.startsWith("/")) value = value.substring(1);
        if (!validCommand(value)) return false;
        command = value;
        return save();
    }
    public synchronized boolean restoreDefaults() {
        phrases.clear();
        phrases.addAll(DEFAULTS);
        command = DEFAULT_COMMAND;
        return save();
    }

    /** Fills the placeholders and sends the phrase; false when the player name or the result is unusable. */
    public boolean send(String phrase, String player) {
        if (player == null || !player.matches("[A-Za-z0-9_]{3,16}")) return false;
        String text = fill(phrase, player);
        String line = command().replace("{player}", player).replace("{text}", text);
        return line.length() <= 256 && StaffRuntime.sendCommand(line);
    }

    public static String fill(String phrase, String player) {
        StaffLiveData.Check check = StaffLiveData.check();
        String time = check == null ? "—" : clock(check.remainingNow());
        return phrase.replace("{player}", player == null ? "" : player).replace("{time}", time)
                .replace("{me}", StaffStatisticsRuntime.moderatorName());
    }

    private static String clock(long millis) {
        long seconds = Math.max(0, millis) / 1000;
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }

    private static boolean validCommand(String value) {
        return value.contains("{player}") && value.contains("{text}") && value.length() <= 64 && !value.startsWith("/");
    }

    /** Chat rejects section signs and control characters; phrases are single lines. */
    private static String clean(String input) {
        if (input == null) return "";
        StringBuilder out = new StringBuilder();
        input.codePoints().forEach(c -> { if (c >= 32 && c != 127 && c != 0xA7) out.appendCodePoint(c); });
        String text = out.toString().replaceAll("\\s+", " ").strip();
        return text.length() > MAX_LENGTH ? text.substring(0, MAX_LENGTH) : text;
    }

    private boolean save() {
        revision++;
        try {
            Files.createDirectories(file.getParent());
            JsonObject root = new JsonObject();
            root.addProperty("command", command);
            root.add("phrases", GSON.toJsonTree(phrases));
            Path temporary = Files.createTempFile(file.getParent(), "phrases-", ".tmp");
            Files.writeString(temporary, GSON.toJson(root) + System.lineSeparator(), StandardCharsets.UTF_8);
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            return true;
        } catch (IOException e) {
            System.err.println("[RxStaff] Cannot save check phrases: " + e.getMessage());
            return false;
        }
    }
}
