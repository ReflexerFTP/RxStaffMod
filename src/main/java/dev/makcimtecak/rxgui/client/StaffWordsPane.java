package dev.makcimtecak.rxgui.client;

import dev.makcimtecak.rxgui.client.feature.*;
import net.glintwein.ui.render.command.Context;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;
import java.util.*;

/** Searchable local dictionary editor shared by Classic and Modern. */
final class StaffWordsPane {
    private static final float X=204,W=796;
    private final StaffChatLexicon lexicon=StaffChatLexicon.get();
    private final Runnable back;
    private final List<Hit> hits=new ArrayList<>();
    private Context ctx;private float mx,my;
    private int tab,offset,accent,seenRevision=-1,seenTab=-1;
    private String draft="",query="",focus="draft",status="",seenQuery="";
    private boolean allSelected;
    private List<String> rows=List.of();
    private record Hit(float x,float y,float w,float h,Runnable action) { }
    StaffWordsPane(Runnable back){this.back=back;}
    void reset(){tab=offset=0;draft=query=status="";focus="draft";allSelected=false;seenRevision=-1;hits.clear();}
    void draw(Context canvas,float mouseX,float mouseY) {
        ctx=canvas;mx=mouseX;my=mouseY;hits.clear();accent=StaffTheme.fromId(StaffConfig.get().theme).accent(System.currentTimeMillis());
        RxStyle.heading(ctx,tr("Словарь чата","Chat dictionary"),tr("База: ","Built-in: ")+lexicon.base().size()+tr("   ·   Своих: ","   ·   Custom: ")+lexicon.custom().size()+tr("   ·   Исключений: ","   ·   Exceptions: ")+lexicon.excluded().size());
        button(X+661,83,135,31,tr("Назад","Back"),false,back);
        button(X,151,168,32,tr("Мои слова","My words"),tab==0,()->tab(0));
        button(X+180,151,168,32,tr("Встроенные","Built-in"),tab==1,()->tab(1));
        button(X+360,151,184,32,tr("Исключения","Exceptions"),tab==2,()->tab(2));
        RxStyle.toggle(ctx,X+W-51,155,StaffConfig.get().chatHighlightEnabled);
        RxText.line(ctx,tr("Подсветка","Highlight"),X+570,161,155,12,RxStyle.MUTED,false);
        hits.add(new Hit(X+W-70,145,70,42,()->{StaffConfig.get().chatHighlightEnabled=!StaffConfig.get().chatHighlightEnabled;StaffConfig.get().save();}));
        input(X,205,586,38,"draft",draft,tr("Новое слово или фраза…","New word or phrase…"));
        button(X+600,205,196,38,tr("Добавить","Add word"),true,this::add);
        input(X,258,W,34,"query",query,tr("Поиск в выбранном списке…","Search this list…"));
        updateRows();
        if(rows.isEmpty()) {
            RxStyle.surface(ctx,X,308,W,235);
            RxText.line(ctx,tr("Список пуст","No entries"),X+24,341,W-48,19,RxStyle.TEXT,true);
            RxText.paragraph(ctx,!query.isEmpty()?tr("По этому запросу ничего не найдено.","No entries match your search."):
                    tab==0?tr("Добавь своё слово или фразу в поле сверху. Оно начнёт подсвечиваться в новых сообщениях.","Add a word or phrase above. New messages will highlight matching text."):
                    tr("Встроенное слово можно исключить кнопкой рядом с ним.","Use the button beside a built-in word to exclude it."),X+24,385,W-48,13,RxStyle.MUTED,false,3);
        }
        for(int i=offset;i<Math.min(rows.size(),offset+6);i++) {
            String word=rows.get(i);float y=308+(i-offset)*41;boolean excluded=lexicon.excluded(word);
            RxStyle.surface(ctx,X,y,W,36);
            RxText.line(ctx,word,X+15,y+10,W-236,13,excluded?RxStyle.SUBTLE:RxStyle.TEXT,false);
            String title=tab==0?tr("Удалить","Remove"):excluded?tr("Вернуть","Restore"):tr("Исключить","Exclude");
            button(X+W-184,y+4,174,28,title,tab==2,()->{
                boolean saved=tab==0?lexicon.remove(word):lexicon.exclude(word,!excluded);
                status=saved?tr("Словарь сохранён","Dictionary saved"):tr("Не удалось сохранить словарь","Could not save the dictionary");
            });
        }
        RxText.line(ctx,rows.isEmpty()?"0":(offset+1)+"–"+Math.min(rows.size(),offset+6)+" / "+rows.size(),X,567,240,12,RxStyle.MUTED,false);
        button(X+W-104,561,45,29,"<",false,()->offset=Math.max(0,offset-6));
        button(X+W-45,561,45,29,">",false,()->offset=Math.min(Math.max(0,rows.size()-6),offset+6));
        RxText.line(ctx,status.isEmpty()?tr("Enter — добавить. Подсветка применяется к новым сообщениям.","Enter adds a word. Highlighting applies to new messages."):status,X,608,W,11,status.isEmpty()?RxStyle.SUBTLE:accent,false);
    }
    private void tab(int value){tab=value;offset=0;query="";focus="";allSelected=false;}
    private void updateRows() {
        if(seenRevision==lexicon.revision()&&seenTab==tab&&seenQuery.equals(query))return;
        List<String> source=switch(tab){case 1->lexicon.base();case 2->lexicon.excluded();default->lexicon.custom();};
        String needle=query.toLowerCase(Locale.ROOT).replace('ё','е');
        rows=source.stream().filter(word->word.contains(needle)).toList();offset=Math.clamp(offset,0,Math.max(0,rows.size()-6));
        seenRevision=lexicon.revision();seenTab=tab;seenQuery=query;
    }
    private void add() {
        StaffChatLexicon.Result result=lexicon.add(draft);
        status=switch(result){
            case ADDED->tr("Слово добавлено и сохранено","Word added and saved");
            case EXISTS->tr("Это слово уже есть в словаре","This entry is already in the dictionary");
            case INVALID->tr("Введите 2–64 символа: слово или фразу до 4 слов.","Enter 2–64 characters: a word or phrase of up to 4 words.");
            case LIMIT->tr("Достигнут предел: 2000 личных записей","Limit reached: 2000 custom entries");
            case IO_ERROR->tr("Не удалось сохранить словарь","Could not save the dictionary");
        };
        if(result==StaffChatLexicon.Result.ADDED){draft="";query="";tab=0;offset=0;focus="draft";allSelected=false;}
    }
    boolean click(float x,float y) {
        for(Hit hit:hits)if(inside(x,y,hit.x,hit.y,hit.w,hit.h)){hit.action.run();return true;}
        focus="";allSelected=false;return false;
    }
    boolean scroll(float x,float y,double amount) {
        if(!inside(x,y,X,300,W,256))return false;
        offset=Math.clamp(offset+(amount>0?-3:amount<0?3:0),0,Math.max(0,rows.size()-6));return true;
    }
    boolean key(int key,int modifiers) {
        boolean ctrl=(modifiers&GLFW.GLFW_MOD_CONTROL)!=0;
        if(ctrl&&key==GLFW.GLFW_KEY_F){focus="query";allSelected=true;return true;}
        if(key==GLFW.GLFW_KEY_ESCAPE){if(!focus.isEmpty()){focus="";allSelected=false;}else back.run();return true;}
        if(focus.isEmpty())return false;
        if(ctrl&&key==GLFW.GLFW_KEY_A){allSelected=true;return true;}
        if(key==GLFW.GLFW_KEY_ENTER||key==GLFW.GLFW_KEY_KP_ENTER){if(focus.equals("draft"))add();else focus="";return true;}
        if(key==GLFW.GLFW_KEY_BACKSPACE||key==GLFW.GLFW_KEY_DELETE){String value=value();set(allSelected||value.isEmpty()?"":value.substring(0,value.offsetByCodePoints(value.length(),-1)));allSelected=false;return true;}
        if(ctrl&&key==GLFW.GLFW_KEY_V){String pasted=MinecraftClient.getInstance().keyboard.getClipboard();for(int i=0;i<Math.min(128,pasted.length());i++)character(pasted.charAt(i));return true;}
        return true;
    }
    boolean character(char c) {
        if(focus.isEmpty())return false;
        if(Character.isLetterOrDigit(c)||c==' '){String value=allSelected?"":value();if(value.length()<64)set(value+c);allSelected=false;}
        return true;
    }
    private String value(){return focus.equals("draft")?draft:query;}
    private void set(String value){if(focus.equals("draft"))draft=value;else{query=value;offset=0;}}
    private void input(float x,float y,float w,float h,String id,String value,String placeholder) {
        boolean active=focus.equals(id);
        RxStyle.input(ctx,x,y,w,h,value,placeholder,active);
        // Ctrl+A selection is shown as a tinted field so Backspace clearing everything is not a surprise.
        if(active&&allSelected&&!value.isEmpty())ctx.drawRect(x+8,y+6,Math.min(w-16,RxText.width(value,12)+10),h-12,new net.glintwein.ui.data.BorderRadius(4),RxStyle.alpha(RxStyle.accent(),60));
        hits.add(new Hit(x,y,w,h,()->{focus=id;allSelected=false;}));
    }
    private void button(float x,float y,float w,float h,String title,boolean selected,Runnable action){RxStyle.button(ctx,x,y,w,h,title,selected,inside(mx,my,x,y,w,h));hits.add(new Hit(x,y,w,h,action));}
    private static boolean inside(float x,float y,float left,float top,float w,float h){return x>=left&&x<left+w&&y>=top&&y<top+h;}
    private static String tr(String ru,String en){return StaffConfig.get().text(ru,en);}
}
