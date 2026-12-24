package wayfinder;
import wayfinder.Atlas.*;
import net.minecraft.world.phys.Vec3;
import wayfinder.Walk.*;
import java.util.*;
import java.nio.file.*;

class Verify {
    static void check(boolean pass,String s){if(!pass)throw new AssertionError(s);}
    public static void main(String[] args)throws Exception{
        MarkerTest.main(args);
        check(Plushies.identified("minecraft:paper","minecraft:paper",1361f,"Fossil Dragon Plushie"),"model");
        check(!Plushies.identified("minecraft:paper","minecraft:paper",1361f,"Paper"),"unrelated item");
        check(!Plushies.identified("minecraft:paper","minecraft:paper",1360f,"Fossil Dragon Plushie"),"unrelated number");
        var pin=new Plushies.Pin(146,115,339);
        var eye=new Vec3(146.5,115.5,336);
        check(Plushies.alongRay(eye,new Vec3(0,0,1),4,pin)<4,"click");
        check(!Double.isFinite(Plushies.alongRay(eye,new Vec3(0,0,1),2,pin)),"obstruction");
        check(!Double.isFinite(Plushies.alongRay(eye,new Vec3(1,0,0),5,pin)),"miss");
        var folder=Files.createTempDirectory("wf-check");
        Prefs cfg=new Prefs(folder);
        check(cfg.mines.size()==6&&cfg.issue.isEmpty(),"schedule");
        Atlas a=new Atlas();var spawn=a.all.get("warp:spawn").p();
        for(var m:cfg.mines){
            long start=m.epoch()+29*m.cycle();
            check(!m.read(start-1).open()&&m.read(start-1).seconds()==1,"before");
            check(m.read(start).open(),"opening");
            long end=start+Math.max(60,m.duration());
            check(m.read(end-1).open()&&!m.read(end).open(),"closing");
            check(a.lookup("mine",m.name(),spawn).size()==1,"mine "+m.name());
        }
        cfg.toggle(cfg.mines.getFirst().key());cfg.toggle("done.W25");cfg.set("rows",4);
        Prefs reload=new Prefs(folder);
        check(reload.clocks(0).size()==5&&reload.on("done.W25")&&reload.num("rows",2,6)==4,"persistence");
        check(reload.on("nearby")&&!reload.on("done.W12"),"new player");
        check(a.all.size()==391,"catalogue");
        for(int i=1;i<=30;i++)check(a.all.containsKey("W"+i),"skull");
        for(char c='A';c<='Z';c++)check(a.lookup("mine",""+c,spawn).getFirst().type().equals("Mine "+c),"mine "+c);
        Point s=new Point(.5,0,.5),t=new Point(6.5,0,.5);
        Walk walk=new Walk(s,t);
        World test=(x,y,z)->(x==2&&z==0)?Cell.BLOCKED:y<0?Cell.FLOOR:Cell.AIR;
        while(!walk.advance(test,4)){}
        var path=walk.path();
        check(path.size()==9&&path.getLast().equals(Pos.of(t)),"detour");
        check(Walk.step((x,y,z)->Cell.AIR,Pos.of(s),1,0)==null,"cliff");
        check(Walk.step((x,y,z)->y==1?Cell.BLOCKED:Cell.AIR,Pos.of(s),1,0)==null,"head");
        var survey=new Survey(folder,null);Ground g=survey.ground();
        int key=115+91*203;short[] values=new short[64];
        for(int j=0;j<64;j++)values[j]=(short)(1+g.y(115*8+j%8+(91*8+j/8)*Ground.W));
        check(survey.merge(key,values),"height patch");
        survey.dirty++;survey.flush();
        var survey2=new Survey(folder,null);survey2.ground();
        check(Arrays.equals(values,survey2.tiles.get(key)),"height cache");
        System.out.println("Settings, map cache, local collision, countdown and POI checks passed.");
        Map<String,Integer> rough=new HashMap<>(),success=new HashMap<>(),counts=new HashMap<>();List<Long> ms=new ArrayList<>();
        g=new Ground();
        for(var p:a.all.values())if(List.of("mines","special","skull","lead").contains(p.layer())){
            counts.merge(p.layer(),1,Integer::sum);
            long now=System.nanoTime();var route=g.route(spawn,p.p());
            ms.add((System.nanoTime()-now)/1000000);
            if(route.isEmpty()){
                var flights=a.flights(spawn,p.p());
                if(!p.layer().equals("lead"))check(flights.size()>1,"flight fallback "+p.name());
                for(int i=1;i<flights.size();i++)check(flights.get(i-1).flights().contains(flights.get(i).id()),"connection");
                System.out.print(p.name()+" | ");continue;
            }
            check(route.getLast().dist(p.p())<17,"goal");
            success.merge(p.layer(),1,Integer::sum);if(g.approximate)rough.merge(p.layer(),1,Integer::sum);
        }
        check(success.get("skull")==30,"all skulls");
        Collections.sort(ms);
        System.out.println("Approximate "+rough);System.out.println("\nSurface routes from Wardenfall "+success+" out of "+counts+" median="+ms.get(40)+"ms p95="+ms.get(76)+"ms");
        for(String f:List.of("timers.tsv","survey.gz","settings.properties"))Files.deleteIfExists(folder.resolve(f));Files.delete(folder);
    }
}
