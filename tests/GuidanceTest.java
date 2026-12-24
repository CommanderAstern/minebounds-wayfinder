package wayfinder;
import java.util.*;
import org.joml.Vector4f;
import wayfinder.Atlas.*;
import wayfinder.Walk.*;
import static wayfinder.Verify.check;
import java.nio.file.*;

class GuidanceTest {
    static void run()throws Exception{
        var s=Stroke.begin(0,0,400,250);
        s.line(-100,125,600,125);
        check(s.n==4&&Math.abs(s.data[0])<.001&&Math.abs(s.data[2]-400)<.001,"long line clips");
        s=Stroke.begin(0,0,400,250);
        s.camera(new Vector4f(0,0,0,-1),new Vector4f(.5f,0,0,1),400,250);
        check(s.n==4&&Math.abs(s.data[0]-400)<.01&&s.data[2]==300,"near clip");
        s.camera(new Vector4f(0,0,0,-2),new Vector4f(0,0,0,-1),400,250);
        check(s.n==4,"no line behind");
        var pos=new Pos(0,1,0);
        World flat=(x,y,z)->y==0?Cell.FLOOR:Cell.AIR;
        for(int side:new int[]{0,1}){
            World corner=(x,y,z)->x==side&&z==1-side&&y>0?Cell.BLOCKED:flat.at(x,y,z);
            check(Walk.step(corner,pos,1,1)==null,"diagonal wall");
        }
        World half=(x,y,z)->y==0?Cell.HALF:Cell.AIR;
        check(Walk.standing(half,new Point(.5,.5,.5)).equals(pos)&&pos.surface(half).y()==.5,"half slabs");
        World carpet=(x,y,z)->y==0?Cell.COVER:Cell.AIR;
        check(Walk.standing(carpet,new Point(.5,.0625,.5)).equals(pos),"carpet");
        Walk diag=new Walk(pos.center(),new Point(12.5,1,12.5));
        while(!diag.advance(flat,8)){}
        check(diag.path().size()==13,"open diagonal");
        var route=diag.path().stream().map(Pos::center).toList();
        check(Chart.joinIndex(route,1,new Point(9.4,1,9.5))==9,"handoff");
        var folder=Files.createTempDirectory("wf-align");
        var map=new DetailMap(folder);
        var ground=new Ground();map.load(ground);
        var view=Relief.view(true);
        var under=new Point(82,116,353);
        check(Math.abs(view.floorV(under)-(.36*82+.48*353-.52*19))<1e-7,"walk under roof");
        check(Relief.FLAT.floorV(under)==353,"flat walk");
        float[] peak={0,0,1,0,2,0,3,8,4,0,5,0,6,0};
        check(Chart.filtered(peak,6,14)==3&&Chart.filtered(peak,7,14)==2,"smooth estimate");
        int x=21,z=320,i=ground.index(new Point(x,0,z));
        int[] tile=new int[256];tile[(x&15)+16*(z&15)]=DetailMap.pack(ground.y(i)+6,0x44aaff);
        map.chunks.put((x-Ground.X)/16+203*((z-Ground.Z)/16),tile);
        int roof=map.height(x,z,map.source(x,z),view);
        double baked=view.v(x+.5,z+.5),fine=.36*(x+.5)+.48*(z+.5)-.52*(roof-96);
        var key=new DetailMap.Key((int)Math.floor(view.u(x+.5,z+.5)/96),(int)Math.floor(fine/96),true);
        map.cache.put(key,new DetailMap.Cached(null,0));
        map.cache.put(new DetailMap.Key((int)Math.floor(view.u(x+.5,z+.5)/DetailMap.MID),(int)Math.floor(fine/DetailMap.MID),true,true),new DetailMap.Cached(null,0));
        double prev=0;
        for(int n=1;n<=900;n++){
            double scale=n/100.;
            var c=new Chart(0,0,412,275,0,0,scale,view,map,500000000L);
            double v=c.projectedY(x+.5,z+.5);
            check(Math.abs(v-(baked+(fine-baked)*c.detailWeight()))<1e-6,"pin/terrain registration");
            check(c.detailWeight()>=prev&&c.detailWeight()-prev<.02,"zoom continuity");
            prev=c.detailWeight();
        }
        check(prev==1,"HD");
        Files.delete(folder);
        var scan=new Auctions(null);check(!scan.enabled()&&!scan.manual&&!scan.running,"paused on start");
        scan.toggle();check(scan.manual&&scan.enabled(),"manual opt-in");
        scan.toggle();check(!scan.enabled()&&!scan.manual,"cancel");
        System.out.println("Solid line clipping, corners, slabs, handoff, 900 zoom steps and default pause passed.");
    }
}
