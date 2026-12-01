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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/** Durable local history, scoped to the moderator UUID and actual server address. */
public final class StaffStatistics {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Pattern PLAYER = Pattern.compile("[A-Za-z0-9_]{3,16}");
    private static final Pattern COMPACT_DURATION = Pattern.compile("(?i)(?:[0-9]+(?:\\.[0-9]+)?(?:mo|s|m|h|d|w|y))+");
    private static final long PENDING_MILLIS = 30_000;
    private static final long LATE_CONFIRMATION_MILLIS = 5 * 60_000;
    private static StaffStatistics instance;

    private final Path file;
    private final List<StaffPunishment> history = new ArrayList<>();
    private final Map<String, Request> lastRequests = new HashMap<>();
    private JsonObject preserved = new JsonObject();
    private long lastExpiryScan;

    private StaffStatistics(Path file) {
        this.file = file;
        load();
    }

    public static synchronized StaffStatistics get() {
        if (instance == null) instance = new StaffStatistics(FabricLoader.getInstance().getConfigDir()
                .resolve("rxstaff").resolve("statistics.json"));
        return instance;
    }

    /** Call for every outgoing command, including unrelated commands, to correlate refusals safely. */
    public synchronized Optional<StaffPunishment> recordCommand(String command, String moderatorId,
                                                                String moderatorName, String server) {
        Identity identity = identity(moderatorId, moderatorName, server);
        if (identity == null) return Optional.empty();
        lastRequests.remove(identity.scope());
        ParsedCommand parsed = parseCommand(command);
        if (parsed == null) return Optional.empty();
        return Optional.of(record(parsed.kind, parsed.player, parsed.reason, parsed.duration,
                parsed.ipBan, parsed.command, identity));
    }

    /** A menu verdict is an attempt until LiteBans itself confirms the target's punishment. */
    public synchronized Optional<StaffPunishment> recordVerdict(String player, String reason, String duration,
                                                                boolean ipBan, String moderatorId,
                                                                String moderatorName, String server) {
        Identity identity = identity(moderatorId, moderatorName, server);
        if (identity == null || !validPlayer(player)) return Optional.empty();
        lastRequests.remove(identity.scope());
        return Optional.of(record(StaffPunishment.Kind.BAN, player, cleanField(reason), cleanField(duration),
                ipBan, "RxChecker verdict", identity));
    }

    private StaffPunishment record(StaffPunishment.Kind kind, String player, String reason,
                                    String duration, boolean ipBan, String command, Identity identity) {
        long now = System.currentTimeMillis();
        expire(now);
        // A GUI helper and a packet hook may see the same send in the same frame.
        for (int i = history.size() - 1; i >= 0; i--) {
            StaffPunishment recent = history.get(i);
            if (now - recent.createdAt() > 500) break;
            if (recent.status() == StaffPunishment.Status.PENDING && belongs(recent, identity)
                    && recent.kind() == kind && recent.player().equalsIgnoreCase(player)
                    && recent.reason().equals(reason) && recent.duration().equals(duration)
                    && recent.ipBan() == ipBan && recent.command().equalsIgnoreCase(command)) {
                lastRequests.put(identity.scope(), new Request(recent.id(), now));
                return recent;
            }
        }
        StaffPunishment entry = new StaffPunishment(UUID.randomUUID().toString(), identity.id,
                identity.name, identity.server, kind, player, reason, duration, now, now,
                StaffPunishment.Status.PENDING, ipBan, command, "");
        history.add(entry);
        lastRequests.put(identity.scope(), new Request(entry.id(), now));
        save();
        return entry;
    }

