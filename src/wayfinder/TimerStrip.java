package wayfinder;

import java.util.List;
import java.util.function.ToIntFunction;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Font;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import static wayfinder.Theme.palette;

/** A centered strip, with equal-width cells so ticking digits never move the separators. */
final class TimerStrip {
    interface Clip {String head(String text,int width);}
    record Cell(String mine,String label,String time,boolean open,int timeWidth){}
    record Plan(Cell[] cells,int columns,int width,int pitch,boolean icons){
        int lines(){return (cells.length+columns-1)/columns;}
        int count(int row){
            int n=lines();
            return cells.length/n+(row<cells.length%n?1:0);
        }
        int after(){return 4+pitch*lines();}
    }
    private static String shortName(String name){
        return switch(name){
            case "Depths of Despair" -> "Depths";
            case "Lair of Anubis" -> "Anubis";
            case "Warden's Sanctum" -> "Sanctum";
            case "Lakeside Grotto" -> "Grotto";
            case "Oceanic Cavern" -> "Oceanic";
            case "Magma Chamber" -> "Magma";
            default -> name;
        };
    }
    private static String two(int value){return value<10?"0"+value:""+value;}
    record Countdown(String full,String compact){}
    static Countdown time(Prefs.Reading c){
        if(c.open()&&c.mine().duration()==0)return new Countdown("Started","Started");
        int s=c.seconds(),h=s/3600,m=s/60%60;
        String duration=h>0?h+"h "+two(m)+"m":two(m)+"m "+two(s%60)+"s";
        String full=(c.open()?"Open ":"In ")+duration;
        return new Countdown(full,c.open()?full:duration);
    }
    static int navigationTop(int height,int occupied){
        int preferred=Math.max(32,height-184);
        if(preferred>=occupied+3)return preferred;
        int below=occupied+3;
        return below+26<=height/2-10?below:height/2+14;
    }
    static int room(int w,int h,boolean mini){
        int side=mini?Math.min(98,Math.min(w/4,h/3))+12:Math.min(112,w/12);
        return Math.max(1,w-side*2);
    }
    // Measure each label style once, even if the strip needs multiple rows.
    static Plan plan(List<Prefs.Reading> readings,int limit,int room,int height,boolean echo,boolean warning,
                     ToIntFunction<String> measure,Clip clip){
        int n=Math.min(limit,readings.size());
        if(n==0)return new Plan(new Cell[0],1,0,0,false);
        int available=height/2-12-4-(echo?EchoMine.HEIGHT+3:0)-(warning?15:0);
        int full=0,compact=0,brief=0;
        int reserve=measure.applyAsInt("In 59m 59s"),small=measure.applyAsInt("59m 59s");
        Countdown[] values=new Countdown[n];
        for(int i=0;i<n;i++){
            var r=readings.get(i);
            String name=r.mine().name();
            values[i]=time(r);
            int label=measure.applyAsInt(name),digits=measure.applyAsInt(values[i].compact());
            int wide=r.open()?digits:measure.applyAsInt(values[i].full());
            full=Math.max(full,label+Math.max(reserve,wide));
            compact=Math.max(compact,label+Math.max(small,digits));
            brief=Math.max(brief,measure.applyAsInt(shortName(name))+Math.max(small,digits));
        }
        // Fall back to clipped labels on exceptionally narrow windows.
        int rows=Math.max(1,Math.min(n,available/13));
        int cols=(n+rows-1)/rows,width=Math.max(1,room/cols),pitch=13;
        boolean icons=false,shortLabels=true,fullTime=false;
        choose:for(int lines=1;lines<=n;lines++){
            int count=(n+lines-1)/lines,step=Math.min(22,available/lines);
            if(step<14)break;
            for(int mode=0;mode<5;mode++){
                boolean art=(mode<=1||mode==3)&&step>=20;
                int size=(mode==0?full:mode<3?compact:brief)+(art?38:18);
                if(size*count>room)continue;
                cols=count;width=size;pitch=step;
                icons=art;shortLabels=mode>=3;fullTime=mode==0;
                break choose;
            }
        }
        // Cache exactly what will be drawn until the readings or the available space change.
        int space=width-7-6-(icons?19:0);
        Cell[] cells=new Cell[n];
        for(int i=0;i<n;i++){
            var r=readings.get(i);
            String mine=r.mine().name(),value=fullTime?values[i].full():values[i].compact();
            String text=clip.head(value,Math.max(1,space-9));
            int digits=measure.applyAsInt(text);
            String label=clip.head(shortLabels?shortName(mine):mine,Math.max(1,space-digits-4));
            cells[i]=new Cell(mine,label,text,r.open(),digits);
        }
        return new Plan(cells,cols,width,pitch,icons);
    }
    private static final class Art {
        static final ItemStack DEPTHS=Items.DEEPSLATE_DIAMOND_ORE.getDefaultInstance(),
            ANUBIS=Items.CHISELED_SANDSTONE.getDefaultInstance(),SANCTUM=Items.SCULK_CATALYST.getDefaultInstance(),
            GROTTO=Items.AMETHYST_CLUSTER.getDefaultInstance(),OCEAN=Items.SEA_LANTERN.getDefaultInstance(),
            MAGMA=Items.MAGMA_BLOCK.getDefaultInstance(),OTHER=Items.CLOCK.getDefaultInstance();
    }
    static ItemStack icon(String mine){
        return switch(mine){
            case "Depths of Despair" -> Art.DEPTHS;
            case "Lair of Anubis" -> Art.ANUBIS;
            case "Warden's Sanctum" -> Art.SANCTUM;
            case "Lakeside Grotto" -> Art.GROTTO;
            case "Oceanic Cavern" -> Art.OCEAN;
            case "Magma Chamber" -> Art.MAGMA;
            default -> Art.OTHER;
        };
    }
    private List<Prefs.Reading> source;
    private int lastRoom,lastHeight,lastLimit;
    private boolean lastEcho,lastWarning;
    private Plan layout;
    int draw(GuiGraphicsExtractor g,Font font,Wayfinder wf,boolean echo,boolean warning){
        int w=g.guiWidth(),h=g.guiHeight(),limit=wf.prefs.timerCount();
        int room=room(w,h,wf.dest!=null&&wf.prefs.on("mini"));
        if(source!=wf.clocks||room!=lastRoom||h!=lastHeight||limit!=lastLimit||lastEcho!=echo||lastWarning!=warning){
            source=wf.clocks;lastRoom=room;lastHeight=h;lastLimit=limit;lastEcho=echo;lastWarning=warning;
            layout=plan(source,limit,room,h,echo,warning,font::width,font::plainSubstrByWidth);
        }
        int index=0;
        for(int row=0;row<layout.lines();row++){
            int count=layout.count(row),total=count*layout.width(),x=(w-total)/2,y=4+row*layout.pitch();
            int high=layout.pitch()-1,mid=y+high/2;
            Obsidian.hud(g,x,y,total,high,wf.layout.back(palette.bg),0);
            for(int j=0;j<count;j++,x+=layout.width()){
                var cell=layout.cells()[index++];
                int tone=cell.open()?palette.accent:palette.gold;
                if(j>0)g.fill(x,y+3,x+1,y+high-3,wf.layout.back(palette.muted));
                int left=x+7,right=x+layout.width()-6;
                if(layout.icons()){g.item(icon(cell.mine()),left,mid-8);left+=19;}
                g.text(font,cell.label(),left,mid-4,palette.text);
                g.text(font,cell.time(),right-cell.timeWidth(),mid-4,tone);
                if(cell.open())g.fill(x+6,y+high-2,right,y+high-1,tone);
            }
        }
        return layout.after();
    }
}
