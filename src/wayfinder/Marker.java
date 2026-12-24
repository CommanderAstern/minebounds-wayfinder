package wayfinder;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import wayfinder.Atlas.Point;

final class Marker {
    record Spot(int x,int y,boolean edge,boolean behind){}
    // Clip space retains the sign of w, unlike projectPointToScreen after division.
    static Spot project(double cx,double cy,double cw,int w,int h){
        if(w<130||h<110||!Double.isFinite(cx+cy+cw))return null;
        boolean behind=cw<=0.0001;
        double x=cx*w*.5,y=-cy*h*.5;
        double rx=w*.5-14,ry=h*.5-27;
        if(behind){
            // Keep a target directly behind the camera on one consistent side.
            x=Math.copySign(Math.max(Math.abs(x),Math.abs(cw)*w*.35+0.01),Math.abs(cx)<.0001?1:x);
        }
        double scale=Math.max(Math.abs(x)/rx,Math.abs(y)/ry);
        boolean edge=behind||scale>cw;
        double divisor=edge?scale:cw;
        return new Spot((int)Math.round(w*.5+x/divisor),(int)Math.round(h*.5+y/divisor),edge,behind);
    }
    private final Matrix4f projection=new Matrix4f();
    private final Vector4f clip=new Vector4f();
    private final Vector4f last=new Vector4f();
    void guidance(Minecraft mc,GuiGraphicsExtractor g,java.util.List<Point> path,java.util.List<Atlas.Place> skulls,Wayfinder wf,Point here){
        var camera=mc.gameRenderer.mainCamera();var eye=camera.position();
        camera.getViewRotationProjectionMatrix(projection.identity());
        int w=g.guiWidth(),h=g.guiHeight();
        if(path.size()>1){
            var stroke=Stroke.begin(0,0,w,h);
            for(int i=0;i<path.size()&&i<=48;i++){
                var p=path.get(i);
                clip.set((float)(p.x()-eye.x),(float)(p.y()+.11-eye.y),(float)(p.z()-eye.z),1);
                projection.transform(clip);
                if(i>0)stroke.camera(last,clip,w,h);
                last.set(clip);
            }
            stroke.draw(g,h>=400?2.6f:1.9f,Chart.GREEN);
        }
        if(wf.prefs.on("nearby"))for(var p:skulls){
            Point q=p.p();
            if(p==wf.dest||wf.hidden(p)||q.dist(here)>=48)continue;
            clip.set((float)(q.x()-eye.x),(float)(q.y()+.65-eye.y),(float)(q.z()-eye.z),1);
            projection.transform(clip);
            if(clip.w<=0)continue;
            Spot s=project(clip.x,clip.y,clip.w,w,h);
            if(s==null||s.edge)continue;
            int u=s.x,v=s.y;
            for(int i=-3;i<=3;i++){
                int r=3-Math.abs(i);
                g.fill(u-r-1,v+i,u-r+1,v+i+1,0xffffc875);
                g.fill(u+r,v+i,u+r+2,v+i+1,0xffffc875);
            }
        }
    }
    void draw(Minecraft mc,GuiGraphicsExtractor g,Point p,Atlas.Place target){
        Point goal=target.p();
        var camera=mc.gameRenderer.mainCamera();
        var eye=camera.position();
        clip.set((float)(goal.x()-eye.x),(float)(goal.y()+.5-eye.y),(float)(goal.z()-eye.z),1);
        camera.getViewRotationProjectionMatrix(projection.identity()).transform(clip);
        int w=g.guiWidth(),h=g.guiHeight();
        Spot s=project(clip.x,clip.y,clip.w,w,h);
        if(s==null)return;
        int x=s.x,y=s.y;
        int ink=0xFF141325,accent=s.edge?0xFFFFCF83:0xff67f4cb;
        // Hollow diamond leaves the target block and crosshair visible.
        for(int i=-6;i<=6;i++){
            int r=6-Math.abs(i);
            g.fill(x-r-1,y+i,x-r+4,y+i+1,ink);
            g.fill(x+r-3,y+i,x+r+2,y+i+1,ink);
        }
        for(int i=-5;i<=5;i++){
            int r=5-Math.abs(i);
            g.fill(x-r,y+i,x-r+2,y+i+1,accent);
            g.fill(x+r-1,y+i,x+r+1,y+i+1,accent);
        }
        long dy=Math.round(goal.y()-p.y());
        String label=mc.font.plainSubstrByWidth(Routes.destination(target),Math.min(w-16,182));
        String distance=(long)Math.ceil(Routes.distance(p,goal))+"m"+(dy==0?"":(dy>0?"   +":"   ")+dy+" Y");
        int tw=Math.max(mc.font.width(label),mc.font.width(distance));
        int lx=Math.clamp(x-tw/2,5,w-tw-5),ly=y<66?y+11:y-31;
        ly=Math.clamp(ly,4,h-24);
        g.fill(lx-4,ly-3,lx+tw+4,ly+21,0xe6151425);
        g.text(mc.font,label,lx+(tw-mc.font.width(label))/2,ly,0xffedfafb);
        g.text(mc.font,distance,lx+(tw-mc.font.width(distance))/2,ly+11,accent);
    }
}
