package wayfinder;
import static wayfinder.Theme.palette;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import java.util.List;
import wayfinder.Atlas.*;

record Chart(int left,int top,int w,int h,double cx,double cz,double zoom,Relief view,DetailMap detail,long now) {
    Chart(int l,int t,int w,int h,double cx,double cz,double zoom,Relief view,DetailMap detail){
        this(l,t,w,h,cx,cz,zoom,view,detail,System.nanoTime());
    }
    static double smooth(double a,double b,double value){
        double t=Math.clamp((value-a)/(b-a),0,1);return t*t*(3-2*t);
    }
    double detailStart(){return Math.max(.53,Math.max(w/(5.*DetailMap.MID),h/(4.*DetailMap.MID)));}
    static final double MAX_ZOOM=9;
    double closeStart(){return Math.max(3.15,Math.max(w/(5.*DetailMap.SIDE),h/(4.*DetailMap.SIDE)));}
    boolean close(){return zoom>=closeStart();}
    // A cached tile has already finished its time fade. Blend it again by
    // scale so reversing the zoom cannot switch an entire layer in one step.
    double closeWeight(){
        double start=closeStart();
        if(zoom<start)return 0;
        if(zoom>=MAX_ZOOM)return 1;
        return smooth(start,Math.min(start+.8,MAX_ZOOM),zoom);
    }
    double detailWeight(){double a=detailStart();return smooth(a,a+.8,zoom);}
    double projectedY(double x,double z){
        double base=view.v(x,z);
        if(detail==null||!view.tilted()||detail.base==null||detailWeight()<=0)return base;
        return detail.project(this,x,z,base);
    }
    float fx(Point p){return (float)(left+w/2+(view.u(p)-cx)*zoom);}
    float fy(Point p){return (float)(top+h/2+(projectedY(p.x(),p.z())-cz)*zoom);}
    static Identifier texture(String name){return Identifier.fromNamespaceAndPath("mb_wayfinder","textures/"+name+".png");}
    static final Identifier MAP=texture("world"),RIDGE=texture("ridge"),REGION=texture("region"),
        TOWN=texture("wardenfall"),SYMBOLS=texture("symbols");
    int x(double u){return left+w/2+(int)Math.round((u-cx)*zoom);}
    int y(double v){return top+h/2+(int)Math.round((v-cz)*zoom);}
    int px(Point p){return x(view.u(p));}
    int py(Point p){return y(projectedY(p.x(),p.z()));}
    boolean inside(double x,double y){return x>=left&&y>=top&&x<left+w&&y<top+h;}
    // Keep the tip at the projected camp coordinate. The portrait is raised
    // above the trail, so picking must also cover the face and its stem.
    static int mobRadius(double zoom,boolean selected){
        return selected?13:zoom>=3.15?11:zoom>=1.9?9:0;
    }
    static boolean onBadge(double dx,double dy,int radius){
        if(radius==0)return false;
        double x=Math.abs(dx),y=Math.abs(dy+radius+5);
        return x<=radius&&y<=radius&&x+y<=2*radius-3||dy>=-5&&dy<=1&&x<=2-dy;
    }
    Place hit(double mx,double my,List<Place> pins,Wayfinder wf){return hit(mx,my,pins,wf,null);}
    Place hit(double mx,double my,List<Place> pins,Wayfinder wf,Place focus){
        if(!inside(mx,my))return null;
        if(focus!=null&&Routes.mob(focus)&&!wf.hidden(focus)&&
            onBadge(mx-px(focus.p()),my-py(focus.p()),mobRadius(zoom,true)))return focus;
        Place best=null,badge=null;double d=7;
        boolean light=wf.prefs.on("lowPower");
        for(Place p:pins){
            int a=px(p.p());
            double dx=mx-a;
            int radius=!light&&Routes.mob(p)?mobRadius(zoom,false):0;
            if((Math.abs(dx)>=d&&Math.abs(dx)>radius)||wf.hidden(p))continue;
            int b=py(p.p());
            if(!inside(a,b))continue;
            double dy=my-b;
            if(onBadge(dx,dy,radius))badge=p;
            double r=Math.hypot(dx,dy);
            if(r<d){best=p;d=r;}
        }
        return best==null?badge:best;
    }
    private static void plate(GuiGraphicsExtractor g,int x,int y,int r,int color){
        g.fill(x-r,y-r+3,x+r,y+r-3,color);
        g.fill(x-r+2,y-r+1,x+r-2,y+r-1,color);
        g.fill(x-r+4,y-r,x+r-4,y+r,color);
    }
    private void mobPin(GuiGraphicsExtractor g,Wayfinder wf,Place p,int a,int b,boolean selected,boolean light){
        int r=mobRadius(zoom,selected),mid=b-r-5;
        int dark=0xff100e1a,accent=selected?palette.gold:palette.accent;
        g.fill(a-5,b-1,a+5,b+2,0x66070913);
        plate(g,a,mid+1,r+1,dark);
        plate(g,a,mid,r,accent);
        plate(g,a,mid,r-1,palette.bg);
        g.fill(a-5,b-6,a+5,b-3,dark);
        g.fill(a-3,b-3,a+3,b,dark);
        g.fill(a-4,b-6,a+4,b-4,accent);
        g.fill(a-3,b-4,a+3,b-3,accent);
        g.fill(a-2,b-3,a+2,b-1,accent);
        g.fill(a-1,b-1,a+1,b+1,accent);
        int pad=r-3;
        if(light||!wf.mobArt(g,p,a-pad,mid-pad,pad*2))icon(g,30,a,mid,2*pad);
    }
    // Inverse orthographic pick. Starting high selects the frontmost visible
    // surface where a cliff and the ground behind it share a screen pixel.
    Place terrainPin(double mx,double my){
        if(detail==null||detail.base==null||!inside(mx,my))return null;
        double u=cx+(mx-left-w/2)/zoom,v=cz+(my-top-h/2)/zoom;
        Point p=null;double best=1.2;
        for(int h=view.tilted()?446:96;h>=(view.tilted()?-63:96);h--){
            double d=v+.52*(h-96);
            int x=(int)Math.floor(view.tilted()?.8*u+d:u),z=(int)Math.floor(view.tilted()?-.6*u+4*d/3:v);
            int raw=detail.source(x,z);if(raw==0)continue;
            double error=Math.hypot(view.u(x+.5,z+.5)-u,projectedY(x+.5,z+.5)-v);
            if(error<best){p=new Point(x+.5,(raw>>>23)-64,z+.5);best=error;}
            if(error<.63)break;
        }
        return p==null?null:new Place("manual","pin","Map point",p,"Surface estimate","",List.of(),List.of(),List.of(),List.of());
    }
    String resolution(){
        if(detail==null||detail.base==null||detailWeight()<.5)return "Overview";
        return detail.resolution(this);
    }
    static void icon(GuiGraphicsExtractor g,int i,int a,int b,int size){
        float u=(i%8)*.125f,v=(i/8)*.25f;
        int l=a-size/2,t=b-size/2;
        g.blit(SYMBOLS,l,t,l+size,t+size,u,u+.125f,v,v+.25f);
    }
    static void mini(GuiGraphicsExtractor g,Wayfinder wf,int l,int t,int size,Point here,Place target){
        var v=Relief.view(wf.prefs.on("relief"));
        new Chart(l,t,size,size,v.u(here),v.floorV(here),size/94.,v,null).paint(g,wf,target,List.of(),true,null);
    }
    void layer(GuiGraphicsExtractor g,Identifier img,int a,int b,int width,int height,double opacity){
        int alpha=(int)Math.round(255*Math.clamp(opacity,0,1));
        if(alpha==0)return;
        int l=x(a),t=y(b),r=x(a+width),d=y(b+height);
        int u=Math.max(l,left),v=Math.max(t,top),end=Math.min(r,left+w),bottom=Math.min(d,top+h);
        if(u>=end||v>=bottom)return;
        // The source and destination extents use the same screen units, even on a clipped tile.
        g.blit(net.minecraft.client.gui.GuiPipeline.TEXTURED,img,u,v,(float)(u-l),(float)(v-t),
            end-u,bottom-v,end-u,bottom-v,r-l,d-t,(alpha<<24)|0xffffff);
    }
    void background(GuiGraphicsExtractor g){
        g.fill(left,top,left+w,top+h,palette.color(0xff101f30,palette.bg));
        if(!view.tilted()){
            layer(g,MAP,Ground.X,Ground.Z,Ground.W*2,Ground.H*2,1);return;
        }
        double ridge=smooth(.22,.54,zoom);
        if(ridge<1)layer(g,REGION,Relief.X,Relief.Y,Relief.W,Relief.H,1);
        layer(g,RIDGE,Relief.X,Relief.Y,Relief.W,Relief.H,ridge);
        layer(g,TOWN,Relief.DX,Relief.DY,Relief.DW,Relief.DH,smooth(.8,1.58,zoom));
    }
    void coverage(GuiGraphicsExtractor g,Wayfinder wf){
        double ax=view.tilted()?.8*cx+cz:cx,az=view.tilted()?-.6*cx+cz*4/3:cz;
        int tx=(int)Math.floor(ax/16)+114,tz=(int)Math.floor(az/16)+71;
        int span=Math.min(42,(int)((w+h)/22/zoom)+13);
        for(int j=Math.max(0,tz-span);j<=Math.min(Survey.ROWS-1,tz+span);j++)
        for(int i=Math.max(0,tx-span);i<=Math.min(Survey.COLS-1,tx+span);i++){
            int a=i*16+Ground.X,b=j*16+Ground.Z;
            int u=x(view.u(a+8,b+8));
            if(u<left||u>=left+w||!wf.survey.tiles.containsKey(j*Survey.COLS+i))continue;
            int v=y(projectedY(a+8,b+8));
            if(v<top||v>=top+h)continue;
            if(view.tilted()){
                int d=Math.clamp((int)(zoom*2),1,5);
                g.fill(u-d,v-d,u+d,v+d,palette.color(0xaa64fcd6,palette.accent));
            }else g.fill(x(a),y(b),x(a+16)-1,y(b+16)-1,palette.color(0x4762fcd6,palette.accent));
        }
    }
    static int joinIndex(List<Point> path,int first,Point tail){
        int best=first;
        double nearest=Double.POSITIVE_INFINITY;
        for(int i=first;i<Math.min(first+36,path.size());i++){
            double d=tail.dist(path.get(i));
            if(d<nearest){best=i;nearest=d;}
        }
        return best;
    }
    float floorY(Point p){return (float)(top+h/2+(view.floorV(p)-cz)*zoom);}
    static final ThreadLocal<float[]> POINTS=ThreadLocal.withInitial(()->new float[1024]);
    // Smooth only the coarse two-block estimate. Endpoints stay fixed and the local
    // route keeps its exact bends, even when a roof covers a street or passage.
    static float filtered(float[] a,int i,int n){
        return (4*a[i]+3*(a[Math.max(i&1,i-2)]+a[Math.min(n-2+(i&1),i+2)])
            +2*(a[Math.max(i&1,i-4)]+a[Math.min(n-2+(i&1),i+4)])
            +a[Math.max(i&1,i-6)]+a[Math.min(n-2+(i&1),i+6)])*.0625f;
    }
    void trail(GuiGraphicsExtractor g,List<Point> path,int first,Point start,Point finish,int color,boolean mini,boolean live){
        if(path.size()<=first)return;
        int end=mini?Math.min(path.size(),first+125):path.size();
        var stroke=Stroke.begin(left,top,w,h);
        boolean local=color==palette.localRoute();
        float[] coords=POINTS.get();
        int count=(end-first+2)*2,n=0;
        if(coords.length<count)POINTS.set(coords=new float[count*2]);
        boolean attach=start!=null&&start.dist(path.get(first))<18;
        if(attach){coords[n++]=fx(start);coords[n++]=live?floorY(start):fy(start);}
        for(int i=first;i<end;i++){
            Point p=path.get(i);
            coords[n++]=fx(p);coords[n++]=local?floorY(p):fy(p);
        }
        if(finish!=null&&end==path.size()&&finish.dist(path.getLast())<=16){
            coords[n++]=fx(finish);coords[n++]=fy(finish);
        }
        float ax=coords[0],ay=coords[1];
        for(int i=2;i<n;i+=2){
            boolean smooth=!local&&i<n-2;
            float bx=smooth?filtered(coords,i,n):coords[i],by=smooth?filtered(coords,i+1,n):coords[i+1];
            if(smooth&&attach&&live&&i<=14){
                float f=(float)Chart.smooth(0,16,i);
                by=coords[1]+(by-coords[1])*f;
            }
            if(i<n-2&&Math.abs(ax-bx)+Math.abs(ay-by)<(mini?1.1:.75))continue;
            stroke.line(ax,ay,bx,by);
            ax=bx;ay=by;
        }
        stroke.draw(g,mini?1.65f:2.6f,color);
    }
    int symbol(Place p){
        if(Deadlands.pit(p))return 25;
        if(p.type().equals("Unverified"))return 22;
        return switch(p.layer()){
            case "skull"->26;case "mines","special"->29;
            case "mob"->30;case "flight"->28;case "safe"->24;
            case "hostile","boss"->25;default->21;
        };
    }
    void pin(GuiGraphicsExtractor g,Wayfinder wf,Place p,int a,int b,boolean mini,boolean done,boolean light){
        if(mini){
            double scale=Math.max(1,Math.max(Math.abs(a-left-w/2.)/(w*.5-7),Math.abs(b-top-h/2.)/(h*.5-8)));
            a=left+w/2+(int)((a-left-w/2.)/scale);b=top+h/2+(int)((b-top-h/2.)/scale);
        }else if(!inside(a,b))return;
        int size=mini?14:h>135?24:18;
        if(!mini&&Routes.mob(p)){
            mobPin(g,wf,p,a,b,true,light);
            size=2*mobRadius(zoom,true)+5;
        }else icon(g,done?18:16,a,b-size*10/32,size);
        if(mini||h<76)return;
        var font=Minecraft.getInstance().font;
        String label=font.plainSubstrByWidth(p.name(),Math.min(154,w-36));
        int width=font.width(label),u=Math.clamp(a-width/2,left+6,left+w-width-6);
        int v=b-top<54?b+9:b-size-11;
        v=Math.clamp(v,top+22,top+h-14);
        if(v<top+43&&u<left+27)u=left+27;
        Obsidian.hud(g,u-4,v-3,width+8,14,palette.color(0xf10a1725,palette.bg),done?0xff98a2b3:palette.worldRoute());
        g.text(font,label,u,v,done?0xff98a2b3:palette.color(0xffffe3a0,palette.gold));
    }
    void compass(GuiGraphicsExtractor g,boolean mini){
        int size=mini?16:h<90?20:26,a=left+size/2+3,b=top+size/2+3;
        if(Obsidian.active()&&!mini&&w==g.guiWidth())a=left+w-47;
        icon(g,view.tilted()?19:20,a,b,size);
        if(!mini&&h>96&&w>=191){
            int xx=view.tilted()?a+14:a+13;
            g.fill(xx-2,top+3,xx+8,top+15,palette.color(0xdd102032,palette.panel));
            g.text(Minecraft.getInstance().font,"N",xx,top+5,palette.color(0xfff9dc96,palette.gold));
        }
    }
    void paint(GuiGraphicsExtractor g,Wayfinder wf,Place focus,List<Place> pins,boolean mini,Routes.Preview plan){
        g.enableScissor(left,top,left+w,top+h);
        background(g);
        if(detail!=null)detail.draw(this,g);
        g.fill(left,top,left+w,top+h,mini?0x23091a2a:0x10091928);
        boolean light=wf.prefs.on("lowPower");
        boolean motion=!mini&&!light&&wf.prefs.on("motion");
        if(motion&&view.tilted())Atmosphere.draw(g,this);
        if(!mini&&wf.prefs.on("coverage")&&zoom>.28)coverage(g,wf);
        var mc=Minecraft.getInstance();var here=Wayfinder.here(mc);
        if(plan!=null){
            if(plan.local())trail(g,plan.path(),0,plan.from(),null,palette.localRoute(),false,true);
            else trail(g,plan.path(),0,plan.from(),focus==null?null:focus.p(),plan.rough()?palette.roughRoute():palette.worldRoute(),false,plan.from().dist(here)<.5);
            if(focus!=null&&plan.path().isEmpty()&&plan.rough()){
                var guide=Stroke.begin(left,top,w,h);
                guide.line(fx(plan.from()),plan.from().dist(here)<.5?floorY(plan.from()):fy(plan.from()),fx(focus.p()),fy(focus.p()));
                guide.draw(g,2.1f,palette.roughRoute());
            }
        }else if(wf.dest!=null&&(mini||focus==wf.dest)){
            var local=wf.localLine;
            Point tail=local.isEmpty()?here:local.getLast();
            int join=local.isEmpty()?wf.cursor:joinIndex(wf.global,wf.cursor,tail);
            if(wf.global.isEmpty()&&!wf.localComplete&&tail.dist(wf.dest.p())>Walk.DIRECT){
                var bearing=Stroke.begin(left,top,w,h);
                bearing.line(fx(tail),floorY(tail),fx(wf.dest.p()),fy(wf.dest.p()));
                bearing.draw(g,mini?1.1f:1.7f,palette.roughRoute());
            }else if(tail.dist(wf.dest.p())>2.5)
                trail(g,wf.global,join,tail,wf.dest.p(),wf.roughRoute?palette.roughRoute():palette.worldRoute(),mini,true);
            trail(g,local,0,null,null,palette.localRoute(),mini,true);
        }
        if(!mini||wf.prefs.on("nearby")&&wf.prefs.on("skullsVisible"))for(Place place:mini?wf.skulls:pins){
            if(place==focus)continue;
            int a=px(place.p());if(a<left||a>=left+w)continue;
            int b=py(place.p());if(b<top||b>=top+h||wf.hidden(place))continue;
            if(!mini&&!light&&Routes.mob(place)&&mobRadius(zoom,false)>0){
                mobPin(g,wf,place,a,b,false,false);
                continue;
            }
            int glyph=symbol(place);
            if(Deadlands.pit(place)&&pins.size()<=8){
                g.fill(a-7,b-7,a+7,b+7,0xff411c29);
                g.fill(a-6,b-6,a+6,b+6,0xffaa4051);
                g.centeredText(mc.font,place.id().substring(4),a,b-4,0xfffff4de);
                continue;
            }
            boolean full=!mini&&(zoom>1.15||pins.size()<10||zoom>.38&&pins.size()<=40);
            if(!light&&Obsidian.active()&&full&&(glyph==29||glyph==28)){
                Obsidian.mapIcon(g,glyph,a,b);
                continue;
            }
            icon(g,full?glyph:glyph==26||glyph==29?21:glyph==30?22:glyph,a,b,full?12:6);
        }
        if(plan!=null&&plan.from().dist(here)>=.5)icon(g,27,px(plan.from()),py(plan.from()),14);
        if(focus!=null&&!wf.hidden(focus))pin(g,wf,focus,px(focus.p()),py(focus.p()),mini,wf.found(focus),light);
        double angle=view.yaw(Math.toRadians(mc.player.getYRot()));
        icon(g,Math.floorMod((int)Math.round(angle*8/Math.PI),16),px(here),y(view.floorV(here)),mini?14:19);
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
