package dev.makcimtecak.rxgui.client.feature;

import com.google.gson.*;
import net.fabricmc.loader.api.FabricLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.function.LongSupplier;

/** Private local case records. Every query requires the signed-in moderator and server. */
public final class StaffJournal {
    public record Note(String id, String owner, String server, String player, long time, String outcome, String text) { }
    public record Evidence(String id, String owner, String server, String player, long time, long savedAt,
                           String message, String reason, String punishmentId) { }
    public record Report(String id, String owner, String server, String player, long time, String title, String text) { }
    public record Check(String id, String owner, String server, String player, long started, long ended, String result) { }
    public record Shift(String id, String owner, String moderator, String server, long started, long ended, long lastSeen, String ending) {
        public long duration(long now) { return Math.max(0, (ended == 0 ? now : ended) - started); }
    }
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static StaffJournal instance;
    private final Path file;
    private final LongSupplier clock;
    private JsonObject preserved = new JsonObject();
    private final List<Note> notes = new ArrayList<>();
    private final List<Evidence> evidence = new ArrayList<>();
    private final List<Report> reports = new ArrayList<>();
    private final List<Check> checks = new ArrayList<>();
    private final List<Shift> shifts = new ArrayList<>();
    private long lastPulse;

    public StaffJournal(Path file, LongSupplier clock) { this.file = file; this.clock = clock; load(); }
    public static synchronized StaffJournal get() {
        if (instance == null) instance = new StaffJournal(FabricLoader.getInstance().getConfigDir().resolve("rxstaff/journal.json"), System::currentTimeMillis);
        return instance;
    }
    private static boolean scope(String owner, String server) {
        try { UUID.fromString(owner); return server != null && !server.isBlank() && !server.contains("\n"); }
        catch (RuntimeException e) { return false; }
    }
    private static boolean player(String player) { return player != null && player.matches("[A-Za-z0-9_]{3,16}"); }
    private static String clean(String text, int max) {
        String value = text == null ? "" : text.replaceAll("(?i)§[0-9a-fk-orx]", "").replace("\r", "").replace("\u0000", "").strip();
        return value.substring(0, Math.min(value.length(), max));
    }
    private static String uuid() { return UUID.randomUUID().toString(); }
    public synchronized Note note(String owner, String server, String player, String outcome, String text) {
        if (!scope(owner, server) || !player(player) || clean(text, 2000).isBlank() && clean(outcome, 60).isBlank()) return null;
        Note note = new Note(uuid(), owner, server, player, clock.getAsLong(), clean(outcome, 60), clean(text, 2000));
        notes.add(note); save(); return note;
    }
    public synchronized Evidence evidence(String token, String owner, String server, String player, long time, String message, String reason, String punishmentId) {
        if (!scope(owner, server) || !player(player) || message == null || message.isBlank()) return null;
        // Selecting the same message twice updates its annotation instead of duplicating it.
        String link = clean(punishmentId, 80);
        if (link.isEmpty()) link = evidence.stream().filter(e -> e.id.equals(token) && e.owner.equals(owner) && e.server.equals(server)).map(Evidence::punishmentId).findFirst().orElse("");
        Evidence item = new Evidence(token, owner, server, player, time, clock.getAsLong(), clean(message, 8192), clean(reason, 2000), link);
        evidence.removeIf(e -> e.id.equals(token) && e.owner.equals(owner) && e.server.equals(server));
        evidence.add(item); save(); return item;
    }
    public synchronized void report(String owner, String server, String player, String title, String text) {
        if (!scope(owner, server) || !player(player) || text == null || text.isBlank()) return;
        String heading = clean(title, 256), body = clean(text, 12000);
        reports.removeIf(e -> e.owner.equals(owner) && e.server.equals(server) && e.player.equalsIgnoreCase(player) && e.title.equals(heading));
        reports.add(new Report(uuid(), owner, server, player, clock.getAsLong(), heading, body)); save();
    }
    public synchronized Check startCheck(String owner, String server, String player) {
        if (!scope(owner, server) || !player(player)) return null;
        Check existing = checks.stream().filter(e -> e.owner.equals(owner) && e.server.equals(server) && e.ended == 0).findFirst().orElse(null);
        if (existing != null && existing.player.equalsIgnoreCase(player)) return existing;
        if (existing != null) endCheck(owner, server, existing.player, "replaced");
        Check check = new Check(uuid(), owner, server, player, clock.getAsLong(), 0, "active"); checks.add(check); save(); return check;
    }
    public synchronized void endCheck(String owner, String server, String player, String result) {
        for (int i = 0; i < checks.size(); i++) {
            Check c = checks.get(i);
            if (c.owner.equals(owner) && c.server.equals(server) && c.player.equalsIgnoreCase(player) && c.ended == 0)
                checks.set(i, new Check(c.id, c.owner, c.server, c.player, c.started, clock.getAsLong(), clean(result, 80)));
        }
        save();
    }
    public synchronized Shift activeShift(String owner) { return shifts.stream().filter(s -> s.owner.equals(owner) && s.ended == 0).findFirst().orElse(null); }
    public synchronized Shift startShift(String owner, String moderator, String server) {
        if (!scope(owner, server) || !player(moderator)) return null;
        Shift active = activeShift(owner); if (active != null) return active;
        long now = clock.getAsLong(); Shift shift = new Shift(uuid(), owner, moderator, server, now, 0, now, "");
        shifts.add(shift); save(); return shift;
    }
    public synchronized void stopShift(String owner, String reason) {
        long now = clock.getAsLong();
        for (int i = 0; i < shifts.size(); i++) {
            Shift s = shifts.get(i);
            if (s.owner.equals(owner) && s.ended == 0) shifts.set(i, new Shift(s.id, s.owner, s.moderator, s.server, s.started, now, now, reason));
        }
        save();
    }
    public synchronized void pulse(String owner) {
        long now = clock.getAsLong(); if (now - lastPulse < 10_000) return; lastPulse = now;
        boolean changed = false;
        for (int i = 0; i < shifts.size(); i++) {
            Shift s = shifts.get(i);
            if (s.owner.equals(owner) && s.ended == 0) { shifts.set(i, new Shift(s.id, s.owner, s.moderator, s.server, s.started, 0, now, "")); changed = true; }
        }
        if (changed) save();
    }
    public synchronized void disconnect(String owner, String server) {
        stopShift(owner, "disconnect");
        for (Check c : List.copyOf(checks)) if (c.owner.equals(owner) && c.server.equals(server) && c.ended == 0) endCheck(owner, server, c.player, "disconnect");
    }
    public synchronized List<Note> notes(String owner, String server, String player) {
        return notes.stream().filter(e -> e.owner.equals(owner) && e.server.equals(server) && e.player.equalsIgnoreCase(player)).sorted(Comparator.comparingLong(Note::time).reversed()).toList();
    }
    public synchronized List<Evidence> evidence(String owner, String server, String player) {
        return evidence.stream().filter(e -> e.owner.equals(owner) && e.server.equals(server) && e.player.equalsIgnoreCase(player)).sorted(Comparator.comparingLong(Evidence::time).reversed()).toList();
    }
    public synchronized List<Report> reports(String owner, String server, String player) {
        return reports.stream().filter(e -> e.owner.equals(owner) && e.server.equals(server) && e.player.equalsIgnoreCase(player)).sorted(Comparator.comparingLong(Report::time).reversed()).toList();
    }
    public synchronized List<Check> checks(String owner) { return checks.stream().filter(e -> e.owner.equals(owner)).sorted(Comparator.comparingLong(Check::started).reversed()).toList(); }
    public synchronized List<Shift> shifts(String owner) { return shifts.stream().filter(e -> e.owner.equals(owner)).sorted(Comparator.comparingLong(Shift::started).reversed()).toList(); }
    public synchronized Set<String> players(String owner, String server) {
        Set<String> result = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        notes.stream().filter(e -> e.owner.equals(owner) && e.server.equals(server)).forEach(e -> result.add(e.player));
        evidence.stream().filter(e -> e.owner.equals(owner) && e.server.equals(server)).forEach(e -> result.add(e.player));
        reports.stream().filter(e -> e.owner.equals(owner) && e.server.equals(server)).forEach(e -> result.add(e.player));
        checks.stream().filter(e -> e.owner.equals(owner) && e.server.equals(server)).forEach(e -> result.add(e.player));
        return result;
    }
    private <T> void read(String key, Class<T> type, List<T> into) {
        if (!preserved.has(key) || !preserved.get(key).isJsonArray()) return;
        for (JsonElement json : preserved.getAsJsonArray(key)) try {
            JsonObject row = json.getAsJsonObject();
            if (!row.has("owner") || !row.has("server") || !scope(row.get("owner").getAsString(), row.get("server").getAsString())) continue;
            T value = GSON.fromJson(json, type);
            boolean valid = value != null;
            for (var field : type.getRecordComponents()) if (!field.getType().isPrimitive() && field.getAccessor().invoke(value) == null) valid = false;
            if (valid) into.add(value);
        } catch (Exception ignored) { System.err.println("[RxStaff] Invalid journal record in " + key); }
    }
    private void load() {
        if (!Files.isRegularFile(file)) return;
        try {
            preserved = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            read("notes", Note.class, notes); read("evidence", Evidence.class, evidence); read("reports", Report.class, reports);
            read("checks", Check.class, checks); read("shifts", Shift.class, shifts);
            boolean changed = false;
            for (int i = 0; i < shifts.size(); i++) {
                Shift s = shifts.get(i);
                if (s.ended == 0) { shifts.set(i, new Shift(s.id, s.owner, s.moderator, s.server, s.started, Math.max(s.started, s.lastSeen), s.lastSeen, "restart")); changed = true; }
            }
            for (int i = 0; i < checks.size(); i++) {
                Check c = checks.get(i);
                if (c.ended == 0) { checks.set(i, new Check(c.id, c.owner, c.server, c.player, c.started, clock.getAsLong(), "restart")); changed = true; }
            }
            if (changed) save();
        } catch (Exception exception) {
            System.err.println("[RxStaff] Cannot read journal: " + exception.getMessage());
            try { Files.copy(file, file.resolveSibling("journal-invalid-" + clock.getAsLong() + ".json")); }
            catch (Exception ignored) { }
        }
    }
    private void save() {
        Path temporary = null;
        try {
            Files.createDirectories(file.getParent()); JsonObject json = preserved.deepCopy(); json.addProperty("schemaVersion", 1);
            json.add("notes", GSON.toJsonTree(notes)); json.add("evidence", GSON.toJsonTree(evidence)); json.add("reports", GSON.toJsonTree(reports));
            json.add("checks", GSON.toJsonTree(checks)); json.add("shifts", GSON.toJsonTree(shifts));
            temporary = Files.createTempFile(file.getParent(), "journal-", ".tmp");
            Files.writeString(temporary, GSON.toJson(json), StandardCharsets.UTF_8);
            try { Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException e) { Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING); }
            preserved = json;
        } catch (Exception e) { System.err.println("[RxStaff] Cannot save journal: " + e.getMessage()); }
        finally { if (temporary != null) try { Files.deleteIfExists(temporary); } catch (Exception ignored) { } }
    }
}
