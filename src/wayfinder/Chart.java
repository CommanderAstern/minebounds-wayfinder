package wayfinder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import java.util.List;
import wayfinder.Atlas.*;

record Chart(int left,int top,int w,int h,double cx,double cz,double zoom,Relief view) {
    static Identifier texture(String name){return Identifier.fromNamespaceAndPath("mb_wayfinder","textures/"+name+".png");}
    static final Identifier MAP=texture("world"),RIDGE=texture("ridge"),REGION=texture("region"),
        TOWN=texture("wardenfall"),SYMBOLS=texture("symbols");
    static final int GREEN=0xff70f3c7,GOLD=0xffffca77,INK=0xff0a1521;
    int x(double u){return left+w/2+(int)Math.round((u-cx)*zoom);}
    int y(double v){return top+h/2+(int)Math.round((v-cz)*zoom);}
    int px(Point p){return x(view.u(p));}
    int py(Point p){return y(view.v(p));}
    boolean inside(double x,double y){return x>=left&&y>=top&&x<left+w&&y<top+h;}
    Place hit(double mx,double my,List<Place> pins,Wayfinder wf){
        Place best=null;double d=7;
        for(Place p:pins){
            if(wf.hidden(p))continue;
            double r=Math.hypot(mx-px(p.p()),my-py(p.p()));
            if(r<d){best=p;d=r;}
        }
        return best;
    }
    static void icon(GuiGraphicsExtractor g,int i,int a,int b,int size){
        float u=(i%8)*.125f,v=(i/8)*.25f;
        int l=a-size/2,t=b-size/2;
        g.blit(SYMBOLS,l,t,l+size,t+size,u,u+.125f,v,v+.25f);
    }
    static void mini(GuiGraphicsExtractor g,Wayfinder wf,int l,int t,int size,Point here,Place target){
        var v=Relief.view(wf.prefs.on("relief"));
        new Chart(l,t,size,size,v.u(here),v.v(here),size/94.,v).paint(g,wf,target,List.of(),true,null);
    }
    void layer(GuiGraphicsExtractor g,Identifier img,int a,int b,int width,int height){
        // Only submit visible UVs. This also keeps zoomed maps inside short vertex ranges.
        int l=x(a),t=y(b),r=x(a+width),d=y(b+height);
        int u=Math.max(l,left),v=Math.max(t,top),end=Math.min(r,left+w),bottom=Math.min(d,top+h);
        if(u>=end||v>=bottom)return;
        g.blit(img,u,v,end,bottom,(u-l)/(float)(r-l),(end-l)/(float)(r-l),(v-t)/(float)(d-t),(bottom-t)/(float)(d-t));
    }
    void background(GuiGraphicsExtractor g){
        g.fill(left,top,left+w,top+h,0xff101f30);
        if(!view.tilted()){
            layer(g,MAP,Ground.X,Ground.Z,Ground.W*2,Ground.H*2);return;
        }
        boolean town=zoom>=1.32&&x(Relief.DX)<=left&&x(Relief.DX+Relief.DW)>=left+w&&
            y(Relief.DY)<=top&&y(Relief.DY+Relief.DH)>=top+h;
        if(!town)layer(g,zoom<.38?REGION:RIDGE,Relief.X,Relief.Y,Relief.W,Relief.H);
        if(zoom>=1.32)layer(g,TOWN,Relief.DX,Relief.DY,Relief.DW,Relief.DH);
    }
    void coverage(GuiGraphicsExtractor g,Wayfinder wf){
        double ax=view.tilted()?.8*cx+cz:cx,az=view.tilted()?-.6*cx+cz*4/3:cz;
        int tx=(int)Math.floor(ax/16)+114,tz=(int)Math.floor(az/16)+71;
        int span=Math.min(42,(int)((w+h)/22/zoom)+13);
        for(int j=Math.max(0,tz-span);j<=Math.min(Survey.ROWS-1,tz+span);j++)
        for(int i=Math.max(0,tx-span);i<=Math.min(Survey.COLS-1,tx+span);i++){
            int a=i*16+Ground.X,b=j*16+Ground.Z;
            int u=x(view.u(a+8,b+8)),v=y(view.v(a+8,b+8));
            if(!inside(u,v)||!wf.survey.tiles.containsKey(j*Survey.COLS+i))continue;
            if(view.tilted()){
                int d=Math.clamp((int)(zoom*2),1,5);
                g.fill(u-d,v-d,u+d,v+d,0xaa64fcd6);
            }else g.fill(x(a),y(b),x(a+16)-1,y(b+16)-1,0x4762fcd6);
        }
    }
    private static final ThreadLocal<float[]> LINES=ThreadLocal.withInitial(()->new float[4*256]);
    void segment(GuiGraphicsExtractor g,float a,float b,float u,float v,float width,int color){
        float radians=(float)Math.atan2(v-b,u-a),length=(float)Math.hypot(u-a,v-b);
        if(length<.05f)return;
        var m=g.pose();
        m.pushMatrix();
        m.translate(a,b).rotate(radians).scale((length+width*.62f)/64,width/8).translate(-width*18/(length+width*.62f),0);
        g.fill(0,-4,64,4,color);
        m.popMatrix();
    }
    void trail(GuiGraphicsExtractor g,List<Point> points,int first,int color,boolean mini,boolean motion){
        if(points.size()<=first)return;
        int limit=mini?54:256,end=mini?Math.min(points.size(),first+125):points.size();
        int step=Math.max(1,(end-first)/800);
        float[] path=LINES.get();
        int n=0;
        float ax=px(points.get(first)),ay=py(points.get(first));
        for(int i=first+step;i<end+step&&n<limit*4;i+=step){
            int j=Math.min(end-1,i);
            Point p=points.get(j);
            float bx=px(p),by=py(p);
            if(j>first+1&&j<end-2){
                Point before=points.get(j-2),after=points.get(j+2);
                bx=(2*bx+px(before)+px(after))/4;by=(2*by+py(before)+py(after))/4;
            }
            if(Math.hypot(bx-ax,by-ay)<(mini?2.4:Math.max(3.1,(w+h)*.0045))&&j<end-1)continue;
            if((inside(bx,by)||inside(ax,ay))&&Math.hypot(bx-ax,by-ay)<Math.max(65,zoom*48)){
                path[n++]=ax;path[n++]=ay;path[n++]=bx;path[n++]=by;
            }
            ax=bx;ay=by;
            if(j==end-1)break;
        }
        for(int pass=0;pass<2;pass++){
            float width=pass==0?(mini?3.2f:4.4f):(mini?1.55f:2.45f);
            for(int i=0;i<n;i+=4)segment(g,path[i],path[i+1],path[i+2],path[i+3],width,pass==0?0xd70e1426:color);
        }
        if(!mini)for(int i=2+(motion?Math.floorMod(System.nanoTime()/175000000L,6)*4:0);i<n;i+=24){
            int a=Math.round(path[i]),b=Math.round(path[i+1]);g.fill(a-1,b-1,a+1,b+1,0xfffef7ff);
        }
    }

