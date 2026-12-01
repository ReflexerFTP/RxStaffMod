package dev.makcimtecak.rxgui.client;

import dev.makcimtecak.rxgui.client.feature.StaffConfig;
import dev.makcimtecak.rxgui.client.feature.StaffTeam;

/** Sidebar navigation for the staff tools. {@link #label()} is the stable id used by navigation. */
enum RxCategory {
    BIND("Bind", "bind", "Клавиши", "Key bindings"),
    RULES("Rules", "rules", "Правила", "Rules"),
    CHAT("Chat", "chat", "Чат", "Chat"),
    MODER("Moder", "moder", "Модерация", "Moderation"),
    VISUALS("Visuals", "visuals", "Оформление", "Appearance"),
    STATISTICS("Statistics", "statistics", "Статистика", "Statistics"),
    SHIFTS("Shifts", "shifts", "Смены", "Shifts"),
    REPORTS("Reports", "reports", "Жалобы", "Reports"),
    HOME("Overview", "home", "Обзор", "Overview"),
    TEAM("Team", "team", "Команда", "Team"),
    STAFFCHAT("StaffChat", "staffchat", "Стафф-чат", "Staff chat");

    private final String label, icon, ru, en;

    RxCategory(String label, String icon, String ru, String en) {
        this.label = label;
        this.icon = icon;
        this.ru = ru;
        this.en = en;
    }

    String label() { return label; }
    String icon() { return icon; }
    String title() { return StaffConfig.get().text(ru, en); }

    /** Server-backed sections only appear when RxTeam grants the matching permission. */
    boolean visible() {
        return switch (this) {
            case TEAM -> StaffTeam.permitted("team") || StaffTeam.permitted("tops");
            case STAFFCHAT -> StaffTeam.permitted("chat");
            default -> true;
        };
    }
}
