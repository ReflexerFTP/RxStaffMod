package dev.makcimtecak.rxgui.client.feature;

import net.minecraft.text.*;
import java.util.*;

/** Changes only the moderator's displayed copy. The original evidence stays intact. */
public final class StaffChatHighlight {
    public static final int MESSAGE_COLOR=0xFFB09B, WORD_COLOR=0xFF667D, AD_MESSAGE_COLOR=0xA9C8FF, AD_COLOR=0x62AEFF,
            SPAM_MESSAGE_COLOR=0xFFD9A8, SPAM_COLOR=0xFFB454;
    public static final String AD_RULE="2.8";
    /** Evidence tokens of flagged messages, so a mute from them opens on the matching rule. */
    private static final Map<String,String> SUGGESTED=Collections.synchronizedMap(new LinkedHashMap<>(64,.75f,true){
        @Override protected boolean removeEldestEntry(Map.Entry<String,String> eldest){return size()>256;}
    });
    private StaffChatHighlight() { }

    /** Rules ticked in advance when a message breaks more than one rule (insult + caps, advert + flood...). */
    private static final Map<String,List<String>> PICKED=Collections.synchronizedMap(new LinkedHashMap<>(64,.75f,true){
        @Override protected boolean removeEldestEntry(Map.Entry<String,List<String>> eldest){return size()>256;}
    });

    public static String suggestedRule(String token) {return token==null?null:SUGGESTED.get(token);}
    public static List<String> preselected(String token) {return token==null?List.of():PICKED.getOrDefault(token,List.of());}

    /**
     * @param lexicon insult dictionary, or null when insult highlighting is off
     * @param ads whether advertising is highlighted
     * @param flood whether spam, flood and caps are highlighted
     */
    public static Text apply(Text message,String player,StaffChatLexicon lexicon,boolean ads,boolean flood,String token) {
        String plain=message.getString();
        // RxChecker relays the checked player's answers (AnyDesk ID, Discord): never treat those as advertising or flood.
        boolean checkChat=plain.stripLeading().startsWith("[Проверка]");
        int body=StaffChatFormat.bodyStart(plain,player);
        String text=plain.substring(body);
        List<StaffWordMatcher.Match> insults=lexicon==null?List.of():lexicon.find(text);
        List<StaffWordMatcher.Match> adverts=ads&&!checkChat?StaffAdDetector.find(text):List.of();
        List<StaffChatSpam.Hit> spam=flood&&!checkChat?StaffChatSpam.find(player,text,StaffNicknames.find(text),System.currentTimeMillis()):List.of();
        if(insults.isEmpty()&&adverts.isEmpty()&&spam.isEmpty())return message;
        if(token!=null&&!token.isEmpty()) {
            LinkedHashSet<String> found=new LinkedHashSet<>();
            if(!adverts.isEmpty())found.add(AD_RULE);
            for(var hit:spam)found.add(hit.kind().rule);
            // One clear rule opens the list on it. With an insult (several possible rules) or several
            // violations the detected rules are ticked, so the moderator adds the insult and mutes for all.
            if(insults.isEmpty()&&found.size()==1)SUGGESTED.put(token,found.getFirst());
            else if(!found.isEmpty())PICKED.put(token,List.copyOf(found));
        }
        int base=!insults.isEmpty()?MESSAGE_COLOR:!adverts.isEmpty()?AD_MESSAGE_COLOR:SPAM_MESSAGE_COLOR;
        List<StaffWordMatcher.Match> spamSpans=new ArrayList<>();
        for(var hit:spam)spamSpans.addAll(hit.spans());
        TreeSet<Integer> boundaries=new TreeSet<>();boundaries.add(body);boundaries.add(plain.length());
        for(var list:List.of(insults,adverts,spamSpans))for(var match:list){boundaries.add(body+match.start());boundaries.add(body+match.end());}
        MutableText marked=Text.empty();int[] offset={0};
        message.visit((Style style,String segment)->{
            int start=offset[0],end=start+segment.length(),cursor=start;
            while(cursor<end) {
                Integer boundary=boundaries.higher(cursor);int next=boundary==null?end:Math.min(end,boundary);
                Style paint=cursor>=body?style.withColor(base):style;
                for(var match:spamSpans)if(cursor>=body+match.start()&&cursor<body+match.end()){paint=paint.withColor(SPAM_COLOR).withBold(true);break;}
                for(var match:adverts)if(cursor>=body+match.start()&&cursor<body+match.end()){paint=paint.withColor(AD_COLOR).withBold(true);break;}
                for(var match:insults)if(cursor>=body+match.start()&&cursor<body+match.end()){paint=paint.withColor(WORD_COLOR).withBold(true);break;}
                marked.append(Text.literal(segment.substring(cursor-start,next-start)).setStyle(paint));cursor=next;
            }
            offset[0]=end;return Optional.empty();
        },Style.EMPTY);
        if(!insults.isEmpty()) {
            String words=String.join(", ",insults.stream().map(StaffWordMatcher.Match::word).distinct().limit(8).toList());
            marker(marked," [!]",WORD_COLOR,"Совпадения со словарём: "+words);
        }
        if(!adverts.isEmpty()) {
            String found=String.join(", ",adverts.stream().map(StaffWordMatcher.Match::word).distinct().limit(5).toList());
            marker(marked," [реклама]",AD_COLOR,"Похоже на рекламу: "+found+"\nПравило "+AD_RULE+". Кнопка (muted) откроет его сразу.");
        }
        for(var hit:spam)
            marker(marked," ["+hit.kind().label+"]",SPAM_COLOR,"Похоже на "+hit.kind().label+": "+hit.reason()+"\nПравило "+hit.kind().rule+". В муте можно отметить и другие правила.");
        return marked;
    }

    private static void marker(MutableText text,String label,int color,String hover) {
        text.append(Text.literal(label).setStyle(Style.EMPTY.withColor(color).withBold(true)
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,Text.literal(hover)))));
    }
}
