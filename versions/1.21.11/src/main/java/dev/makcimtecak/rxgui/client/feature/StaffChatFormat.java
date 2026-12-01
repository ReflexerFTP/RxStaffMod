package dev.makcimtecak.rxgui.client.feature;

import java.util.Collection;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The public-chat format observed in InfinityBox's server messages. */
public final class StaffChatFormat {
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{3,16}");
    private static final Pattern COLORS = Pattern.compile("(?i)§[0-9a-fk-orx]");
    private static final Pattern PRIVATE = Pattern.compile(
            "^\\[ᴍsɢ]\\s+\\(([A-Za-z0-9_]{3,16})\\)\\s+→\\s+\\((?:вы|you)\\):\\s*(\\S.*)$",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.DOTALL);
    private static final Pattern SPACE = Pattern.compile("[\\s\\p{Zs}]+");
    private static final Pattern VANILLA = Pattern.compile("^(?:\\[[^\\]\\r\\n]{1,64}]\\s+)?<([A-Za-z0-9_]{3,16})>\\s*");

    private StaffChatFormat() { }

    /** Only recognized player headers are omitted; ordinary signed chat is all body. */
    public static int bodyStart(String message, String player) {
        Matcher vanilla=VANILLA.matcher(message);
        if(vanilla.lookingAt()&&vanilla.group(1).equalsIgnoreCase(player))return vanilla.end();
        if (findPlayer(message, java.util.List.of(player)) == null) return 0;
        int leading=message.length()-message.stripLeading().length();
        Matcher privateMessage=PRIVATE.matcher(message).region(leading,message.length());
        if(privateMessage.matches())return privateMessage.start(2);
        int arrow=message.indexOf('➭');if(arrow<0)return 0;
        int start=arrow+1;while(start<message.length()&&Character.isWhitespace(message.charAt(start)))start++;
        return start;
    }

    public static String findPlayer(String message, Collection<String> onlinePlayers) {
        if (message == null || onlinePlayers == null || onlinePlayers.isEmpty()) return null;
        String plain = COLORS.matcher(message).replaceAll("").replace('\u00A0', ' ').strip();
        Matcher privateMessage = PRIVATE.matcher(plain);
        if (privateMessage.matches()) return canonical(privateMessage.group(1), onlinePlayers);

        int delimiter = plain.indexOf('➭');
        if (delimiter < 0 || delimiter > 256) return null;
        String header = plain.substring(0, delimiter);
        // Notifications may quote player chat in their body. Never search them
        // for a later nickname/arrow, and never search the chat message body.
        if (header.indexOf('\n') >= 0 || header.indexOf('\r') >= 0 || header.startsWith("[")
                || plain.substring(delimiter + 1).isBlank()) return null;
        String[] fields = SPACE.split(header.strip(), 3);
        if (fields.length < 2) return null;
        // Exactly: rank, username, optional clan/title. A suffix such as
        // "Press F" must not replace the real author with another online name.
        if (!rank(fields[0]) || !NAME.matcher(fields[1]).matches()) return null;
        return canonical(fields[1], onlinePlayers);
    }

    private static boolean rank(String value) {
        // Prefixes seen on InfinityBox use small-cap rank letters (and ⚡ for
        // ordinary players). Plain ASCII spellings cover resource-pack variants.
        return switch (value.toLowerCase(java.util.Locale.ROOT)) {
            case "⚡", "ᴀᴅᴍɪɴ", "ᴄᴜꜱᴛᴏᴍ", "ᴍᴇᴅɪᴀ", "ɪɴꜰɪɴɪᴛʏ", "ᴇᴍᴇʀᴀʟᴅ", "ɪʀᴏɴ", "ᴍᴏɴᴀʀᴄʜ",
                    "admin", "custom", "media", "infinity", "emerald", "iron", "monarch" -> true;
            default -> decorativeRank(value);
        };
    }

    private static boolean decorativeRank(String value) {
        // Additional donor ranks may change without a mod update. Accept one
        // decorative rank token, never ordinary Cyrillic notification prose.
        if (value.length() < 2 || value.length() > 32) return false;
        boolean decorated = false;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9' || c == '_') continue;
            if (c >= 0x0250 && c <= 0x02AF || c >= 0x1D00 && c <= 0x1DBF || c >= 0xA720 && c <= 0xA7FF) decorated = true;
            else return false;
        }
        return decorated;
    }

    private static String canonical(String name, Collection<String> onlinePlayers) {
        for (String online : onlinePlayers) {
            if (online != null && NAME.matcher(online).matches() && online.equalsIgnoreCase(name)) return online;
        }
        return null;
    }
}
