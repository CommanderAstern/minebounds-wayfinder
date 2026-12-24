package wayfinder;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import java.util.List;
import wayfinder.Atlas.*;

record Chart(int left,int top,int w,int h,double cx,double cz,double zoom) {
    static final Identifier MAP=Identifier.fromNamespaceAndPath("mb_wayfinder","textures/world.png");
    static final int GREEN=0xff70f3c7,GOLD=0xffffca77,INK=0xff0a1521;
    int x(double u){return left+w/2+(int)Math.round((u-cx)*zoom);}
    int y(double v){return top+h/2+(int)Math.round((v-cz)*zoom);}
    boolean inside(double x,double y){return x>=left&&y>=top&&x<left+w&&y<top+h;}
    Place hit(double mx,double my,List<Place> pins,Wayfinder wf){
        Place best=null;double d=7;
        for(Place p:pins){
            if(wf.hidden(p))continue;
            double r=Math.hypot(mx-x(p.p().x()),my-y(p.p().z()));
            if(r<d){best=p;d=r;}
        }
        return best;
    }
    static Chart draw(GuiGraphicsExtractor g,Wayfinder wf,int l,int t,int w,int h,double cx,double cz,double zoom,Place focus,List<Place> pins,boolean mini){
        Chart c=new Chart(l,t,w,h,cx,cz,zoom);
        c.paint(g,wf,focus,pins,mini,null);return c;
    }
    void paint(GuiGraphicsExtractor g,Wayfinder wf,Place focus,List<Place> pins,boolean mini,Routes.Preview plan){
        g.enableScissor(left,top,left+w,top+h);
        g.fill(left,top,left+w,top+h,0xff122130);
        int x0=x(Ground.X),x1=x(Ground.X+Ground.W*2),z0=y(Ground.Z),z1=y(Ground.Z+Ground.H*2);
        g.blit(MAP,x0,z0,x1,z1,0f,1f,0f,1f);
        g.fill(left,top,left+w,top+h,0x420b1321);
        if(!mini&&wf.prefs.on("coverage")&&zoom>.28){
            int tx=(int)Math.floor(cx/16)+114,tz=(int)Math.floor(cz/16)+71;
            int dx=Math.min(23,(int)(w/32/zoom)+2),dz=Math.min(17,(int)(h/32/zoom)+2);
            for(int j=Math.max(0,tz-dz);j<=Math.min(Survey.ROWS-1,tz+dz);j++)
            for(int i=Math.max(0,tx-dx);i<=Math.min(Survey.COLS-1,tx+dx);i++){
                if(!wf.survey.tiles.containsKey(j*Survey.COLS+i))continue;
                int a=i*16+Ground.X,b=j*16+Ground.Z;
                g.fill(x(a),y(b),x(a+16)-1,y(b+16)-1,0x4762fcd6);
            }
        }
        var mc=Minecraft.getInstance();
        var here=Wayfinder.here(mc);
        if(plan!=null){
            int jump=Math.max(1,(int)Math.ceil(plan.path().size()/300.0));
            for(int n=0;n<plan.path().size();n+=jump){
                Point p=plan.path().get(n);
                int a=x(p.x()),b=y(p.z());
                if(inside(a,b)){g.fill(a-1,b-1,a+2,b+2,0xbc0a1521);g.fill(a,b,a+2,b+2,plan.rough()?0xffeeb2ff:GOLD);}
            }
            Point previous=null;
            for(Place stop:plan.stops()){
                Point p=stop.p();
                int a=x(p.x()),b=y(p.z());
                if(previous!=null){
                    int u=x(previous.x()),v=y(previous.z());
                    int dots=Math.min(65,(int)Math.hypot(u-a,v-b)/4);
                    for(int j=1;j<dots;j++){
                        int px=a+(u-a)*j/dots,py=b+(v-b)*j/dots;
                        g.fill(px-1,py-1,px+1,py+1,0xff95d9ff);
                    }
                }
                g.fill(a-3,b-3,a+4,b+4,INK);g.fill(a-2,b-2,a+3,b+3,0xff95d9ff);
                previous=p;
            }
        }else if(wf.dest!=null){
            int next=wf.cursor,step=Math.max(1,(int)(1.6/zoom)),budget=mini?70:320;
            int end=Math.min(wf.global.size(),next+(mini?100:Math.max(400,step*budget)));
            for(int i=next;i<end&&budget>0;i+=step){
                Point p=wf.global.get(i);
                int a=x(p.x()),b=y(p.z());if(!inside(a,b))continue;
                g.fill(a-1,b-1,a+2,b+2,0xdd122232);g.fill(a,b,a+2,b+2,wf.roughRoute?0xffedabff:GOLD);budget--;
            }
            for(var v:wf.path){
                int a=x(v.x()+.5),b=y(v.z()+.5);if(inside(a,b))g.fill(a-1,b-1,a+2,b+2,GREEN);
            }
        }
        for(Place place:mini?wf.skulls:pins){
            if(place==focus||wf.hidden(place)||(mini&&!wf.prefs.on("nearby")))continue;
            int a=x(place.p().x()),b=y(place.p().z());if(!inside(a,b))continue;
            g.fill(a-2,b-2,a+3,b+3,INK);
            g.fill(a-1,b-1,a+2,b+2,place.type().equals("Unverified")?0xffc4abff:GOLD);
        }
        if(plan!=null){
            int a=x(plan.from().x()),b=y(plan.from().z());
            g.fill(a-5,b-5,a+6,b+6,INK);g.fill(a-4,b-4,a+5,b+5,GREEN);g.fill(a-2,b-2,a+3,b+3,INK);
        }
        if(focus!=null){
            int a=x(focus.p().x()),b=y(focus.p().z());
            if(mini){
                double scale=Math.max(1,Math.max(Math.abs(a-left-w/2.)/(w*.5-6),Math.abs(b-top-h/2.)/(h*.5-6)));
                a=left+w/2+(int)((a-left-w/2.)/scale);b=top+h/2+(int)((b-top-h/2.)/scale);
            }
            int col=wf.hidden(focus)?0xff98a2b3:GOLD;
            g.fill(a-5,b-5,a+6,b+6,INK);g.fill(a-4,b-4,a+5,b+5,col);g.fill(a-2,b-2,a+3,b+3,INK);
            if(!mini&&inside(a,b)&&h>=75){
                String label=mc.font.plainSubstrByWidth(focus.name(),w-30);
                int width=mc.font.width(label),u=Math.clamp(a-width/2,left+4,left+w-width-4),v=b-top<40?Math.max(top+22,b+9):b-18;
                if(v<top+39&&u<left+22)u=left+22;
                g.fill(u-3,v-2,u+width+3,v+10,0xee0a1521);g.text(mc.font,label,u,v,col);
            }
        }
        int a=x(here.x()),b=y(here.z());
        double yaw=Math.toRadians(mc.player.getYRot());
        for(int i=4;i<=8;i++){
            int u=a-(int)Math.round(i*Math.sin(yaw)),v=b+(int)Math.round(i*Math.cos(yaw));
            g.fill(u-1,v-1,u+1,v+1,0xffffffff);
        }
        g.fill(a-4,b-4,a+5,b+5,INK);g.fill(a-3,b-3,a+4,b+4,GREEN);g.fill(a-1,b-1,a+2,b+2,INK);
        g.disableScissor();
    }
}
