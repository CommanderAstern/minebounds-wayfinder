package wayfinder;
import java.io.*;
import java.util.*;
import java.util.zip.GZIPInputStream;
import net.minecraft.client.gui.GuiGraphicsExtractor;

final class Atmosphere {
    record Spark(int u,int v,int type,double phase){}
    static final List<Spark> sparkles=load();
    static List<Spark> load(){
        var list=new ArrayList<Spark>();var rng=new Random(776);
        try(var in=new DataInputStream(new GZIPInputStream(Atmosphere.class.getResourceAsStream("/wf-accents.gz")))){
            while(true)list.add(new Spark(in.readShort(),in.readShort(),in.readUnsignedByte(),rng.nextDouble()));
        }catch(EOFException end){Collections.shuffle(list,rng);return list;}
        catch(IOException e){return List.of();}
    }
    static double time(){return System.nanoTime()*1e-9;}
    static void draw(GuiGraphicsExtractor g,Chart c){
        double t=time();int shown=0;
        for(var p:sparkles){
            int x=c.x(p.u),y=c.y(p.v);
            if(!c.inside(x,y))continue;
            if(++shown>Math.clamp((long)c.w()*c.h()/1600,32,200))break;
            double f=t*(p.type==1?.46:.29)+p.phase;
            f-=Math.floor(f);
            if(f>.64)continue;
            int a=(int)(Math.sin(f*4.91)*170);
            if(p.type==1){
                x+=(int)(f*6);g.fill(x-1,y,x+2,y+1,a<<24|0xa2ffff);
            }else{
                if(p.type==2)y-=(int)(f*11);
                if(p.type==3){x+=(int)(Math.sin(t+p.phase*55)*2);y-=(int)(f*6);}
                int rgb=p.type==2?0xffb247:p.type==3?0xc1ff85:0xffdc82;
                g.fill(x-1,y-1,x+2,y+2,(a/4)<<24|rgb);
                g.fill(x,y,x+1,y+1,a<<24|rgb);
            }
        }
    }
}
