package wayfinder;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import static wayfinder.Menu.*;

/** Batch counts are saved. Inventory counts exist only in memory. */
final class Crafting {
    static final String KEY="craftBatches";
    final Codex book;
    private final Prefs prefs;
    private final Map<String,Integer> batches=new LinkedHashMap<>();
    private final Map<String,Integer> required=new LinkedHashMap<>();
    private final Map<String,Integer> have=new HashMap<>();
    private final List<String> titles=new ArrayList<>();
    private List<Line> materials=List.of();
    private int fee,lastTick=-1;
    private int percent;
    record Line(String name,String counts,boolean ready){}

    Crafting(Codex book,Prefs prefs){
        this.book=book;this.prefs=prefs;
        for(String pair:prefs.values.getProperty(KEY,"").split("\\|")){
            int at=pair.indexOf(':');
            if(at<1||at>2)continue;
            String name=pair.substring(at+1);
            if(!recipe(book.entries.get(name)))continue;
            try{
                int n=Integer.parseInt(pair.substring(0,at));
                if(n>=1&&n<=99)batches.put(name,n);
            }catch(NumberFormatException ignored){}
        }
        rebuild();
    }
    static boolean recipe(Codex.Entry e){return e!=null&&e.tab()==0&&e.category().equals("Recipe");}
    int quantity(String name){return batches.getOrDefault(name,0);}
    Set<String> pins(){return Collections.unmodifiableSet(batches.keySet());}
    void set(String name,int n){
        if(!recipe(book.entries.get(name))||n<0||n>99||n==quantity(name))return;
        if(n==0)batches.remove(name);else batches.put(name,n);
        var encoded=new StringJoiner("|");
        batches.forEach((title,count)->encoded.add(count+":"+title));
        prefs.set(KEY,batches.isEmpty()?null:encoded.toString());
        rebuild();
    }
    private void rebuild(){
        titles.clear();required.clear();fee=0;lastTick=-1;
        for(var entry:batches.entrySet()){
            int qty=entry.getValue();
            titles.add("×"+qty+"  "+entry.getKey());
            for(var row:book.entries.get(entry.getKey()).rows()){
                if(row.amount()<=0)continue;
                int amount=row.amount()*qty;
                if(row.label().equals("Gems"))fee+=amount;
                else required.merge(row.target(),amount,Integer::sum);
            }
        }
    }
    int need(String name){return required.getOrDefault(name,0);}
    int fee(){return fee;}
    int progress(Map<String,Integer> counts){
        int total=0,collected=0;
        for(var e:required.entrySet()){
            total+=e.getValue();
            collected+=Math.min(e.getValue(),counts.getOrDefault(e.getKey(),0));
        }
        return total==0?0:(int)(100L*collected/total);
    }
    void clearCounts(){have.clear();materials=List.of();lastTick=-1;percent=0;}
    private void sample(Minecraft mc,int tick){
        if(lastTick>=0&&tick>=lastTick&&tick-lastTick<10)return;
        lastTick=tick;
        have.clear();
        var bag=mc.player.getInventory();
        for(int i=0;i<bag.getContainerSize();i++){
            var stack=bag.getItem(i);
            if(stack.isEmpty())continue;
            String name=book.byTitle.get(Codex.lower(Resale.name(stack.getHoverName().getString(128))));
            if(name!=null&&required.containsKey(name))have.merge(name,stack.getCount(),Integer::sum);
        }
        percent=progress(have);
        var lines=new ArrayList<Line>();
        required.forEach((name,n)->{
            int count=have.getOrDefault(name,0);
            lines.add(new Line(name,count+" / "+n,count>=n));
        });
        // Keep shortages together, preserving pin order inside either group.
        lines.sort(Comparator.comparing(Line::ready));
        materials=lines;
    }
    // The server draws its Exiles badge over the first 40 GUI pixels at the right.
    static int defaultTop(int screenHeight,int panelHeight,boolean stats){
        return stats&&screenHeight>=200+panelHeight+48?200:46;
    }
    void draw(GuiGraphicsExtractor g,Wayfinder wf,boolean preview){
        if(!preview&&titles.isEmpty())return;
        var mc=Minecraft.getInstance();
        boolean demo=titles.isEmpty();
        if(!demo)sample(mc,wf.age);
        var lines=demo?List.of(new Line("Ingredients","2 / 4",false)):materials;
        int done=demo?50:percent;
        int w=g.guiWidth(),h=g.guiHeight(),width=Math.min(w-8,177);
        int overhead=36+(fee>0?13:0);
        int rows=Math.min(lines.size(),Math.max(1,(Math.min(h/2,101)-overhead)/12));
        int pages=Math.max(1,(lines.size()+rows-1)/Math.max(1,rows));
        int page=(int)(wf.second/6%pages);
        int height=overhead+rows*12;
        var box=wf.layout.craft;
        int inset=wf.dest!=null&&wf.prefs.on("mini")?Math.min(98,Math.min(w/4,h/3))+7:0;
        boolean stats=wf.prefs.on("statsEnabled")&&(preview||wf.prefs.on("statsHud"));
        int top=defaultTop(h,height,stats);
        if(stats&&top<200&&top+height>Math.min(112,h-154)&&w>=2*width+18)inset=width+6;
        box.layout(w,h,width,height,w-width-6-inset,top);
        int x=box.x,y=box.y,end=x+width-6;
        var f=mc.font;
        int ink=done==100?MINT:GOLD;
        g.fill(x,y,x+width,y+height,wf.layout.back(BG));
        g.fill(x,y,x+2,y+height,ink);
        String heading=demo?"Crafting":titles.size()==1?titles.getFirst():"Crafting  /  "+titles.size()+" pins";
        String result=done==100?"Collected":done+"%";
        g.text(f,f.plainSubstrByWidth(heading,width-f.width(result)-17),x+7,y+5,ink);
        g.text(f,result,end-f.width(result),y+5,ink);
        g.fill(x+7,y+17,end,y+20,RAISED);
        g.fill(x+7,y+17,x+7+(width-13)*done/100,y+20,ink);
        String sub=titles.size()>1?titles.get((int)(wf.second/4%titles.size())):"Materials";
        String index=pages>1?(page+1)+"/"+pages:"";
        g.text(f,f.plainSubstrByWidth(sub,width-f.width(index)-17),x+7,y+23,FAINT);
        g.text(f,index,end-f.width(index),y+23,FAINT);
        int at=y+35;
        for(int i=page*rows;i<Math.min(lines.size(),(page+1)*rows);i++){
            var row=lines.get(i);
            int right=end-f.width(row.counts);
            g.text(f,f.plainSubstrByWidth(row.name,right-x-11),x+7,at,row.ready?MINT:TEXT);
            g.text(f,row.counts,right,at,row.ready?MINT:GOLD);
            at+=12;
        }
        if(fee>0)g.text(f,"Fee  "+Book.fmt(fee)+" gems",x+7,at,GOLD);
    }
}
