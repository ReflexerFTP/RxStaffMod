package dev.makcimtecak.rxgui.client.feature;

/** One local moderation-history entry. Only CONFIRMED entries contribute to totals. */
public record StaffPunishment(
        String id, String moderatorId, String moderatorName, String server,
        Kind kind, String player, String reason, String duration,
        long createdAt, long updatedAt, Status status, boolean ipBan,
        String command, String feedback) {

    public enum Kind { BAN, MUTE }
    public enum Status { PENDING, CONFIRMED, REJECTED, UNCONFIRMED }

    public boolean confirmed() { return status == Status.CONFIRMED; }
    public String target() { return player; }
    public long time() { return createdAt; }

    public String statusLabel(boolean english) {
        return switch (status) {
            case PENDING -> english ? "Awaiting server" : "Ожидание сервера";
            case CONFIRMED -> english ? "Confirmed" : "Подтверждено";
            case REJECTED -> english ? "Rejected" : "Отклонено";
            case UNCONFIRMED -> english ? "Unconfirmed" : "Не подтверждено";
        };
    }

    public String kindLabel(boolean english) {
        if (kind == Kind.MUTE) return english ? "Mute" : "Мут";
        return ipBan ? (english ? "IP ban" : "IP-бан") : (english ? "Ban" : "Бан");
    }

    StaffPunishment withStatus(Status next, String message, long now) {
        return new StaffPunishment(id, moderatorId, moderatorName, server, kind, player, reason, duration,
                createdAt, now, next, ipBan, command, message == null ? "" : message);
    }
}