    /** Pass the server system-message text plus SHOW_TEXT hover contents, never player chat. */
    public synchronized void observeMessage(String raw, String moderatorId, String moderatorName, String server) {
        Identity identity = identity(moderatorId, moderatorName, server);
        if (identity == null || raw == null || raw.isBlank() || raw.indexOf('➭') >= 0) return;
        StaffPunishmentFeedback.Parsed parsed = StaffPunishmentFeedback.parse(raw);
        if (parsed == null) return;
        long now = System.currentTimeMillis();
        expire(now);
        if ("reject".equals(parsed.type())) {
            reject(parsed, raw, identity, now);
            return;
        }
        StaffPunishment.Kind kind = switch (parsed.type()) {
            case "ban" -> StaffPunishment.Kind.BAN;
            case "mute" -> StaffPunishment.Kind.MUTE;
            default -> null;
        };
        if (kind == null || !validPlayer(parsed.player())) return;
        String executor = cleanField(parsed.executor());
        boolean personalResponse = executor.equalsIgnoreCase("you");
        // A visible punishment by another moderator never confirms our own attempt.
        if (!executor.isEmpty() && !personalResponse && !executor.equalsIgnoreCase(identity.name)) return;
        int candidate = candidate(identity, parsed.player(), kind, now);
        // A target-only broadcast cannot prove who punished them: another
        // moderator might act while our request is still pending.
        if (executor.isEmpty()) return;
        if (candidate >= 0) {
            StaffPunishment old = history.get(candidate);
            if (personalResponse && (old.status() != StaffPunishment.Status.PENDING
                    || now - old.createdAt() > PENDING_MILLIS)) return;
            history.set(candidate, new StaffPunishment(old.id(), old.moderatorId(), old.moderatorName(), old.server(),
                    old.kind(), old.player(), parsed.reason().isBlank() ? old.reason() : cleanField(parsed.reason()),
                    parsed.duration().isBlank() ? old.duration() : cleanField(parsed.duration()), old.createdAt(), now,
                    StaffPunishment.Status.CONFIRMED, old.ipBan() || parsed.ipBan(), old.command(), raw));
            lastRequests.remove(identity.scope());
            save();
            return;
        }
        // Independently broadcast own punishments (for example server-side checker verdicts)
        // are recorded only when the message explicitly identifies the current moderator.
        if (personalResponse) return;
        for (int i = history.size() - 1; i >= 0; i--) {
            StaffPunishment old = history.get(i);
            if (old.confirmed() && belongs(old, identity) && old.kind() == kind
                    && old.player().equalsIgnoreCase(parsed.player()) && now - old.updatedAt() < 10_000) return;
        }
        history.add(new StaffPunishment(UUID.randomUUID().toString(), identity.id, identity.name,
                identity.server, kind, parsed.player(), cleanField(parsed.reason()), cleanField(parsed.duration()),
                now, now, StaffPunishment.Status.CONFIRMED, parsed.ipBan(), "", raw));
        save();
    }

    private void reject(StaffPunishmentFeedback.Parsed parsed, String raw, Identity identity, long now) {
        int index = -1;
        if (validPlayer(parsed.player())) {
            for (int i = history.size() - 1; i >= 0; i--) {
                StaffPunishment entry = history.get(i);
                if (entry.status() == StaffPunishment.Status.PENDING && belongs(entry, identity)
                        && entry.player().equalsIgnoreCase(parsed.player()) && now - entry.createdAt() <= PENDING_MILLIS) {
                    index = i; break;
                }
            }
        } else {
            Request latest = lastRequests.get(identity.scope());
            if (latest != null && now - latest.time <= 10_000) {
                for (int i = history.size() - 1; i >= 0; i--) {
                    StaffPunishment entry = history.get(i);
                    if (entry.id().equals(latest.id) && entry.status() == StaffPunishment.Status.PENDING) {
                        index = i; break;
                    }
                }
            }
        }
        if (index >= 0) {
            history.set(index, history.get(index).withStatus(StaffPunishment.Status.REJECTED, raw, now));
            lastRequests.remove(identity.scope());
            save();
        }
    }

    private int candidate(Identity identity, String player, StaffPunishment.Kind kind, long now) {
        for (int i = history.size() - 1; i >= 0; i--) {
            StaffPunishment entry = history.get(i);
            if (belongs(entry, identity) && entry.kind() == kind && entry.player().equalsIgnoreCase(player)
                    && (entry.status() == StaffPunishment.Status.PENDING || entry.status() == StaffPunishment.Status.UNCONFIRMED)
                    && now - entry.createdAt() <= LATE_CONFIRMATION_MILLIS) return i;
        }
        return -1;
    }

    public synchronized void tick() {
        long now = System.currentTimeMillis();
        if (now - lastExpiryScan < 1000) return;
        lastExpiryScan = now;
        if (expire(now)) save();
    }

    private boolean expire(long now) {
        boolean changed = false;
        for (int i = 0; i < history.size(); i++) {
            StaffPunishment entry = history.get(i);
            if (entry.status() == StaffPunishment.Status.PENDING && now - entry.createdAt() >= PENDING_MILLIS) {
                history.set(i, entry.withStatus(StaffPunishment.Status.UNCONFIRMED, "No server confirmation received", now));
                changed = true;
            }
        }
        return changed;
    }

