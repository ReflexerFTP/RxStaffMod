package dev.makcimtecak.rxgui.client.feature;

import com.google.gson.*;
import net.fabricmc.loader.api.FabricLoader;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Local additions and exceptions survive client upgrades; the bundled list is read-only. */
public final class StaffChatLexicon {
    public enum Result { ADDED, EXISTS, INVALID, LIMIT, IO_ERROR }
    private static final Gson GSON=new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static StaffChatLexicon instance;
    private final Path file;
    private final List<String> base;
    private final Set<String> custom=new TreeSet<>(), excluded=new TreeSet<>();
    private JsonObject preserved=new JsonObject();
    private volatile StaffWordMatcher matcher;
    private int revision;
    public static synchronized StaffChatLexicon get() {
        if(instance==null)instance=new StaffChatLexicon(FabricLoader.getInstance().getConfigDir().resolve("rxstaff/chat-words.json"));
        return instance;
    }
    public StaffChatLexicon(Path file) {
        this.file=file;
        Set<String> bundled=new TreeSet<>();
        try(var stream=StaffChatLexicon.class.getResourceAsStream("/assets/rxgui/chat-insults.txt")) {
            if(stream==null)throw new IOException("Bundled vocabulary missing");
            try(var reader=new BufferedReader(new InputStreamReader(stream,StandardCharsets.UTF_8))) {
                reader.lines().filter(line->!line.startsWith("#")).map(StaffWordMatcher::entry).filter(word->!word.isEmpty()).forEach(bundled::add);
            }
        }catch(IOException e){System.err.println("[RxStaff] Cannot load chat vocabulary: "+e.getMessage());}
        base=List.copyOf(bundled);
        if(Files.isRegularFile(file))try {
            if(Files.size(file)>512_000)throw new IOException("Local vocabulary is too large");
            JsonElement json=JsonParser.parseString(Files.readString(file,StandardCharsets.UTF_8));
            if(!json.isJsonObject())throw new IOException("Expected a vocabulary object");
            preserved=json.getAsJsonObject();read("words",custom);read("excluded",excluded);
        }catch(Exception e){
            System.err.println("[RxStaff] Cannot read local chat vocabulary: "+e.getMessage());
            try {Path backup=file.resolveSibling("chat-words.invalid-backup.json");if(!Files.exists(backup))Files.copy(file,backup);}catch(IOException ignored) { }
        }
        rebuild();
    }
    private void read(String key,Set<String> target) {
        if(!preserved.has(key)||!preserved.get(key).isJsonArray())return;
        for(JsonElement value:preserved.getAsJsonArray(key)) {
            if(target.size()>=2000)break;
            if(value.isJsonPrimitive()&&value.getAsJsonPrimitive().isString()) {String clean=StaffWordMatcher.entry(value.getAsString());if(!clean.isEmpty())target.add(clean);}
        }
    }
    public List<StaffWordMatcher.Match> find(String text) {return matcher.find(text);}
    public List<String> base() {return base;}
    public synchronized List<String> custom() {return List.copyOf(custom);}
    public synchronized List<String> excluded() {return List.copyOf(excluded);}
    public synchronized boolean excluded(String word) {return excluded.contains(word);}
    public synchronized int revision() {return revision;}
    public synchronized Result add(String input) {
        String word=StaffWordMatcher.entry(input);
        if(word.isEmpty())return Result.INVALID;
        if(base.contains(word)||custom.contains(word))return Result.EXISTS;
        if(custom.size()>=2000)return Result.LIMIT;
        custom.add(word);
        if(!save()){custom.remove(word);return Result.IO_ERROR;}
        rebuild();return Result.ADDED;
    }
    public synchronized boolean remove(String word) {
        if(!custom.remove(word))return false;
        if(!save()){custom.add(word);return false;}rebuild();return true;
    }
    public synchronized boolean exclude(String input,boolean ignore) {
        String word=StaffWordMatcher.entry(input);
        if(word.isEmpty()||ignore&&excluded.size()>=2000&&!excluded.contains(word))return false;
        boolean had=excluded.contains(word);
        if(ignore)excluded.add(word);else excluded.remove(word);
        if(!save()){if(had)excluded.add(word);else excluded.remove(word);return false;}
        rebuild();return true;
    }
    private void rebuild() {
        List<String> all=new ArrayList<>(base);all.addAll(custom);matcher=new StaffWordMatcher(all,excluded);revision++;
    }
    private boolean save() {
        Path temporary=null;
        try {
            Files.createDirectories(file.getParent());
            JsonObject data=preserved.deepCopy();data.addProperty("version",1);data.add("words",GSON.toJsonTree(custom));data.add("excluded",GSON.toJsonTree(excluded));
            temporary=Files.createTempFile(file.getParent(),"chat-words-",".tmp");Files.writeString(temporary,GSON.toJson(data)+"\n",StandardCharsets.UTF_8);
            try {Files.move(temporary,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
            catch(AtomicMoveNotSupportedException e){Files.move(temporary,file,StandardCopyOption.REPLACE_EXISTING);}
            preserved=data;return true;
        }catch(IOException e){System.err.println("[RxStaff] Cannot save local chat vocabulary: "+e.getMessage());return false;}
        finally {if(temporary!=null)try{Files.deleteIfExists(temporary);}catch(IOException ignored){}}
    }
}
