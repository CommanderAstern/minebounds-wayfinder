package wayfinder;
import static wayfinder.Theme.palette;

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
    static int ladderIndex(java.util.List<Walk.Pos> path){
        for(int i=0;i+1<path.size()&&i<=8;i++){
            var a=path.get(i);var b=path.get(i+1);
            if(a.x()==b.x()&&a.z()==b.z()&&Math.abs(a.y()-b.y())==1)return i;
        }
        return -1;
    }
    private final Matrix4f projection=new Matrix4f();
    private final Vector4f clip=new Vector4f();
    private final Vector4f last=new Vector4f();
    // Keep the trail on slopes. Only stop at a vertical shaft, where a line
    // beyond the rungs would be projected through another floor.
    static int visibleSteps(java.util.List<Point> path){
        int end=Math.min(49,path.size());
        for(int i=2;i<end;i++){
            Point a=path.get(i-1),b=path.get(i);
            if(a.x()==b.x()&&a.z()==b.z()&&Math.abs(b.y()-path.getFirst().y())>3.5)return i;
        }
        return end;
    }
    static boolean connects(Point a,Point b){
        return Math.abs(a.y()-b.y())<=3&&a.dist(b)<=5;
    }
    private void projectTrail(Vector4f out,Point p,net.minecraft.world.phys.Vec3 eye){
        out.set((float)(p.x()-eye.x),(float)(p.y()+.11-eye.y),(float)(p.z()-eye.z),1);
        projection.transform(out);
    }
    void guidance(Minecraft mc,GuiGraphicsExtractor g,java.util.List<Point> path,java.util.List<Atlas.Place> skulls,Wayfinder wf,Point here){
        boolean nearby=wf.prefs.on("nearby")&&wf.prefs.on("skullsVisible");
        if(wf.dest==null&&!nearby)return;
        var camera=mc.gameRenderer.mainCamera();var eye=camera.position();
        camera.getViewRotationProjectionMatrix(projection.identity());
        int w=g.guiWidth(),h=g.guiHeight();
        int end=visibleSteps(path);
        if(!wf.global.isEmpty()&&end==path.size()&&wf.dest!=null&&here.dist(wf.dest.p())>Walk.DIRECT){
            // Continue a nearby trail with a thinner atlas estimate, never
            // bridge to a disconnected route or draw across a roof / cliff.
            Point tail=end>1?path.getLast():here;
            int join=Chart.joinIndex(wf.global,wf.cursor,tail);
            var estimate=Stroke.begin(0,0,w,h);
            projectTrail(last,tail,eye);
            for(int i=join;i<Math.min(join+32,wf.global.size());i++){
                Point next=wf.global.get(i);
                if(!connects(tail,next)||here.dist(next)>72)break;
                projectTrail(clip,next,eye);
                estimate.camera(last,clip,w,h);
                last.set(clip);tail=next;
            }
            estimate.draw(g,h>=400?1.6f:1.2f,wf.roughRoute?palette.roughRoute():palette.worldRoute());
        }
        if(path.size()>1){
            var stroke=Stroke.begin(0,0,w,h);
            for(int i=0;i<end;i++){
                projectTrail(clip,path.get(i),eye);
                if(i>0)stroke.camera(last,clip,w,h);
                last.set(clip);
            }
            stroke.draw(g,h>=400?2.6f:1.9f,palette.localRoute());
            // The destination bearing can point away from an entrance. Show
            // where to turn if the next walkable section is outside the view.
            int rung=ladderIndex(wf.path);
            boolean ladder=rung>=0&&rung+1<path.size();
            Point next=ladder?wf.path.get(rung).center():path.get(Math.min(3,path.size()-1));
            clip.set((float)(next.x()-eye.x),(float)(next.y()+.35-eye.y),(float)(next.z()-eye.z),1);
            projection.transform(clip);
            var turn=project(clip.x,clip.y,clip.w,w,h);
            // Looking level over a short approach can clip every ground
            // segment even while the slightly raised turn marker is visible.
            if(turn!=null&&(ladder||turn.edge()||stroke.n==0)){
                String label=ladder?(wf.path.get(rung+1).y()<wf.path.get(rung).y()?"Ladder down":"Ladder up"):"Trail";
                int x=turn.x(),y=turn.y()-15;
                if(ladder&&rung==0){
                    x=w/2;y=h/2+23;
                }else if(turn.edge()){
                    double angle=Walk.turn(here,next,mc.player.getYRot());
                    if(Math.abs(angle)>45){
                        label=angle<0?"< "+label:label+" >";
                        x=angle<0?8:w-8;y=h/2;
                    }else{
                        label+=turn.y()>h/2?" v":" ^";
                        x=w/2;y=turn.y()>h/2?h-92:62;
                    }
                }
                int tw=mc.font.width(label);
                x=Math.clamp(x-tw/2,8,w-tw-8);
                y=Math.clamp(y,12,h-22);
                g.fill(x-4,y-3,x+tw+4,y+11,wf.layout.back(palette.color(0x151425,palette.bg)));
                g.text(mc.font,label,x,y,palette.localRoute());
            }
        }
        if(nearby)for(var p:skulls){
            Point q=p.p();
            double dx=q.x()-here.x(),dz=q.z()-here.z();
            if(p==wf.dest||dx*dx+dz*dz>=48*48||wf.hidden(p))continue;
            clip.set((float)(q.x()-eye.x),(float)(q.y()+.65-eye.y),(float)(q.z()-eye.z),1);
            projection.transform(clip);
            if(clip.w<=0)continue;
            Spot s=project(clip.x,clip.y,clip.w,w,h);
            if(s==null||s.edge)continue;
            int u=s.x,v=s.y;
            for(int i=-3;i<=3;i++){
                int r=3-Math.abs(i);
                g.fill(u-r-1,v+i,u-r+1,v+i+1,palette.color(0xffffc875,palette.gold));
                g.fill(u+r,v+i,u+r+2,v+i+1,palette.color(0xffffc875,palette.gold));
            }
        }
    }
    void draw(Minecraft mc,GuiGraphicsExtractor g,Point p,Atlas.Place target,HudLayout layout){
        Point goal=target.p();
        var camera=mc.gameRenderer.mainCamera();
        var eye=camera.position();
        clip.set((float)(goal.x()-eye.x),(float)(goal.y()+.5-eye.y),(float)(goal.z()-eye.z),1);
        camera.getViewRotationProjectionMatrix(projection.identity()).transform(clip);
        int w=g.guiWidth(),h=g.guiHeight();
        Spot s=project(clip.x,clip.y,clip.w,w,h);
        if(s==null)return;
        int x=s.x,y=s.y;
        int ink=palette.color(0xFF141325,palette.bg),accent=s.edge?palette.color(0xFFFFCF83,palette.gold):palette.color(0xff67f4cb,palette.accent);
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
        Obsidian.hud(g,lx-4,ly-3,tw+8,24,layout.back(palette.color(0x151425,palette.bg)),0);
        g.text(mc.font,label,lx+(tw-mc.font.width(label))/2,ly,palette.color(0xffedfafb,palette.text));
        g.text(mc.font,distance,lx+(tw-mc.font.width(distance))/2,ly+11,accent);
    }
}