    public synchronized void disconnect() {
        boolean changed = false;
        long now = System.currentTimeMillis();
        for (int i = 0; i < history.size(); i++) {
            StaffPunishment entry = history.get(i);
            if (entry.status() == StaffPunishment.Status.PENDING) {
                history.set(i, entry.withStatus(StaffPunishment.Status.UNCONFIRMED, "Disconnected before server confirmation", now));
                changed = true;
            }
        }
        lastRequests.clear();
        if (changed) save();
    }

    public synchronized List<StaffPunishment> entries(String moderatorId, String server) {
        tick();
        String id = normalizeId(moderatorId), address = normalizeServer(server);
        boolean allServers = "".equals(server);
        if (id == null || address == null && !allServers) return List.of();
        return history.stream().filter(entry -> entry.moderatorId().equals(id) && (allServers || entry.server().equals(address)))
                .sorted(Comparator.comparingLong(StaffPunishment::createdAt).reversed()
                        .thenComparing(Comparator.comparingLong(StaffPunishment::updatedAt).reversed())).toList();
    }

    public synchronized Counts counts(String moderatorId, String server) {
        long bans = 0, mutes = 0, pending = 0, rejected = 0, unconfirmed = 0;
        for (StaffPunishment entry : entries(moderatorId, server)) {
            switch (entry.status()) {
                case CONFIRMED -> { if (entry.kind() == StaffPunishment.Kind.BAN) bans++; else mutes++; }
                case PENDING -> pending++;
                case REJECTED -> rejected++;
                case UNCONFIRMED -> unconfirmed++;
            }
        }
        return new Counts(bans, mutes, pending, rejected, unconfirmed);
    }

    public record Counts(long bans, long mutes, long pending, long rejected, long unconfirmed) {
        public long total() { return bans + mutes; }
    }

    private static ParsedCommand parseCommand(String raw) {
        if (raw == null || raw.indexOf('\n') >= 0 || raw.indexOf('\r') >= 0 || raw.length() > 2048) return null;
        String value = raw.strip();
        if (value.startsWith("/")) value = value.substring(1);
        String[] parts = value.split("\\s+");
        if (parts.length < 2) return null;
        String name = parts[0].toLowerCase(Locale.ROOT);
        if (!name.matches("(?:[a-z0-9_.-]+:)?(?:ban|tempban|ipban|banip|tempipban|mute|tempmute|ipmute)")) return null;
        name = name.substring(name.indexOf(':') + 1);
        boolean ip = name.contains("ip");
        StaffPunishment.Kind kind = name.contains("mute") ? StaffPunishment.Kind.MUTE : StaffPunishment.Kind.BAN;
        int index = 1;
        while (index < parts.length && parts[index].startsWith("-")) {
            if (parts[index].equalsIgnoreCase("-i")) ip = true;
            index++;
        }
        if (index >= parts.length || !validPlayer(parts[index])) return null;
        String player = parts[index++];
        String duration = "";
        List<String> reason = new ArrayList<>();
        for (; index < parts.length; index++) {
            String token = parts[index];
            if (token.startsWith("-")) { if (token.equalsIgnoreCase("-i")) ip = true; continue; }
            String normalized = durationToken(token);
            if (duration.isEmpty() && normalized != null) { duration = normalized; continue; }
            if (duration.isEmpty() && token.matches("[0-9]+(?:\\.[0-9]+)?") && index + 1 < parts.length) {
                String unit = durationUnit(parts[index + 1]);
                if (unit != null) { duration = token + unit; index++; continue; }
            }
            reason.add(token);
        }
        // A missing duration on a temporary command is not a valid punishment request.
        if ((name.equals("tempban") || name.equals("tempipban") || name.equals("tempmute")) && duration.isEmpty()) return null;
        return new ParsedCommand(kind, player, String.join(" ", reason), duration, ip, value);
    }

    private static String durationToken(String value) {
        String lower = value.toLowerCase(Locale.ROOT);
        if (lower.startsWith("duration:")) lower = lower.substring(9);
        if (lower.equals("permanent") || lower.equals("perm") || lower.equals("forever")) return "permanent";
        return COMPACT_DURATION.matcher(lower).matches() ? lower : null;
    }

