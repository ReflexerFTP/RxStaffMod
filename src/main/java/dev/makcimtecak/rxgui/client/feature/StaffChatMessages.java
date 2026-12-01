package dev.makcimtecak.rxgui.client.feature;

import net.minecraft.text.ClickEvent;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;

/** Message-local buttons keep their own author, even after later chat arrives. */
public final class StaffChatMessages {
    private StaffChatMessages() { }

    /** Adds the (muted) button; its token links the message to the mute as evidence. */
    public static Text decorate(Text message, String player, boolean muted, int accent, String token) {
        if (!muted || player == null || !player.matches("[A-Za-z0-9_]{3,16}")) return message;
        MutableText decorated = message.copy();
        decorated.append(Text.literal(" (muted)").setStyle(Style.EMPTY.withColor(accent & 0xFFFFFF)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/rxstaff mute " + player + (token.isEmpty() ? "" : " " + token)))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Text.literal("Выбрать правило для мута")))));
        return decorated;
    }
}
