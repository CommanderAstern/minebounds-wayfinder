package wayfinder;
import static wayfinder.Theme.palette;

import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import wayfinder.Atlas.Point;

/** Passive, session-only Echo Shifted tracker. Never changes the navigation destination. */
final class EchoMine {
    static final int DURATION=240;
    static final String[] MODES={"In cave","Everywhere","Off"};
    // Keep existing saved position numbers stable.
    static final String[] HEIGHTS={"Above Turbo","Higher","Lower","Top center"};
    static final int TOP=4,WIDTH=164,HEIGHT=24;
    private static final int[] OFFSET={99,123,82};
    private static final Pattern ACTIVE=Pattern.compile("(?i)Echo\\h+([1-9]|1[0-6])\\h+is\\h+now\\h+active[.!]?");
    private static final Pattern SEALED=Pattern.compile("(?i)Echo\\h+([1-9]|1[0-6])\\h+is now sealed,? and");
    private int announced,observed,previous;
    private long started,previewUntil;
    void reset(){announced=observed=previous=0;started=previewUntil=0;}
    static long now(){return System.nanoTime()/1_000_000;}
    void preview(){previewUntil=now()+12000;}
    void message(String raw,long time){
        if(raw.length()>512||!raw.contains("Echo")&&!raw.contains("echo"))return;
        String s=raw.replaceAll("§.","").replace('\u00a0',' ').strip();
        if(s.contains("\n")&&!s.contains("Echo Mine has shifted!"))return;
        for(String part:s.split("\\R")){
            String line=part.strip();
            var m=ACTIVE.matcher(line);
            if(m.matches()){
                int id=Integer.parseInt(m.group(1));
                if(id!=announced||remaining(time)==0){
                    announced=id;started=time;
                    previous=observed=0;
                }
                previewUntil=0;
                return;
            }
            var sealed=SEALED.matcher(line);
            if(line.equals("Echo Mine has shifted!")||sealed.matches()&&
               Integer.parseInt(sealed.group(1))==target(time)){
                announced=observed=previous=0;
            }
        }
    }
    int remaining(long time){
        long elapsed=time-started;
        return announced==0||elapsed<0||elapsed>=DURATION*1000?0:DURATION-(int)(elapsed/1000);
    }
    int target(long time){return remaining(time)>0?announced:observed;}
    static String clock(int seconds){
        return seconds<=0?"--:--":seconds/60+":"+(seconds%60<10?"0":"")+seconds%60;
    }
    // Standing at the southern waystone looking north, #1 is far left.
    // The 37 x 37 sculk squares start at (-16,-240) and repeat every 70 blocks.
    static int x(int id){return 2+70*((id-1)%4);}
    static int z(int id){return -222+70*((id-1)/4);}
    static boolean cave(Point p){
        return p.y()>=-42&&p.y()<=44&&p.x()>=-32&&p.x()<=247&&p.z()>=-256&&p.z()<=80;
    }
    static boolean inside(Point p,int id){
        return cave(p)&&Math.abs(p.x()-x(id)-.5)<=18.5&&Math.abs(p.z()-z(id)-.5)<=18.5;
    }
    static double bearing(double dx,double dz,double yaw){
        return Math.atan2(-dx,dz)-Math.toRadians(yaw);
    }
    // The observed Echo Sculk model uses harp note 8 inside the otherwise
    // sculk-filled shafts. Treat it only as a hint when joining mid-round.
    private static boolean echoBlock(ClientLevel level,BlockPos.MutableBlockPos pos,int x,int y,int z){
        if(level.getChunkSource().getChunk(x>>4,z>>4,ChunkStatus.FULL,false)==null)return false;
        var state=level.getBlockState(pos.set(x,y,z));
        return state.is(Blocks.NOTE_BLOCK)&&state.getValue(NoteBlock.INSTRUMENT)==NoteBlockInstrument.HARP
            &&state.getValue(NoteBlock.NOTE)==8&&!state.getValue(NoteBlock.POWERED);
    }
    void sample(ClientLevel level,Point p,long time){
        if(remaining(time)>0||!cave(p)){previous=observed=0;return;}
        int match=0;
        var pos=new BlockPos.MutableBlockPos();
        for(int id=1;id<=16;id++){
            for(int i=-1;i<=1;i++){
                int a=x(id)+i*12,b=z(id)-i*12;
                if(!echoBlock(level,pos,a,-32,b)||!echoBlock(level,pos,a,-24,b))continue;
                if(match!=0){observe(0);return;}
                match=id;break;
            }
        }
        observe(match);
    }
    void observe(int id){observed=id==previous?id:0;previous=id;}
    static int position(Prefs prefs){return prefs.num("echoHeight",TOP,HEIGHTS.length);}
    int visiblePosition(Prefs prefs,Point p,long time){
        int mode=prefs.num("echoMode",1,3);
        if(previewUntil!=0&&time<previewUntil||mode==2||mode==1&&cave(p))return position(prefs);
        return 0;
    }
    static int timerLimit(int height,boolean warning){
        // Leave the crosshair clear even at the minimum Minecraft GUI height.
        return Math.max(0,(height/2-12-HEIGHT-3-4-(warning?15:0))/13);
    }
    static int panelY(int position,int height,int afterTimers){
        if(position==TOP)return afterTimers==4?4:afterTimers+3;
        return Math.max(height/2+12,height-OFFSET[position-1]);
    }
    void draw(GuiGraphicsExtractor g,Minecraft mc,Point p,long time,int position,int afterTimers,HudLayout layout){
        boolean demo=previewUntil!=0&&time<previewUntil;
        int id=demo?6:target(time),seconds=demo?60+(int)((previewUntil-time)/1000):remaining(time);
        boolean arrived=id>0&&inside(p,id)&&!demo;
        boolean fresh=!demo&&seconds>DURATION-5;
        int color=demo?palette.gold:seconds==0?palette.muted:seconds<=20?palette.gold:0xff79edff;
        int w=WIDTH,h=HEIGHT,l=(g.guiWidth()-w)/2;
        int t=panelY(position,g.guiHeight(),afterTimers);
        g.fill(l+2,t,l+w-2,t+h,layout.back(palette.color(0x0b1927,palette.bg)));
        g.fill(l,t+2,l+2,t+h-2,layout.back(palette.color(0x0b1927,palette.bg)));
        g.fill(l+w-2,t+2,l+w,t+h-2,layout.back(palette.color(0x0b1927,palette.bg)));
        if(fresh)g.fill(l+2,t,l+w-2,t+1,palette.accent);
        for(int i=0;i<16;i++){
            int a=l+5+i%4*4,b=t+4+i/4*4;
            int tint=id==i+1?color:inside(p,i+1)?palette.accent:palette.color(0xff385269,0x474747);
            g.fill(a,b,a+3,b+3,tint);
        }
        if(id==0){
            g.text(mc.font,"Echo  /  Waiting for shift",l+25,t+8,palette.muted);
            return;
        }
        double dx=x(id)+.5-p.x(),dz=z(id)+.5-p.z();
        if(!arrived){
            var pose=g.pose();
            pose.pushMatrix();
            pose.translate(l+34,t+11).rotate((float)bearing(dx,dz,mc.player.getYRot()));
            for(int i=0;i<=6;i++)g.fill(-i,-6+i,i+1,-4+i,color);
            g.fill(-2,0,3,7,color);
            pose.popMatrix();
        }else{
            g.fill(l+29,t+9,l+39,t+14,palette.accent);
            g.fill(l+32,t+6,l+36,t+17,palette.accent);
        }
        String label=(demo?"Demo ":seconds==0?"Est. ":"Echo ")+id;
        String distance=arrived?"Here":(int)Math.ceil(Math.hypot(dx,dz))+"m";
        g.text(mc.font,label,l+47,t+7,fresh?palette.accent:palette.text);
        g.centeredText(mc.font,distance,l+111,t+7,arrived?palette.accent:palette.text);
        g.text(mc.font,clock(seconds),l+133,t+7,color);
        g.fill(l+47,t+19,l+158,t+21,palette.color(0xff304759,0x414141));
        if(seconds>0)g.fill(l+47,t+19,l+47+(111*seconds+DURATION-1)/DURATION,t+21,color);
    }
}