    void flight(GuiGraphicsExtractor g,List<Place> stops){
        Point previous=null;
        for(Place stop:stops){
            Point p=stop.p();
            int a=px(p),b=py(p);
            if(previous!=null){
                int u=px(previous),v=py(previous);
                int dots=Math.min(90,(int)Math.hypot(u-a,v-b)/4);
                for(int j=1;j<dots;j++){
                    double f=j/(double)dots;
                    int tx=a+(int)((u-a)*f),ty=b+(int)((v-b)*f-Math.min(h*.05,12)*4*f*(1-f));
                    g.fill(tx-2,ty-2,tx+2,ty+2,0xa10b1829);g.fill(tx-1,ty-1,tx+1,ty+1,0xffb0eeff);
                }
            }
            icon(g,28,a,b,11);previous=p;
        }
    }
    int symbol(Place p){
        if(p.type().equals("Unverified"))return 22;
        return switch(p.layer()){
            case "skull"->26;case "mines","special"->29;
            case "mob"->30;case "flight"->28;case "safe"->24;
            case "hostile","boss"->25;default->21;
        };
    }
    void pin(GuiGraphicsExtractor g,Place p,int a,int b,boolean mini,boolean done){
        if(mini){
            double scale=Math.max(1,Math.max(Math.abs(a-left-w/2.)/(w*.5-7),Math.abs(b-top-h/2.)/(h*.5-8)));
            a=left+w/2+(int)((a-left-w/2.)/scale);b=top+h/2+(int)((b-top-h/2.)/scale);
        }else if(!inside(a,b))return;
        int size=mini?14:h>135?24:18;
        icon(g,done?18:16,a,b-size*10/32,size);
        if(mini||h<76)return;
        var font=Minecraft.getInstance().font;
        String label=font.plainSubstrByWidth(p.name(),Math.min(154,w-36));
        int width=font.width(label),u=Math.clamp(a-width/2,left+6,left+w-width-6);
        int v=b-top<54?b+9:b-size-11;
        v=Math.clamp(v,top+22,top+h-14);
        if(v<top+43&&u<left+27)u=left+27;
        g.fill(u-4,v-3,u+width+4,v+11,0xf10a1725);
        g.fill(u-4,v-3,u-2,v+11,done?0xff98a2b3:GOLD);
        g.text(font,label,u,v,done?0xff98a2b3:0xffffe3a0);
    }
    void compass(GuiGraphicsExtractor g,boolean mini){
        int size=mini?16:h<90?20:26,a=left+size/2+3,b=top+size/2+3;
        icon(g,view.tilted()?19:20,a,b,size);
        if(!mini&&h>96&&w>=191){
            int xx=view.tilted()?a+14:a+13;
            g.fill(xx-2,top+3,xx+8,top+15,0xdd102032);
            g.text(Minecraft.getInstance().font,"N",xx,top+5,0xfff9dc96);
        }
    }
    void paint(GuiGraphicsExtractor g,Wayfinder wf,Place focus,List<Place> pins,boolean mini,Routes.Preview plan){
        g.enableScissor(left,top,left+w,top+h);
        background(g);
        if(!mini)wf.survey.detail.draw(this,g);
        g.fill(left,top,left+w,top+h,mini?0x23091a2a:0x10091928);
        boolean motion=!mini&&wf.prefs.on("motion");
        if(motion&&view.tilted())Atmosphere.draw(g,this);
        if(!mini&&wf.prefs.on("coverage")&&zoom>.28)coverage(g,wf);
        var mc=Minecraft.getInstance();var here=Wayfinder.here(mc);
        if(plan!=null){
            trail(g,plan.path(),0,plan.rough()?0xffeda5ff:GOLD,false,motion);flight(g,plan.stops());
        }else if(wf.dest!=null){
            trail(g,wf.global,wf.cursor,wf.roughRoute?0xffeda5ff:GOLD,mini,motion);
            for(var p:wf.path){
                double u=p.x()+.5,v=p.z()+.5;int a=x(view.u(u,v)),b=y(view.v(u,v));
                if(inside(a,b))g.fill(a-1,b-1,a+2,b+2,GREEN);
            }
        }
        for(Place place:mini?wf.skulls:pins){
            if(place==focus||wf.hidden(place)||(mini&&!wf.prefs.on("nearby")))continue;
            int a=px(place.p()),b=py(place.p());if(!inside(a,b))continue;
            int glyph=symbol(place);
            boolean full=!mini&&(zoom>1.15||pins.size()<10||zoom>.38&&pins.size()<=40);
            icon(g,full?glyph:glyph==26||glyph==29?21:glyph==30?22:glyph,a,b,full?12:6);
        }
        if(plan!=null)icon(g,27,px(plan.from()),py(plan.from()),14);
        if(focus!=null)pin(g,focus,px(focus.p()),py(focus.p())+(motion?(int)Math.round(Math.sin(Atmosphere.time()*2.6)*1.5):0),mini,wf.hidden(focus));
        double angle=view.yaw(Math.toRadians(mc.player.getYRot()));
        icon(g,Math.floorMod((int)Math.round(angle*8/Math.PI),16),px(here),py(here),mini?14:19);
        for(int i=0;i<(mini?3:8);i++){
            int c=((mini?3:8)-i)*0x0a000000|0x081624;
            g.fill(left+i,top+i,left+w-i,top+i+1,c);
            g.fill(left+i,top+h-i-1,left+w-i,top+h-i,c);
            g.fill(left+i,top+i+1,left+i+1,top+h-i-1,c);
            g.fill(left+w-i-1,top+i+1,left+w-i,top+h-i-1,c);
        }
        compass(g,mini);
        g.disableScissor();
    }
}
