package dev.makcimtecak.rxgui.client.feature;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;

/** Immutable, bounded whole-word matcher. No user-supplied regular expressions. */
public final class StaffWordMatcher {
    public record Match(int start, int end, String word) { }
    private record Token(int start, int end, String text) { }
    private static final Pattern TOKEN = Pattern.compile("[\\p{L}\\p{N}\\p{M}\\p{Cf}_@$]+");
    private static final Pattern GAP = Pattern.compile("[\\s._*·\\-]{1,3}");
    private static final Pattern SPACE = Pattern.compile("[\\s\\p{Zs}]+");
    private static final Pattern CYRILLIC = Pattern.compile("[а-я]");
    private static final Set<String> AMBIGUOUS_TRANSLIT = Set.of("her","ham");
    private final Map<String,String> words;
    private final Set<String> exceptions;
    private final int maxPhrase;

    public StaffWordMatcher(Collection<String> dictionary, Collection<String> excluded) {
        Map<String,String> index = new HashMap<>();
        int longest = 1;
        for (String word : dictionary) {
            boolean cyrillic=CYRILLIC.matcher(word).find();
            for (String key : keys(word)) {
                // Common English words must not become accidental Russian transliterations.
                if (cyrillic && AMBIGUOUS_TRANSLIT.contains(key)) continue;
                index.putIfAbsent(key, word);
            }
            longest = Math.max(longest, word.split(" ").length);
        }
        Set<String> ignored = new HashSet<>();
        for (String word : excluded) ignored.addAll(keys(word));
        words = Map.copyOf(index); exceptions = Set.copyOf(ignored); maxPhrase = Math.min(4,longest);
    }

    public List<Match> find(String message) {
        if (message == null || message.isBlank()) return List.of();
        String bounded = message.substring(0, Math.min(8192, message.length()));
        var matcher = TOKEN.matcher(bounded);
        List<Token> tokens = new ArrayList<>();
        while (matcher.find()) tokens.add(new Token(matcher.start(),matcher.end(),matcher.group()));
        List<Match> found = new ArrayList<>();
        for (int i=0;i<tokens.size();i++) {
            Token first=tokens.get(i);
            String word=lookup(first.text());
            if(word!=null) found.add(new Match(first.start(),first.end(),word));
            StringBuilder phrase=new StringBuilder(first.text());
            for(int j=i+1;j<Math.min(tokens.size(),i+maxPhrase);j++) {
                Token previous=tokens.get(j-1), next=tokens.get(j);
                if(!bounded.substring(previous.end(),next.start()).matches("[\\s\\p{Zs}]+")) break;
                phrase.append(' ').append(next.text());
                word=lookup(phrase.toString());
                if(word!=null) found.add(new Match(first.start(),next.end(),word));
            }
            // Deliberately spaced letters, e.g. д е б и л or д.е.б.и.л.
            // Never concatenate ordinary multi-letter words or arbitrary substrings.
            if(normal(first.text()).length()==1) {
                StringBuilder joined=new StringBuilder(first.text()); int end=i+1;
                while(end<tokens.size()&&end<i+24) {
                    Token previous=tokens.get(end-1), next=tokens.get(end);
                    if(normal(next.text()).length()!=1 || !GAP.matcher(bounded.substring(previous.end(),next.start())).matches()) break;
                    joined.append(next.text()); end++;
                }
                if(end-i>=3) {
                    word=lookup(joined.toString());
                    if(word!=null) found.add(new Match(first.start(),tokens.get(end-1).end(),word));
                }
            }
            if(found.size()>=64) break;
        }
        found.sort(Comparator.comparingInt(Match::start).thenComparing(Comparator.comparingInt(Match::end).reversed()));
        List<Match> unique=new ArrayList<>(); int through=-1;
        for(Match match:found) if(match.start()>=through) {unique.add(match);through=match.end();}
        return List.copyOf(unique);
    }

    private String lookup(String word) {
        Set<String> candidates=keys(word);
        for(String key:candidates) if(exceptions.contains(key)) return null;
        for(String key:candidates) {String result=words.get(key);if(result!=null)return result;}
        return null;
    }

    /** Editor entries are literal words/phrases, 2..64 characters and at most 4 words. */
    public static String entry(String text) {
        if(text==null || text.length()>128) return "";
        String word=SPACE.matcher(Normalizer.normalize(text,Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).replace('ё','е').strip()).replaceAll(" ");
        if(word.length()<2||word.length()>64||word.split(" ").length>4 || !word.matches("[\\p{L}\\p{N}]+(?: [\\p{L}\\p{N}]+)*"))return "";
        return word;
    }
    private static Set<String> keys(String text) {
        String raw=normal(text), visual=visual(raw);
        return new LinkedHashSet<>(List.of(raw,visual,latin(raw,0),latin(visual,0),latin(raw,1),latin(visual,1),latin(raw,2),latin(visual,2),latin(raw,3),latin(visual,3)));
    }
    private static String normal(String text) {
        String value=Normalizer.normalize(text,Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).replace('ё','е');
        StringBuilder out=new StringBuilder(); char previous=0;
        for(int i=0;i<value.length();i++) {
            char c=value.charAt(i);
            int type=Character.getType(c);
            if(c=='_'||type==Character.FORMAT||type==Character.NON_SPACING_MARK||type==Character.COMBINING_SPACING_MARK)continue;
            c=switch(c){case '0'->'о';case '1'->'и';case '3'->'е';case '4'->'ч';case '5','$'->'с';case '6'->'б';case '@'->'а';default->c;};
            if(c==previous)continue;
            out.append(c);previous=c;
        }
        return out.toString();
    }
    private static String visual(String text) {
        StringBuilder out=new StringBuilder();
        for(char c:text.toCharArray())out.append(switch(c){case 'a'->'а';case 'c'->'с';case 'e'->'е';case 'k'->'к';case 'm'->'м';case 'o'->'о';case 'p'->'р';case 't'->'т';case 'x'->'х';case 'y'->'у';default->c;});
        return out.toString();
    }
    private static String latin(String text,int variant) {
        StringBuilder out=new StringBuilder();
        for(char c:text.toCharArray())out.append(switch(c){
            case 'а'->"a";case 'б'->"b";case 'в'->"v";case 'г'->"g";case 'д'->"d";case 'е'->"e";case 'ж'->"zh";
            case 'з'->"z";case 'и'->"i";case 'й'->variant%2==0?"y":"i";case 'к'->"k";case 'л'->"l";case 'м'->"m";case 'н'->"n";case 'о'->"o";
            case 'п'->"p";case 'р'->"r";case 'с'->"s";case 'т'->"t";case 'у'->"u";case 'ф'->"f";case 'х'->variant>=2?"kh":"h";
            case 'ц'->variant>=2?"ts":"c";case 'ч'->"ch";case 'ш'->"sh";case 'щ'->variant>=2?"shch":"sch";case 'ы'->"y";case 'э'->"e";case 'ю'->"yu";case 'я'->"ya";
            case 'ь','ъ'->"";default->String.valueOf(c);
        });
        return out.toString();
    }
}
