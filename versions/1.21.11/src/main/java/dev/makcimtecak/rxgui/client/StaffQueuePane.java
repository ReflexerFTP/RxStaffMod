package dev.makcimtecak.rxgui.client;

import dev.makcimtecak.rxgui.client.feature.*;
import net.glintwein.ui.data.BorderRadius;
import net.glintwein.ui.render.command.Context;
import net.minecraft.client.MinecraftClient;
import java.util.*;

/** Shared server queue: list, ownership and a deliberately confirmed resolution. */
final class StaffQueuePane {
    private record Hit(float x, float y, float w, float h, Runnable action) { }
    private final List<Hit> hits = new ArrayList<>();
    private String selected = "", resolving = "";
    private long resolveOpened;
    private int offset;
    private Context ctx;
    private float mx, my;
    void reset() { selected = resolving = ""; offset = 0; hits.clear(); }
    void draw(Context ctx, float mx, float my) {
        this.ctx = ctx; this.mx = mx; this.my = my; hits.clear();
        int period = StaffLiveData.period();
        RxStyle.heading(ctx, tr("Очередь жалоб", "Report queue"), period == 0 ? tr("Общая очередь команды, возьми игрока в работу", "Shared team queue")
                : tr("Игроки, на которых жаловались за период", "Players reported in the period"));
        // Period: the mod pages through the queue itself, RxReport stays as it is.
        String[] periods = {tr("Всё время", "All time"), tr("24 часа", "24 hours"), tr("7 дней", "7 days"), tr("30 дней", "30 days")};
        for (int i = 0; i < 4; i++) { int value = i; button(614 + i * 98, 83, 92, 30, periods[i], period == i, () -> { offset = 0; selected = resolving = ""; StaffLive.period(value); }); }
        metric(204, StaffLiveData.period() == 0 ? tr("В очереди", "In queue") : tr("За период", "In period"), StaffLiveData.total());
        metric(474, tr("Свободны", "Unassigned"), StaffLiveData.waiting());
        metric(744, tr("Мои", "Assigned to me"), StaffLiveData.mine());
        if (!StaffLiveData.reportsFresh()) {
            RxStyle.surface(ctx,204,226,796,352);
            RxStyle.iconTile(ctx,"reports",232,250,44,RxStyle.accent());
            String status = StaffLiveData.reportsStatus();
            text(tr("Нет актуальных данных", "No current data"), 232,318,730,21,RxStyle.TEXT,true);
            String message = status.equals("denied") ? tr("Нет права rxreport.reports.use. Обратитесь к администрации.", "Missing rxreport.reports.use permission. Contact an administrator.")
                    : status.equals("unavailable") ? tr("Для общей очереди на сервере нужен RxReport 1.2.0 или новее.", "The shared queue needs RxReport 1.2.0 or later on the server.")
                    : tr("Ожидаем ответа сервера. Действия временно недоступны.", "Waiting for the server. Actions are temporarily unavailable.");
            RxText.paragraph(ctx,message,232,356,730,13,RxStyle.MUTED,false,3);
            button(232,485,235,40,tr("Меню жалоб сервера", "Server report menu"),false,StaffRuntime::openReports);
            button(483,485,170,40,tr("Обновить", "Refresh"),false,()->StaffLive.browse(0,0,0));
            return;
        }
        String[] filters={tr("Все","All"),tr("Свободны","Unassigned"),tr("Мои","Mine")};
        for(int i=0;i<3;i++) { int value=i; button(204+i*130,226,120,30,filters[i],StaffLiveData.filter()==i,()->{offset=0;selected=resolving="";StaffLive.browse(0,StaffLiveData.sort(),value);}); }
        String[] sorting={tr("Больше жалоб","Most reports"),tr("Сначала новые","Newest first"),tr("Сначала старые","Oldest first")};
        button(744,226,256,30,sorting[StaffLiveData.sort()]+"  >",false,()->{offset=0;StaffLive.browse(0,(StaffLiveData.sort()+1)%3,StaffLiveData.filter());});
        RxStyle.surface(ctx,204,270,382,308); RxStyle.surface(ctx,600,270,400,308);
        if(StaffLiveData.periodLoading()) {
            RxStyle.empty(ctx,204,270,382,308,"clock",tr("Собираю жалобы","Collecting reports"),tr("Листаю очередь от новых к старым до начала периода.","Paging through the queue back to the start of the period."));
            text(tr("Обновление…","Updating…"),600,598,400,11,RxStyle.MUTED,false);
            return;
        }
        List<StaffLiveData.Report> rows=StaffLiveData.reports();
        offset=Math.clamp(offset,0,Math.max(0,rows.size()-5));
        for(int i=0;i<5&&i+offset<rows.size();i++) {
            var r=rows.get(i+offset); float y=278+i*58;
            boolean active=selected.equals(r.id());
            float t=RxStyle.ease(212,y,366,active||inside(212,y,366,54)?1:0);
            if(t>.01f) ctx.drawRect(212,y,366,54,new BorderRadius(9),RxStyle.alpha(RxStyle.accent(),Math.round((active?38:16)*t)));
            if(active) ctx.drawRect(212,y+14,3,26,new BorderRadius(1.5f),RxStyle.accent());
            text(r.name(),226,y+8,254,14,RxStyle.TEXT,true);
            boolean free=r.owner().isEmpty();
            ctx.drawRect(226,y+36,6,6,new BorderRadius(3),free?RxStyle.WARNING:RxStyle.SUCCESS);
            text(free?tr("Свободен","Unassigned"):tr("В работе: ","Assigned: ")+r.ownerName(),238,y+32,270,10,RxStyle.MUTED,false);
            RxStyle.badge(ctx,String.valueOf(r.count()),532,y+17,34,r.count()>=5?RxStyle.DANGER:RxStyle.accent());
            hits.add(new Hit(212,y,366,54,()->{selected=r.id();resolving="";}));
        }
        if(rows.isEmpty()) RxStyle.empty(ctx,204,270,382,308,"tick",tr("Жалоб нет","All clear"),tr("Новые жалобы появятся здесь автоматически.","New reports will appear here automatically."));
        RxStyle.scrollbar(ctx,580,282,290,offset,Math.max(0,rows.size()-5));
        var report=rows.stream().filter(r->selected.equals(r.id())).findFirst().orElse(null);
        if(report==null) {
            text(tr("Выберите игрока", "Select a player"),625,300,350,20,RxStyle.TEXT,true);
            RxText.paragraph(ctx,tr("Слева — жалобы. Здесь появятся причина и действия для выбранного игрока.","Select a row to see the latest reason and available actions."),625,345,350,13,RxStyle.MUTED,false,4);
        } else details(report);
        button(204,590,44,29,"<",false,()->{offset=0;StaffLive.browse(StaffLiveData.page()-1,StaffLiveData.sort(),StaffLiveData.filter());});
        text((StaffLiveData.page()+1)+" / "+StaffLiveData.pages(),264,597,94,11,RxStyle.MUTED,false);
        button(361,590,44,29,">",false,()->{offset=0;StaffLive.browse(StaffLiveData.page()+1,StaffLiveData.sort(),StaffLiveData.filter());});
        String footer = period == 0 ? (StaffLive.busy() ? tr("Обновление…", "Updating…") : tr("Синхронизировано с сервером", "Synced with server"))
                : tr("Число у игрока: все его нерешённые жалобы", "The number is all unresolved reports") + (StaffLiveData.periodTruncated() ? tr(". Показаны последние 200", ". Latest 200 shown") : "");
        text(footer,420,598,580,11,RxStyle.MUTED,false);
    }
    private void details(StaffLiveData.Report r) {
        String me=StaffStatisticsRuntime.moderatorId();
        boolean own=!r.owner().isEmpty()&&r.owner().equals(me);
        text(r.name(),624,291,352,22,RxStyle.TEXT,true);
        text(tr("Нерешённых жалоб: ","Unresolved: ")+r.count()+", "+(r.owner().isEmpty()?tr("свободен","unassigned"):r.ownerName()),624,326,352,11,RxStyle.accent(),true);
        text(tr("Последняя жалоба: ","Latest report: ")+StaffReports.date(r.lastAt()),624,342,352,10,RxStyle.SUBTLE,false);
        RxText.paragraph(ctx,r.reason(),624,364,352,13,RxStyle.MUTED,false,3);
        if(resolving.equals(r.id())) {
            text(tr("Отметить просмотренные жалобы?","Resolve the displayed reports?"),624,437,352,12,RxStyle.TEXT,true);
            button(624,471,170,36,tr("Подтвердить","Confirm"),true,()->{if(System.nanoTime()-resolveOpened>250_000_000L&&StaffLive.action("resolve",r))resolving="";});
            button(808,471,168,36,tr("Отмена","Cancel"),false,()->resolving="");
            text(tr("Новые жалобы останутся в очереди.","New reports remain in the queue."),624,527,352,11,RxStyle.MUTED,false);
        } else {
            if(r.owner().isEmpty()||own) button(624,436,352,34,own?tr("Вернуть в очередь","Release claim"):tr("Взять в работу","Claim reports"),!own,()->StaffLive.action(own?"release":"claim",r));
            else text(tr("Уже в работе у ","Already assigned to ")+r.ownerName(),624,445,352,12,RxStyle.MUTED,false);
            if(own) {
                button(804,481,172,34,tr("На проверку","Start check"),true,()->MinecraftClient.getInstance().setScreen(RxStaffScreen.check(r.name())));
                button(624,527,352,30,tr("Отметить разобранными","Mark as resolved"),false,()->{resolving=r.id();resolveOpened=System.nanoTime();});
            }
            String status=StaffLiveData.reportsStatus();
            if(!status.equals("ok")) text(tr("Состояние изменилось. Обновите выбор.","State changed. Review the selection."),624,563,352,10,RxStyle.WARNING,false);
        }
    }
    private void metric(float x,String title,int value) {
        RxStyle.surface(ctx,x,148,256,64); text(title,x+18,160,214,RxStyle.SMALL,RxStyle.MUTED,false);
        text(StaffLiveData.reportsFresh()&&!StaffLiveData.periodLoading()?String.valueOf(value):"—",x+18,178,214,RxStyle.HEADING,RxStyle.TEXT,true);
    }
    boolean click(float x,float y) {
        for(int i=hits.size()-1;i>=0;i--) { Hit h=hits.get(i); if(x>=h.x&&x<h.x+h.w&&y>=h.y&&y<h.y+h.h) {h.action.run();StaffRuntime.sound();return true;} }
        return false;
    }
    boolean scroll(float x,float y,double amount) {
        if(x<204||x>586||y<270||y>578)return false;
        offset=Math.clamp(offset+(amount>0?-1:1),0,Math.max(0,StaffLiveData.reports().size()-5));return true;
    }
    private void button(float x,float y,float w,float h,String label,boolean active,Runnable action) {
        RxStyle.button(ctx,x,y,w,h,label,active,inside(x,y,w,h)); hits.add(new Hit(x,y,w,h,action));
    }
    private boolean inside(float x,float y,float w,float h) {return mx>=x&&mx<x+w&&my>=y&&my<y+h;}
    private void text(String s,float x,float y,float w,float size,int color,boolean bold) {RxText.line(ctx,s,x,y,w,size,color,bold);}
    private String tr(String ru,String en) {return StaffConfig.get().text(ru,en);}
}