    private static String durationUnit(String value) {
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "seconds", "second", "секунд", "секунды", "секунда", "сек" -> "s";
            case "minutes", "minute", "минут", "минуты", "минута", "мин" -> "m";
            case "hours", "hour", "часов", "часа", "час" -> "h";
            case "days", "day", "дней", "дня", "день" -> "d";
            case "weeks", "week", "недель", "недели", "неделя" -> "w";
            case "months", "month", "месяцев", "месяца", "месяц" -> "mo";
            case "years", "year", "лет", "года", "год" -> "y";
            default -> null;
        };
    }

    private void load() {
        if (!Files.isRegularFile(file)) return;
        boolean changed = false;
        try {
            JsonElement parsed = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
            if (!parsed.isJsonObject()) throw new IOException("Statistics root is not an object");
            preserved = parsed.getAsJsonObject().deepCopy();
            if (!preserved.has("entries") || !preserved.get("entries").isJsonArray()) return;
            for (JsonElement value : preserved.getAsJsonArray("entries")) {
                try {
                    StaffPunishment entry = GSON.fromJson(value, StaffPunishment.class);
                    if (!validEntry(entry)) continue;
                    if (entry.status() == StaffPunishment.Status.PENDING) {
                        entry = entry.withStatus(StaffPunishment.Status.UNCONFIRMED,
                                "Client restarted before server confirmation", System.currentTimeMillis());
                        changed = true;
                    }
                    history.add(entry);
                } catch (RuntimeException exception) {
                    System.err.println("[RxStaff] Invalid statistics entry: " + exception.getMessage());
                }
            }
        } catch (Exception exception) {
            System.err.println("[RxStaff] Cannot read statistics: " + exception.getMessage());
            try {
                Path backup = file.resolveSibling("statistics-invalid-" + System.currentTimeMillis() + ".json");
                Files.copy(file, backup);
            } catch (IOException backupFailure) {
                System.err.println("[RxStaff] Cannot preserve invalid history: " + backupFailure.getMessage());
            }
        }
        if (changed) save();
    }

    private static boolean validEntry(StaffPunishment entry) {
        return entry != null && entry.id() != null && normalizeId(entry.moderatorId()) != null
                && normalizeServer(entry.server()) != null && validPlayer(entry.moderatorName())
                && validPlayer(entry.player()) && entry.kind() != null && entry.status() != null
                && entry.reason() != null && entry.duration() != null && entry.command() != null
                && entry.createdAt() > 0 && entry.updatedAt() > 0;
    }

    private void save() {
        Path temporary = null;
        try {
            Files.createDirectories(file.getParent());
            JsonObject result = preserved.deepCopy();
            result.addProperty("schemaVersion", 1);
            result.add("entries", GSON.toJsonTree(history));
            temporary = Files.createTempFile(file.getParent(), "statistics-", ".tmp");
            Files.writeString(temporary, GSON.toJson(result) + System.lineSeparator(), StandardCharsets.UTF_8);
            try {
                Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            }
            preserved = result;
        } catch (Exception exception) {
            System.err.println("[RxStaff] Cannot save statistics: " + exception.getMessage());
        } finally {
            if (temporary != null) try { Files.deleteIfExists(temporary); } catch (IOException ignored) { }
        }
    }

    private static boolean validPlayer(String player) { return player != null && PLAYER.matcher(player).matches(); }
    private static String cleanField(String value) { return value == null ? "" : value.replace('\n', ' ').replace('\r', ' ').strip(); }
    private static String normalizeId(String value) {
        if (value == null) return null;
        try { return UUID.fromString(value).toString(); } catch (IllegalArgumentException ignored) { return null; }
    }
    private static String normalizeServer(String value) {
        return value == null || value.isBlank() || value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0
                ? null : value.strip().toLowerCase(Locale.ROOT);
    }
    private static Identity identity(String id, String name, String server) {
        String moderator = normalizeId(id), address = normalizeServer(server);
        return moderator == null || address == null || !validPlayer(name) ? null : new Identity(moderator, name, address);
    }
    private static boolean belongs(StaffPunishment entry, Identity identity) {
        return entry.moderatorId().equals(identity.id) && entry.server().equals(identity.server);
    }
    private record Identity(String id, String name, String server) { String scope() { return id + "\n" + server; } }
    private record Request(String id, long time) { }
    private record ParsedCommand(StaffPunishment.Kind kind, String player, String reason, String duration, boolean ipBan, String command) { }
}
