package wayfinder;

import java.util.*;
import java.nio.file.*;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.input.KeyEvent;
import static com.mojang.blaze3d.platform.InputConstants.*;
import static wayfinder.Verify.check;

final class CodexTest {
    static void run() throws Exception {
        var dir=Files.createTempDirectory("popup-");
        try{
            var prefs=new Prefs(dir);
            var pos=new PanelPosition(prefs,"codex");
            pos.layout(800,480,220,190,290,145);
            pos.start(300,151);pos.move(107,100);
            check(pos.x==97&&pos.y==94&&pos.contains(100,100),"pointer anchor");
            pos.drop(prefs,-200,900);
            var saved=new PanelPosition(new Prefs(dir),"codex");
            saved.layout(480,270,200,170,140,50);
            check(saved.x==3&&saved.y==97,"drag limits survive resize");
            saved.reset(prefs);saved.layout(480,270,200,170,140,50);
            check(saved.x==140&&saved.y==50&&!saved.custom(),"reset placement");
        }finally{
            Files.deleteIfExists(dir.resolve("settings.properties"));
            Files.deleteIfExists(dir.resolve("timers.tsv"));
            Files.deleteIfExists(dir);
        }
        check(Menu.NAV.length==Menu.GROUPS.length&&Menu.ORDER.length==5&&Menu.ORDER.length==Menu.GROUPS.length,"aligned menu icons");
        check(!Arrays.asList(Menu.GROUPS).contains("Codex")&&Arrays.stream(Menu.ORDER).noneMatch(i->i==10),"no Codex navigation tab");
        check(CodexView.widthStep(new KeyEvent(KEY_RIGHT,KEYCODE_RIGHT,0,false))==1,"widen with right");
        check(CodexView.widthStep(new KeyEvent(KEY_NUMPAD4,0,0,false))==-1,"narrow with keypad");
        check(CodexView.widthStep(new KeyEvent(KEY_NUMPAD6,0,0,false))==1,"widen with keypad");
        check(CodexView.widthStep(new KeyEvent(KEY_A,KEYCODE_A,0,false))==0,"ignore unrelated key");
        for(int button:new int[]{MOUSE_BUTTON_LEFT,MOUSE_BUTTON_RIGHT,MOUSE_BUTTON_MIDDLE}){
            var event=new MouseButtonEvent(10,10,new MouseButtonInfo(button,0));
            check(CodexView.bookmarkClick(event)==(button==MOUSE_BUTTON_RIGHT),"right click only");
        }
        for(int w:new int[]{386,480,578,640,960,1280,1920}){
            for(int h:new int[]{228,270,360,684,1080}){
                for(boolean shifted:new boolean[]{true,false}){
                    if(shifted&&w<578)continue;
                    var dock=CodexView.inventoryDock(w,h,shifted,CodexView.AUTO);
                    int oldWidth=0;
                    for(int columns=5;columns<=24;columns++){
                        var manual=CodexView.inventoryDock(w,h,shifted,columns);
                        check(manual.width()>=oldWidth&&manual.width()<=10+19*columns,"width steps");
                        check(manual.height()==dock.height()&&manual.top()==dock.top(),"unchanged height");
                        check(w-manual.width()>w/2+(shifted?165:90),"manual width clears slots");
                        int expected=(shifted&&w==1280)?Math.min(columns,23):columns;
                        if(w>=1280)check(CodexView.inventoryGrid(manual,1,true).cols()==expected,"requested columns with recipe book clearance");
                        oldWidth=manual.width();
                    }
                    check(dock.width()<=186&&dock.width()>=97,"narrow column");
                    check(dock.top()==2&&dock.top()+dock.height()==h-2,"full height");
                    for(int filters:new int[]{1,2})for(boolean items:new boolean[]{true,false}){
                        var grid=CodexView.inventoryGrid(dock,filters,items);
                        check(grid.top()-19==dock.top()+57+15*(filters-1),"pager clears filters");
                        check(grid.bottom()==h-26,"search anchored below grid");
                        check((grid.bottom()-grid.top())/grid.lines()>=(items?19:42),"no overlapping rows");
                        check((dock.width()-10)/grid.cols()>=(items?19:56),"tile width");
                        if(w==1280&&h==684&&items&&filters==1)
                            check(grid.cols()==9&&grid.lines()==30,"full-height 270 item grid");
                    }
                    check(w-dock.width()>w/2+(shifted?165:90),"inventory clear");
                    check(!dock.contains(w,w-2,1)&&!dock.contains(w,w/2,h/2),"no click interception outside");
                    check(dock.contains(w,w-2,h/2),"dock hover");
                }
            }
        }
        var c=new Codex();
        for(int i=0;i<3;i++)check(c.filter(i,0,"",null).size()==new int[]{1239,29,117}[i],"section "+i);
        for(var e:c.entries.values()){
            check(!e.name().contains("|")&&!e.name().isBlank(),"bookmark key");
            check(e.icon()>=0?e.icon()<(e.tab()==0?1036:206):e.vanilla().matches("[a-z0-9_]+"),"art "+e.name());
            for(var row:e.rows()){
                if(row.target().startsWith("@"))check(Integer.parseInt(row.target().substring(1))<e.spots().size(),"spot");
                else check(row.target().isEmpty()||c.entries.containsKey(row.target()),"link "+row.target());
            }
        }
        var sawyer=c.entries.get("Sawyer");
        check(sawyer.rows().size()==292&&c.filter(1,1,"Chest",null).contains(sawyer),"Sawyer");
        var chest=c.entries.get("Chest");
        check(chest.spots().getFirst().place("Chest").p().equals(new Atlas.Point(50,118,200)),"Sawyer coordinates");
        check(chest.rows().stream().map(Codex.Row::cost).toList().equals(List.of("Shop stock","20,000 gems","1","2","48 h")),"Furnisher prices");
        check(c.filter(2,0,"Lynx Pelt",null).contains(c.entries.get("Lynx")),"mob search");
        check(c.details(c.entries.get("Lynx Pelt"),true,"").stream().anyMatch(r->r.target().equals("Lynx Claws")),"reverse recipe");
        check(c.filter(0,0,"Warden Card",null).size()==4,"card variants");
        check(c.entries.get("Jasper").rows().stream().filter(r->r.label().equals("Pet Kibble")).count()==2,"bundle sizes");
        check(c.filter(0,0,"",Set.of("Chest")).equals(List.of(chest)),"saved only");
        Path path=Files.createTempDirectory("wf-codex-");
        try{
            var p=new Prefs(path);
            check(Codex.enabled(p)&&Codex.initialTab(p,2)==2&&Codex.background(p)==0x99091420,"inventory defaults");
            check(Codex.Option.ALL.length==2*Codex.Option.PER_GROUP,"all settings visible");
            for(var opt:Codex.Option.ALL){
                for(int i=0;i<opt.choices.length;i++){
                    check(opt.index(p)==i,"setting cycle "+opt);
                    opt.next(p);
                }
                check(opt.index(p)==0,"setting wraps "+opt);
            }
            Codex.Option.START.next(p);
            Codex.Option.BACKGROUND.next(p);
            check(Codex.initialTab(p,2)==0&&Codex.background(p)==0xcc091420,"custom display");
            var pair=List.of(sawyer,chest);
            check(Codex.sorted(pair,1,Set.of()).getFirst()==chest,"alphabetical");
            check(Codex.sorted(pair,2,Set.of()).getFirst()==sawyer,"reverse");
            check(Codex.sorted(pair,3,Set.of("Chest")).getFirst()==chest&&pair.getFirst()==sawyer,"saved first");
            check(p.num("codexColumns",CodexView.AUTO,24)==CodexView.AUTO,"automatic on first launch");
            p.set("codexColumns",13);
            check(new Prefs(path).num("codexColumns",CodexView.AUTO,24)==13,"saved width");
            check(c.saved(p).isEmpty(),"no example pins");
            p.set("codexPins","Chest|Sawyer|Lynx|obsolete");
            p.toggle(Codex.ENABLED);
            Prefs off=new Prefs(path);
            check(!Codex.enabled(off)&&Codex.initialTab(off,2)==0&&off.num("codexColumns",1,24)==13,"disable preserves settings");
            check(c.saved(off).contains("Sawyer"),"disable preserves pins");
            off.toggle(Codex.ENABLED);
            check(Codex.enabled(new Prefs(path)),"enable again");
            check(new ArrayList<>(c.saved(new Prefs(path))).equals(List.of("Chest","Sawyer","Lynx")),"bookmark reload");
        }finally{
            Files.deleteIfExists(path.resolve("settings.properties"));Files.deleteIfExists(path.resolve("timers.tsv"));Files.deleteIfExists(path);
        }
        System.out.println("Codex passed: 1,385 entries, item links, 292 Furnisher rows, uses, variants, pins.");
    }
}
