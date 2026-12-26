package wayfinder;

import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.util.*;
import java.util.function.LongSupplier;

/** Optional repeatable workloads. No server, user config, or Minecraft launch. */
final class Performance {
    private static final com.sun.management.ThreadMXBean MEMORY=
        (com.sun.management.ThreadMXBean)ManagementFactory.getThreadMXBean();

    private static void measure(String name,LongSupplier task){
        long expected=0;
        for(int pass=0;pass<4;pass++){
            long before=MEMORY.getCurrentThreadAllocatedBytes(),start=System.nanoTime();
            long result=task.getAsLong();
            long elapsed=System.nanoTime()-start,bytes=MEMORY.getCurrentThreadAllocatedBytes()-before;
            if(pass==0)expected=result;
            else Verify.check(expected==result,"unstable result for "+name);
            System.out.printf(Locale.ROOT,"%s %s %.2f ms %d bytes checksum %d%n",
                name,pass==0?"warmup":"pass "+pass,elapsed/1e6,bytes,result);
        }
    }

    public static void main(String[] args)throws Exception{
        var atlas=new Atlas();
        var spawn=atlas.all.get("warp:spawn").p();
        var targets=atlas.all.values().stream()
            .filter(s->List.of("mines","special","skull").contains(s.layer())).toList();
        Walk.World wall=(x,y,z)->y<1?Walk.Cell.FLOOR:x==12&&Math.abs(z)<15?Walk.Cell.BLOCKED:Walk.Cell.AIR;
        measure("120 local detours",()->{
            long hash=1;
            for(int i=0;i<120;i++){
                var walk=new Walk(new Atlas.Point(.5,1,.5),new Atlas.Point(26.5,1,.5+i%10));
                while(!walk.advance(wall,8)){}
                hash=31*hash+walk.path().hashCode();
            }
            return hash;
        });
        measure("30000 counters",()->{
            long hash=1;
            for(int i=0;i<30000;i++)hash=31*hash+Book.fmt(i*30303L).hashCode();
            return hash;
        });
        var ground=new Atlas.Ground();
        measure(targets.size()+" surface routes",()->{
            long hash=1;
            for(var target:targets){
                var path=ground.route(spawn,target.p());
                hash=31*hash+path.hashCode()+(ground.approximate?1:0);
            }
            return hash;
        });
        var temp=Files.createTempDirectory("wf-bench");
        try{
            var map=new DetailMap(temp);
            map.load(ground);
            for(int pixels:new int[]{DetailMap.PX,DetailMap.LIGHT_PX}){
                measure("8 tiles at "+pixels+"px",()->{
                    long hash=1;
                    for(boolean mid:new boolean[]{false,true})for(boolean tilt:new boolean[]{false,true})
                        for(int i=-1;i<=0;i++){
                            var tile=map.render(new DetailMap.Key(i,i+1,tilt,mid),pixels);
                            hash=31*hash+Arrays.hashCode(tile);
                        }
                    return hash;
                });
            }
        }finally{Files.delete(temp);}
    }
}
