package dev.makcimtecak.rxgui.client.feature;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** Human-readable exports; all counters use the same confirmed local records as Statistics. */
public final class StaffReports {
    private StaffReports() { }
    public static long dayStart(long now, int days) { return Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate().minusDays(days - 1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(); }
    public static String date(long time) { return DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(time)); }
    /** "2д 4ч", "3ч 15м", "12м" — for totals where seconds are noise. */
    public static String compact(long millis) {
        long minutes = Math.max(0, millis) / 60000, hours = minutes / 60;
        boolean en = StaffConfig.get().english();
        if (hours >= 24) return hours / 24 + (en ? "d " : "д ") + hours % 24 + (en ? "h" : "ч");
        if (hours > 0) return hours + (en ? "h " : "ч ") + minutes % 60 + (en ? "m" : "м");
        return minutes + (en ? "m" : "м");
    }
    public static String duration(long millis) { long seconds = Math.max(0, millis / 1000); return String.format(java.util.Locale.ROOT, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60); }
    public static String build(String owner, String moderator, long from, long to, boolean en, StaffJournal journal, StaffStatistics statistics) {
        List<StaffPunishment> actions = statistics.entries(owner, "").stream().filter(e -> e.confirmed() && e.createdAt() >= from && e.createdAt() < to).toList();
        var allChecks = journal.checks(owner);
        var checks = allChecks.stream().filter(e -> e.started() >= from && e.started() < to || e.ended() >= from && e.ended() < to).toList();
        long work = journal.shifts(owner).stream().mapToLong(s -> Math.max(0, Math.min(s.ended() == 0 ? System.currentTimeMillis() : s.ended(), to) - Math.max(from, s.started()))).sum();
        StringBuilder text = new StringBuilder("RxStaff — ").append(en ? "moderator report" : "отчёт модератора").append('\n')
                .append(en ? "Moderator: " : "Модератор: ").append(moderator).append('\n')
                .append(date(from)).append(" — ").append(date(to)).append('\n')
                .append(en ? "Shift time: " : "Время смен: ").append(duration(work)).append('\n')
                .append(en ? "Bans: " : "Баны: ").append(actions.stream().filter(e -> e.kind() == StaffPunishment.Kind.BAN).count())
                .append(en ? " | Mutes: " : " | Муты: ").append(actions.stream().filter(e -> e.kind() == StaffPunishment.Kind.MUTE).count()).append('\n')
                .append(en ? "Checks started: " : "Начато проверок: ").append(allChecks.stream().filter(c -> c.started() >= from && c.started() < to).count())
                .append(en ? " | Completed: " : " | Завершено: ").append(allChecks.stream().filter(c -> c.ended() >= from && c.ended() < to && (c.result().equals("finished") || c.result().equals("verdict"))).count()).append("\n\n");
        for (StaffPunishment entry : actions) text.append(date(entry.createdAt())).append(" | ").append(entry.kindLabel(en)).append(" | ").append(entry.player())
                .append(" | ").append(en ? "Reason: " : "Причина: ").append(entry.reason()).append(" | ").append(en ? "Duration: " : "Срок: ")
                .append(entry.duration().isBlank() ? "?" : entry.duration()).append(" | ").append(entry.server()).append('\n');
        if (actions.isEmpty()) text.append(en ? "No confirmed punishments in this period.\n" : "Нет подтверждённых наказаний за период.\n");
        for (StaffJournal.Check check : checks) text.append(en ? "Check: " : "Проверка: ").append(check.player()).append(" | ").append(date(check.started())).append(" | ").append(checkResult(check.result(), en)).append('\n');
        return text.append(en ? "\nLocal RxStaff history. Counts include server confirmations only." : "\nЛокальная история RxStaff. Наказания учтены только после подтверждения сервера.").toString();
    }
    public static String checkResult(String value, boolean en) { return switch (value) {
        case "active" -> en ? "In progress" : "Идёт"; case "finished" -> en ? "Finished" : "Завершена";
        case "verdict" -> en ? "Verdict applied" : "Вынесено решение"; case "expired" -> en ? "Time expired" : "Время истекло";
        case "disconnect" -> en ? "Disconnected" : "Отключение"; case "restart" -> en ? "Client restarted" : "Перезапуск клиента";
        default -> en ? "Interrupted" : "Прервана";
    }; }
}
