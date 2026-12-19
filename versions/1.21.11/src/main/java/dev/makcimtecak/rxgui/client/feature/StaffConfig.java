package dev.makcimtecak.rxgui.client.feature;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** Client preferences; unknown keys from earlier RxStaff builds remain intact. */
public final class StaffConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static StaffConfig instance;
    private final Path file;
    private JsonObject preserved = new JsonObject();

    public String language = "ru";
    public String theme = "violet";
    /** "dark" or "light": the whole panel, not only the accent. */
    public String mode = "dark";
    public String guiStyle = "modern";
    public boolean mutedEnabled = true;
    public boolean checkEnabled = true;
    public boolean holderEnabled = true;
    public boolean soundsEnabled = true;
    public boolean chatHighlightEnabled = true;
    public boolean chatAdsEnabled = true;
    public boolean playerMarksEnabled = true;
    public boolean chatFloodEnabled = true;
    public boolean checkRemindersEnabled = true;
    public boolean discordStatusEnabled = true;
    /** Clear a player's reports once their check is finished or a verdict is given. */
    public boolean resetReportsAfterCheck = true;
    public boolean checkHudEnabled = true;
    public int checkHudCorner = 0;
    public float windowScale = 1f;
    public float textScale = 1f;
    public float glassOpacity = 96f / 255f;
    /** Panel offsets from the screen centre, in panel units; dragged by the header and remembered. */
    public float panelX, panelY, menuX, menuY;
    /** HUD and toast positions as a share (0..1) of the free screen space; negative = default corner. */
    public float hudX = -1, hudY = -1, toastX = -1, toastY = -1;
    public Map<String, Integer> binds = new LinkedHashMap<>();
    public Set<String> pinnedRules = new LinkedHashSet<>();

    private StaffConfig(Path file) {
        this.file = file;
        binds.put("holder", 75);
        binds.put("check", -1);
        binds.put("rules", -1);
        binds.put("staffchat", -1);
        binds.put("phrases", -1);
        load();
    }

    public static synchronized StaffConfig get() {
        if (instance == null) {
            instance = new StaffConfig(FabricLoader.getInstance().getConfigDir().resolve("rxstaff.json"));
        }
        return instance;
    }

    private void load() {
        if (!Files.isRegularFile(file)) return;
        try {
            JsonElement parsed = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
            if (!parsed.isJsonObject()) throw new IOException("Configuration root must be an object");
            preserved = parsed.getAsJsonObject().deepCopy();
            // 2.10.0 is Russian only; the saved language is kept for older versions.
            language = "ru";
            // Keep an explicitly chosen accent, including the colour from older configurations.
            theme = StaffTheme.fromId(string(preserved, "accent", string(preserved, "theme", "violet"))).id();
            mode = "light".equals(string(preserved, "mode", "dark")) ? "light" : "dark";
            guiStyle = "modern".equals(string(preserved, "guiStyle", "modern")) ? "modern" : "classic";
            mutedEnabled = bool(preserved, "mutedEnabled", true);
            checkEnabled = bool(preserved, "checkEnabled", true);
            holderEnabled = bool(preserved, "holderEnabled", true);
            soundsEnabled = bool(preserved, "soundsEnabled", true);
            chatHighlightEnabled = bool(preserved, "chatHighlightEnabled", true);
            chatAdsEnabled = bool(preserved, "chatAdsEnabled", true);
            playerMarksEnabled = bool(preserved, "playerMarksEnabled", true);
            chatFloodEnabled = bool(preserved, "chatFloodEnabled", true);
            checkRemindersEnabled = bool(preserved, "checkRemindersEnabled", true);
            discordStatusEnabled = bool(preserved, "discordStatusEnabled", true);
            resetReportsAfterCheck = bool(preserved, "resetReportsAfterCheck", true);
            checkHudEnabled = bool(preserved, "checkHudEnabled", true);
            checkHudCorner = (int) number(preserved, "checkHudCorner", 0, 0, 3);
            windowScale = number(preserved, "windowScale", 1, .8f, 1.3f);
            textScale = number(preserved, "textScale", 1, 1, 1.25f);
            glassOpacity = number(preserved, "glassOpacity", 96f / 255f, .12f, .75f);
            panelX = number(preserved, "panelX", 0, -4000, 4000); panelY = number(preserved, "panelY", 0, -4000, 4000);
            menuX = number(preserved, "menuX", 0, -4000, 4000); menuY = number(preserved, "menuY", 0, -4000, 4000);
            hudX = number(preserved, "hudX", -1, -1, 1); hudY = number(preserved, "hudY", -1, -1, 1);
            toastX = number(preserved, "toastX", -1, -1, 1); toastY = number(preserved, "toastY", -1, -1, 1);
            // Keep existing custom keys but validate values before they reach GLFW.
            if (preserved.has("binds") && preserved.get("binds").isJsonObject()) {
                for (Map.Entry<String, JsonElement> entry : preserved.getAsJsonObject("binds").entrySet()) {
                    Integer value = keyCode(entry.getValue());
                    if (value != null) binds.put(entry.getKey(), value);
                }
            } else {
                migrateBinding("holderKey", "holder");
                migrateBinding("rulesKey", "rules");
            }
            if (preserved.has("pinnedRules") && preserved.get("pinnedRules").isJsonArray()) {
                for (JsonElement value : preserved.getAsJsonArray("pinnedRules")) {
                    if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) continue;
                    String key = value.getAsString().trim();
                    // Legacy versions stored the complete Russian rule text.
                    java.util.regex.Matcher id = java.util.regex.Pattern.compile("^(\\d+\\.\\d+)(?:\\D.*)?$").matcher(key);
                    pinnedRules.add(id.matches() ? id.group(1) : key);
                }
            }
        } catch (Exception exception) {
            System.err.println("[RxStaff] Cannot read " + file + ": " + exception.getMessage());
        }
    }

    private void migrateBinding(String oldName, String name) {
        Integer value = keyCode(preserved.get(oldName));
        if (value != null) binds.put(name, value);
    }

    private static Integer keyCode(JsonElement element) {
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) return null;
        try {
            double value = element.getAsDouble();
            return Double.isFinite(value) && value == Math.rint(value) && value >= -1 && value <= 348
                    ? (int) value : null;
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    public synchronized void save() {
        Path temporary = null;
        try {
            Files.createDirectories(file.getParent());
            JsonObject result = preserved.deepCopy();
            if (Files.isRegularFile(file)) {
                try {
                    JsonElement disk = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
                    if (disk.isJsonObject()) result = disk.getAsJsonObject().deepCopy();
                } catch (RuntimeException ignored) {
                    // Retain an unreadable existing file before replacing its preferences.
                    Path backup = file.resolveSibling(file.getFileName() + ".invalid-backup");
                    if (!Files.exists(backup)) Files.copy(file, backup);
                }
            }
            result.addProperty("accent", StaffTheme.fromId(theme).id());
            result.addProperty("mode", lightTheme() ? "light" : "dark");
            result.addProperty("guiStyle", modernGui() ? "modern" : "classic");
            result.addProperty("mutedEnabled", mutedEnabled);
            result.addProperty("checkEnabled", checkEnabled);
            result.addProperty("holderEnabled", holderEnabled);
            result.addProperty("soundsEnabled", soundsEnabled);
            result.addProperty("chatHighlightEnabled", chatHighlightEnabled);
            result.addProperty("chatAdsEnabled", chatAdsEnabled);
            result.addProperty("playerMarksEnabled", playerMarksEnabled);
            result.addProperty("chatFloodEnabled", chatFloodEnabled);
            result.addProperty("checkRemindersEnabled", checkRemindersEnabled);
            result.addProperty("discordStatusEnabled", discordStatusEnabled);
            result.addProperty("resetReportsAfterCheck", resetReportsAfterCheck);
            result.addProperty("checkHudEnabled", checkHudEnabled);
            result.addProperty("checkHudCorner", checkHudCorner);
            result.addProperty("windowScale", windowScale);
            result.addProperty("textScale", textScale);
            result.addProperty("glassOpacity", glassOpacity);
            result.addProperty("panelX", panelX); result.addProperty("panelY", panelY);
            result.addProperty("menuX", menuX); result.addProperty("menuY", menuY);
            result.addProperty("hudX", hudX); result.addProperty("hudY", hudY);
            result.addProperty("toastX", toastX); result.addProperty("toastY", toastY);
            JsonObject savedBinds = result.has("binds") && result.get("binds").isJsonObject()
                    ? result.getAsJsonObject("binds").deepCopy() : new JsonObject();
            binds.forEach((key, value) -> savedBinds.addProperty(key, value == null ? -1 : value));
            result.add("binds", savedBinds);
            result.add("pinnedRules", GSON.toJsonTree(pinnedRules));
            // Leave the old preference names coherent for builds that still read them.
            if (result.has("holderKey")) result.addProperty("holderKey", binds.getOrDefault("holder", 75));
            if (result.has("rulesKey")) result.addProperty("rulesKey", binds.getOrDefault("rules", -1));
            temporary = Files.createTempFile(file.getParent(), "rxstaff-", ".tmp");
            Files.writeString(temporary, GSON.toJson(result) + System.lineSeparator(), StandardCharsets.UTF_8);
            try {
                Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            }
            preserved = result;
        } catch (Exception exception) {
            System.err.println("[RxStaff] Cannot save " + file + ": " + exception.getMessage());
        } finally {
            if (temporary != null) {
                try { Files.deleteIfExists(temporary); } catch (IOException ignored) { }
            }
        }
    }

    private static String string(JsonObject json, String key, String fallback) {
        JsonElement value = json.get(key);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()
                ? value.getAsString() : fallback;
    }

    private static float number(JsonObject json, String key, float fallback, float min, float max) {
        try { float value = json.get(key).getAsFloat(); return Float.isFinite(value) ? Math.clamp(value, min, max) : fallback; }
        catch (RuntimeException e) { return fallback; }
    }

    private static boolean bool(JsonObject json, String key, boolean fallback) {
        JsonElement value = json.get(key);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean()
                ? value.getAsBoolean() : fallback;
    }

    public boolean english() { return false; }
    public boolean modernGui() { return "modern".equals(guiStyle); }
    /** 2.8.0 is dark only (solid black); the saved mode is kept for older versions. */
    public boolean lightTheme() { return false; }
    public String text(String ru, String en) { return ru; }
}
