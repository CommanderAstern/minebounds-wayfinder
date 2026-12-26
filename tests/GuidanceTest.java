package wayfinder;
import java.util.*;
import org.joml.Vector4f;
import wayfinder.Atlas.*;
import wayfinder.Walk.*;
import static wayfinder.Verify.check;
import java.nio.file.*;

class GuidanceTest {
    static void routeGeometry(){
        var parent=new org.joml.Matrix3x2f().translate(21,-58).rotate(.37f).scale(.75f,1.25f);
        var pose=new org.joml.Matrix3x2f();
        var actual=new org.joml.Vector2f();
        var expected=new org.joml.Vector2f();
        for(float[] end:new float[][]{{300,100},{100,240},{100,10},{10,10},{10,170},{260,60},{100.003f,100}}){
            var s=Stroke.begin(0,0,400,250);
            s.line(100,100,100,100);
            check(s.n==0,"ignore zero length stroke");
            s.line(100,100,end[0],end[1]);
            float dx=end[0]-100,dy=end[1]-100;
            double length=Math.hypot(dx,dy);
            for(float width:new float[]{1.2f,1.82f,4.5f}){
                s.transform(pose.set(parent),0,width);
                for(int side:new int[]{-1,1})for(int tip:new int[]{-1,1}){
                    float x=tip<0?100:end[0],y=tip<0?100:end[1];
                    float capX=(float)((tip*dx-side*dy)*width/(2*length));
                    float capY=(float)((tip*dy+side*dx)*width/(2*length));
                    parent.transformPosition(x+capX,y+capY,expected);
                    pose.transformPosition(tip<0?0:64,side*4,actual);
                    check(actual.distance(expected)<.001f,"route outline, square cap and parent transform");
                }
            }
        }
    }
    static void distantGate(int wall,int span,int ticksPerStep){
        // The target comes within 32 blocks well before the only pass through
        // the wall. The pass lies beyond the direct search's 40-block radius.
        var wf=new Wayfinder();
        try{
            var start=new Point(.5,1,.5);
            var goal=new Point(wall+11.5,1,.5);
            var atlas=new ArrayList<Point>();
            for(int x=2;x<=wall-3;x+=2)atlas.add(new Point(x+.5,1,.5));
            int corner=atlas.size()-1;
            for(int z=2;z<=span+2;z+=2)atlas.add(new Point(wall-2.5,1,z+.5));
            for(int x=wall-1;x<goal.x();x+=2)atlas.add(new Point(x+.5,1,span+2.5));
            for(int z=span;z>=0;z-=2)atlas.add(new Point(goal.x(),1,z+.5));
            World gate=(x,y,z)->y<1?Cell.FLOOR:x==wall&&Math.abs(z)<=span?Cell.BLOCKED:Cell.AIR;
            var target=new Place("gate","pin","Passage",goal,"","",List.of(),List.of(),List.of(),List.of());
            wf.origin=start;wf.dest=target;wf.localAge=-200;wf.planned=2000;wf.global=atlas;
            Point player=start;
            boolean crossed=false;
            for(int tick=0;tick<1200&&!Routes.arrived(player,target);tick++){
                wf.age++;wf.guide(player,gate,true);
                if(wf.localLine.size()<2)continue;
                check(wf.localLine.getFirst().equals(player)&&Walk.valid(gate,wf.path.get(0),wf.path.get(1)),"checked gate approach");
                if((tick+1)%ticksPerStep==0)player=wf.path.get(1).center();
                if(player.x()==wall+.5&&player.z()>span+1)crossed=true;
            }
            check(crossed&&Routes.arrived(player,target),"retain longer atlas detour after direct approach fails");
            check(wf.localComplete&&wf.global.isEmpty(),"retire atlas after confirmed final leg");
            wf.stop();
            // A valid direct path takes priority even when the atlas still shows the detour.
            var near=atlas.get(corner);
            wf.origin=near;wf.dest=target;wf.localAge=-200;wf.global=atlas;wf.cursor=corner;
            for(int i=0;i<20&&!wf.localComplete;i++){
                wf.age++;wf.guide(near,(x,y,z)->y<1?Cell.FLOOR:Cell.AIR,true);
            }
            check(wf.localComplete&&wf.path.size()==15&&wf.global.isEmpty(),"new route prefers clear shortcut");
        }finally{wf.worker.shutdownNow();Auctions.instance=null;}
    }
    static void changingGate(){
        var wf=new Wayfinder();
        try{
            var start=new Point(.5,1,.5);
            var goal=new Point(22.5,1,.5);
            var pin=new Place("moving","pin","Gate",goal,"","",List.of(),List.of(),List.of(),List.of());
            for(int sign:new int[]{-1,1})for(int span:new int[]{12,16,20,24}){
                var changes=new HashMap<Pos,Cell>();
                World world=(x,y,z)->y<1?Cell.FLOOR:x==12&&sign*z<=span?Cell.BLOCKED:
                    changes.getOrDefault(new Pos(x,y,z),Cell.AIR);
                var planner=new Walk(start,goal);
                while(!planner.advance(world,160)){}
                check(planner.reached,"solve changing gate before setting off");
                wf.stop();wf.origin=start;wf.dest=pin;wf.path=planner.path();wf.localComplete=true;
                Point player=start;
                // Advance at two ticks per step. Place a curb between two
                // new obstacles, each on the player's current trail.
                for(int tick=0;tick<240&&!Routes.arrived(player,pin);tick++){
                    if(tick==0||tick==10||tick==20){
                        var block=wf.path.get(5);
                        changes.put(block,tick==10?Cell.FLOOR:Cell.BLOCKED);
                    }
                    wf.age++;wf.guide(player,world,true);
                    check(wf.localComplete&&wf.localLine.getLast().equals(goal),"continuous trail through consecutive changes");
                    check(wf.path.getFirst().equals(Pos.of(player))&&Walk.checkedPrefix(world,wf.path,12)==wf.path,"live approach stays valid");
                    check(new HashSet<>(wf.path).size()==wf.path.size(),"no cycles after repeated bypasses");
                    if(tick%2==1)player=wf.path.get(1).center();
                }
                check(changes.size()==3&&Routes.arrived(player,pin),"arrive after all three changes");
            }
        }finally{wf.worker.shutdownNow();Auctions.instance=null;}
    }
    static void surfaceEdges(Ground ground){
        Arrays.fill(ground.data,(byte)0);
        int w=Ground.W;
        ground.data[3*(w-1)]=64;
        ground.data[3*w]=64;
        var right=ground.center(w-1);var left=ground.center(w);
        check(ground.route(right,left).isEmpty()&&ground.route(left,right).isEmpty(),"no wrapping between rows");

        // Both southern and eastern moves tie from the top-left cell.
        for(int z=0;z<52;z++)for(int x=0;x<52;x++)ground.data[3*(x+z*w)]=64;
        var a=ground.center(0);var b=ground.center(51+51*w);
        var forward=ground.route(a,b);
        check(forward.size()==102&&!ground.approximate&&forward.getLast().equals(b),"diagonal across equal priorities");
        check(ground.route(b,a).size()==102&&forward.equals(ground.route(a,b)),"stable frontier after reverse search");
        // An elevation break forces a weighted retry with the same frontier.
        for(int z=0;z<52;z++)ground.data[3*(22+z*w)]=80;
        var steep=ground.route(a,b);
        check(ground.approximate&&!steep.isEmpty()&&steep.getLast().equals(b),"weighted surface retry");
    }
    static void nearbyGate(Path folder,Ground ground)throws Exception{
        var callbacks=new java.util.concurrent.ConcurrentLinkedQueue<Runnable>();
        var wf=new Wayfinder(callbacks::add);
        try{
            // The pin is only 15 blocks away. The first passable crossing is 45 blocks north or south.
            var start=new Point(.5,1,.5);
            var goal=new Point(15.5,1,.5);
            var target=new Place("gate","pin","Gate",goal,"","",List.of(),List.of(),List.of(),List.of());
            World wall=(x,y,z)->y<1?Cell.FLOOR:x==7&&Math.abs(z)<=44?Cell.BLOCKED:Cell.AIR;
            wf.survey=new Survey(folder,wf.worker);wf.survey.map=ground;
            Arrays.fill(ground.data,(byte)0);
            for(int z=-61;z<=61;z+=2)for(int x=-31;x<=31;x+=2)
                if(x!=7||Math.abs(z)>44)ground.data[3*ground.index(new Point(x,1,z))]=64;
            check(!Wayfinder.usefulDetour(List.of(start,goal),start,goal),"ignore straight fallback");
            check(!Wayfinder.usefulDetour(List.of(new Point(1,30,1),new Point(1,30,50),goal),start,goal),"ignore roof fallback");

            wf.dest=target;wf.origin=start;wf.localAge=-200;
            for(int t=0;t<20&&!wf.localComplete;t++){
                wf.age++;wf.guide(start,(x,y,z)->y<1?Cell.FLOOR:Cell.AIR,true);
            }
            check(wf.localComplete&&wf.task==null,"no surface job when direct approach works");
            wf.stop();
            for(int pass=0;pass<2;pass++){
                wf.dest=target;wf.origin=start;wf.localAge=-200;
                for(int t=0;t<400&&wf.task==null;t++){wf.age++;wf.guide(start,wall,true);}
                check(wf.task!=null,"blocked near start requests local atlas");
                wf.task.get(5,java.util.concurrent.TimeUnit.SECONDS);
                check(callbacks.size()==1,"one surface result");
                if(pass==0){
                    wf.stop();callbacks.remove().run();
                    check(wf.global.isEmpty()&&wf.dest==null,"cancel stale detour");
                }
            }
            callbacks.remove().run();
            check(!wf.global.isEmpty(),"accept distant crossing");
            Point player=start;
            for(int t=0;t<800&&!Routes.arrived(player,target);t++){
                wf.age++;wf.guide(player,wall,true);
                if(wf.path.size()<2)continue;
                check(Walk.valid(wall,wf.path.get(0),wf.path.get(1)),"check each crossing step");
                if(t%3==2)player=wf.path.get(1).center();
            }
            check(Routes.arrived(player,target),"near start takes distant gate");
            wf.stop();
            Arrays.fill(ground.data,(byte)0);
            wf.dest=target;wf.origin=start;wf.localAge=-200;
            for(int t=0;t<400&&wf.task==null;t++){wf.age++;wf.guide(start,wall,true);}
            var only=wf.task;
            check(only!=null,"request even if atlas has no coverage");
            only.get(5,java.util.concurrent.TimeUnit.SECONDS);
            for(int t=0;t<100;t++){wf.age++;wf.guide(start,wall,true);}
            check(wf.task==only&&callbacks.isEmpty()&&wf.global.isEmpty(),"no retry loop when atlas is empty");
        }finally{wf.worker.shutdownNow();Auctions.instance=null;}
    }
    static void liveTrail(){
        var wf=new Wayfinder();
        try{
            World floor=(x,y,z)->y<1?Cell.FLOOR:Cell.AIR;
            var origin=new Point(.5,1,.5);
            var goal=new Point(22.5,1,.5);
            wf.origin=origin;wf.localAge=-200;
            wf.dest=new Place("fixture","pin","Target",goal,"","",List.of(),List.of(),List.of(),List.of());
            for(int i=0;i<10&&!wf.localComplete;i++){wf.age++;wf.guide(origin,floor,true);}
            check(wf.localComplete&&wf.localLine.size()==23,"complete walking trail");
            var oldPoint=wf.localLine.get(4);
            World slab=(x,y,z)->x==3&&y==0&&z==0?Cell.HALF:floor.at(x,y,z);
            wf.age++;wf.guide(origin,slab,true);
            check(wf.localLine.get(3).y()==.5&&wf.localLine.get(4)==oldPoint,"refresh changed floor only");
            wf.age++;wf.guide(origin,floor,true);
            check(wf.localLine.get(3).y()==1,"refresh restored floor");
            var drift=new Point(5.5,1,2.5);
            wf.age++;wf.guide(drift,floor,true);
            check(wf.localComplete&&wf.localLine.getFirst().equals(drift)&&wf.localLine.getLast().equals(goal),"live sidestep");
            // A new solid wall cuts across a solved route. The old path
            // must disappear beyond the obstruction on the very next tick.
            World wall=(x,y,z)->x==10&&Math.abs(z)<5&&y>0?Cell.BLOCKED:floor.at(x,y,z);
            wf.age++;wf.guide(drift,wall,true);
            check(wf.localLine.size()>1&&wf.localLine.stream().noneMatch(q->q.x()==10.5&&Math.abs(Math.floor(q.z()))<5),"retain safe steps during repair");
            for(int i=0;i<50&&!wf.localComplete;i++){wf.age++;wf.guide(drift,wall,true);}
            check(wf.localComplete&&wf.localLine.getLast().equals(goal),"repaired before reaching wall");
            var fixed=wf.path;
            check(Walk.checkedPrefix(wall,fixed,fixed.size())==fixed,"entire repair is walkable");
            for(int i=1;i<fixed.size()-1;i++){
                var here=fixed.get(i).center();
                wf.age++;wf.guide(here,wall,true);
                check(wf.localComplete&&wf.localLine.getFirst().equals(here)&&wf.localLine.getLast().equals(goal),"stable moving detour");
            }
            wf.stop();
            // Walk across multiple rolling legs, including diagonal drift,
            // a sudden obstruction at the next step and an airborne tick.
            var far=new Point(152.5,1,.5);
            wf.origin=origin;wf.planned=wf.age+2000;wf.localAge=-200;
            wf.dest=new Place("long","pin","Long",far,"","",List.of(),List.of(),List.of(),List.of());
            for(int i=0;i<12&&wf.path.isEmpty();i++){wf.age++;wf.guide(origin,floor,true);}
            var stable=wf.path;
            for(int i=0;i<60;i++){
                wf.age++;wf.guide(origin,floor,true);
                check(wf.path==stable&&wf.search==null,"stationary leg retained");
            }
            var player=new Point(5.5,1,5.5);
            wf.age++;wf.guide(player,floor,true);
            check(wf.path.getLast().equals(stable.getLast())&&wf.path.getFirst().equals(Pos.of(player)),"salvage after wide sidestep");
            var blocked=wf.path.get(1);
            World obstruction=(x,y,z)->x==blocked.x()&&z==blocked.z()&&y>=1?Cell.BLOCKED:floor.at(x,y,z);
            wf.age++;wf.guide(player,obstruction,true);
            check(!wf.path.contains(blocked)&&wf.path.getLast().equals(stable.getLast()),"immediate obstacle bypass");
            for(int n=0;n<190&&!Routes.arrived(player,wf.dest);n++){
                for(int tick=0;tick<3;tick++){
                    wf.age++;wf.guide(player,obstruction,tick!=1);
                    check(wf.localLine.size()>1&&wf.localLine.getFirst().equals(player),"continuous handoff at "+player);
                    check(Walk.checkedPrefix(obstruction,wf.path,wf.path.size())==wf.path,"no invalid splice");
                }
                player=wf.path.get(1).center();
            }
            check(Routes.arrived(player,wf.dest),"rolling route arrives");
            wf.stop();

            // A gate takes many ticks to rediscover. A new barrier on
            // approach, including one across the turn, only needs a splice.
            World gate=(x,y,z)->x==12&&z<=18?Cell.BLOCKED:floor.at(x,y,z);
            var approach=new ArrayList<Pos>();
            for(int x=0;x<=10;x++)approach.add(new Pos(x,1,0));
            for(int z=1;z<=19;z++)approach.add(new Pos(10,1,z));
            for(int x=11;x<=22;x++)approach.add(new Pos(x,1,19));
            for(int z=18;z>=0;z--)approach.add(new Pos(22,1,z));
            check(Walk.checkedPrefix(gate,approach,approach.size())==approach,"open gate fixture");
            for(int edge=2;edge<=12;edge++){
                Pos b=approach.get(edge);
                World barrier=(x,y,z)->y>=1&&(b.z()==0?x==b.x()&&Math.abs(z)<=2:z==b.z()&&Math.abs(x-b.x())<=2)
                    ?Cell.BLOCKED:gate.at(x,y,z);
                wf.dest=new Place("barrier","pin","Gate",goal,"","",List.of(),List.of(),List.of(),List.of());
                wf.origin=origin;wf.path=approach;wf.localComplete=true;
                wf.age++;wf.guide(origin,barrier,true);
                check(wf.localComplete&&wf.search==null&&wf.localLine.getLast().equals(goal),"bypass without losing full line");
                check(Walk.checkedPrefix(barrier,wf.path,wf.path.size())==wf.path,"all bypass edges valid");
                check(new HashSet<>(wf.path).size()==wf.path.size(),"no loops in bypass");
                wf.stop();
            }

            // One step up or down on a side street used to throw away the
            // whole gate detour, leaving a short estimate during a new search.
            for(int rise:new int[]{-1,1}){
                World curb=(x,y,z)->x==12&&z<=18?Cell.BLOCKED:y<1+(z<0?rise:0)?Cell.FLOOR:Cell.AIR;
                wf.origin=origin;wf.localAge=-200;
                wf.dest=new Place("curb","pin","Gate",goal,"","",List.of(),List.of(),List.of(),List.of());
                for(int i=0;i<100&&!wf.localComplete;i++){wf.age++;wf.guide(origin,curb,true);}
                check(wf.localComplete,"gate detour solved");
                var oldRoute=wf.path;
                var side=new Point(3.5,1+rise,-3.5);
                wf.age++;wf.guide(side,curb,true);
                check(wf.localComplete&&wf.search==null&&wf.path.getLast()==oldRoute.getLast(),"keep solved tail after curb sidestep");
                check(wf.localLine.getFirst().equals(side)&&wf.localLine.getLast().equals(goal),"full line through height change");
                check(Walk.checkedPrefix(curb,wf.path,wf.path.size())==wf.path,"legal steps to the gate");
                World wallSide=(x,y,z)->z==-1?Cell.BLOCKED:curb.at(x,y,z);
                check(Walk.follow(wallSide,oldRoute,Pos.of(side)).isEmpty(),"no elevated connection through a wall");
                wf.stop();
            }
            // The only exit from this pocket initially leads away from the pin.
            World pocket=(x,y,z)->y>=1&&(x==3&&Math.abs(z)<=10||x>=-9&&x<=3&&Math.abs(z)==10)
                ?Cell.BLOCKED:floor.at(x,y,z);
            wf.origin=origin;wf.localAge=-200;
            wf.dest=new Place("turn","pin","Exit",goal,"","",List.of(),List.of(),List.of(),List.of());
            for(int i=0;i<150&&!wf.localComplete;i++){wf.age++;wf.guide(origin,pocket,true);}
            check(wf.localComplete&&wf.path.stream().anyMatch(q->q.x()<=-10),"route backs out of U-shaped dead end");
            player=origin;
            for(int i=0;i<120&&!Routes.arrived(player,wf.dest);i++){
                wf.age++;wf.guide(player,pocket,true);
                check(wf.localComplete&&wf.localLine.size()>1,"retain detour even outside direct radius");
                player=wf.path.get(1).center();
            }
            check(Routes.arrived(player,wf.dest),"pocket exit arrives");
            wf.stop();

            // Lose the next chunk, retain only verified steps, then recover
            // without reselecting the destination once blocks return.
            wf.origin=origin;wf.localAge=-200;
            wf.dest=new Place("chunk","pin","Chunk",goal,"","",List.of(),List.of(),List.of(),List.of());
            for(int i=0;i<20&&!wf.localComplete;i++){wf.age++;wf.guide(origin,floor,true);}
            World missing=(x,y,z)->x>=16?Cell.BLOCKED:floor.at(x,y,z);
            player=new Point(10.5,1,.5);
            for(int i=0;i<5;i++){
                wf.age++;wf.guide(player,missing,true);
                check(wf.localLine.size()>1&&wf.localLine.stream().noneMatch(q->q.x()>=16),"keep loaded approach only");
            }
            for(int i=0;i<200&&!wf.localComplete;i++){wf.age++;wf.guide(player,floor,true);}
            check(wf.localComplete&&wf.path.getLast().center().equals(goal),"restore after chunk reload");
            wf.stop();
            check(wf.localLine.isEmpty()&&wf.path.isEmpty()&&wf.search==null,"clear previous trail");
        }finally{wf.worker.shutdownNow();Auctions.instance=null;}
    }
    static void searchPages(){
        Pos a=new Pos(-107,-24,-57);
        World flat=(x,y,z)->y<a.y()?Cell.FLOOR:Cell.AIR;
        for(int dx:new int[]{-1,1})for(int dz:new int[]{-1,1}){
            Pos edge=new Pos(a.x()+40*dx,a.y(),a.z()+40*dz);
            var path=new Walk(a.center(),edge.center());
            while(!path.advance(flat,1)){}
            check(path.reached&&path.path().size()==41&&path.path().getLast().equals(edge),"cost page boundary");
            for(int side=0;side<2;side++){
                int sx=a.x()+(side==0?dx:0),sz=a.z()+(side==1?dz:0);
                for(Cell cell:new Cell[]{Cell.AIR,Cell.LADDER,Cell.FLOOR,Cell.BLOCKED}){
                    World corner=(x,y,z)->x==sx&&z==sz&&y==a.y()?cell:flat.at(x,y,z);
                    Pos goal=new Pos(a.x()+dx,a.y(),a.z()+dz);
                    var search=new Walk(a.center(),goal.center());
                    while(!search.advance(corner,2)){}
                    var steps=search.path();
                    check(search.reached&&steps.size()==(cell==Cell.AIR?2:3),"diagonal shoulder "+cell);
                    check(Walk.checkedPrefix(corner,steps,steps.size())==steps,"every planned edge validates");
                }
            }
        }
    }
    static void run()throws Exception{
        check(Chart.mobRadius(1,false)==0&&!Chart.onBadge(0,0,0),"compact mob dots");
        for(int r:new int[]{9,11,13}){
            check(Chart.onBadge(0,0,r)&&Chart.onBadge(0,-r-5,r)&&Chart.onBadge(r-1,-r-5,r),"portrait and tip clickable");
            check(!Chart.onBadge(0,3,r)&&!Chart.onBadge(r+2,-r-5,r),"outside mob pin");
        }
        searchPages();
        routeGeometry();
        liveTrail();
        distantGate(55,52,4);
        distantGate(35,40,2);
        changingGate();
        var live=new Walk.LiveCells();
        int[] lookups={0};
        live.begin((x,y,z)->{lookups[0]++;return x<0?Cell.AIR:Cell.FLOOR;});
        check(live.at(-1,0,0)==Cell.AIR&&live.at(-1,0,0)==Cell.AIR&&lookups[0]==1,"deduplicate live samples");
        check(live.at(255,0,0)==Cell.FLOOR&&live.at(-1,0,0)==Cell.AIR,"live collision keys");
        live.begin((x,y,z)->Cell.BLOCKED);
        check(live.at(-1,0,0)==Cell.BLOCKED,"clear samples every tick");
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
        var walk=new Walk(pos.center(),pos.center());
        int[] reads={0};
        var cells=Cell.values();
        World patterned=(x,y,z)->cells[Math.floorMod(x*11+y*3-z, cells.length)];
        World sampled=walk.cache((x,y,z)->{reads[0]++;return patterned.at(x,y,z);});
        for(int pass=0;pass<2;pass++){
            for(int x=-43;x<=43;x+=7)for(int y=-42;y<=44;y+=7)for(int z=-43;z<=43;z+=7)
                check(sampled.at(x,y,z)==patterned.at(x,y,z),"collision section "+pass);
            check(reads[0]==13*13*13,"one read per block across search slices");
        }
        check(sampled.at(-100,200,2)==patterned.at(-100,200,2),"out of search bounds");
        Point far=new Point(512.5,1,.5),from=pos.center();
        for(int leg=0;leg<32&&!from.equals(far);leg++){
            var target=Walk.waypoint(from,far,List.of(),0);
            var walking=Walk.leg(from,target,far,flat);
            check(target.dist(from)<=Walk.DIRECT,"bounded local target");
            check(walking.intermediate==(from.dist(far)>Walk.DIRECT),"distant leg vs final goal");
            boolean done=walking.advance(flat,8);
            check(walking.path().size()>2,"first budget provides walking steps");
            if(!done)check(walking.advance(flat,32),"short rolling search");
            var segment=walking.path();
            check(walking.reached&&segment.size()>10,"continuous distant trail");
            for(int i=1;i<segment.size();i++)check(Walk.valid(flat,segment.get(i-1),segment.get(i)),"walkable leg");
            from=segment.getLast().center();
        }
        check(from.equals(far),"512 block journey without atlas");
        var turn=new ArrayList<Point>();
        for(int i=0;i<41;i++)turn.add(new Point(.5,25,.5+i*2));
        var waypoint=Walk.waypoint(pos.center(),far,turn,0);
        check(waypoint.equals(new Point(.5,1,26.5)),"follow atlas bend without chasing roof");
        var underRoof=Walk.leg(pos.center(),waypoint,far,flat);
        check(underRoof.advance(flat,32)&&underRoof.reached,"first leg under roof");
        check(Walk.waypoint(pos.center(),new Point(27.5,-14,.5),turn,0).y()==-14,"nearby final floor retained");
        var stairs=new ArrayList<Point>();
        for(int i=0;i<55;i++)stairs.add(new Point(i+.5,1+i/2,.5));
        check(Marker.visibleSteps(stairs)==49,"keep projecting stairs beyond old height cutoff");
        check(!Marker.connects(stairs.getFirst(),turn.getFirst())&&!Marker.connects(from,pos.center()),"no cliff or disconnected atlas joins");
        check(Marker.connects(stairs.getFirst(),stairs.get(3)),"small surface join");
        for(int side:new int[]{0,1}){
            World corner=(x,y,z)->x==side&&z==1-side&&y>0?Cell.BLOCKED:flat.at(x,y,z);
            check(Walk.step(corner,pos,1,1)==null,"diagonal wall");
        }
        check(!Walk.valid(flat,pos,new Pos(1,3,0))&&!Walk.valid(flat,pos,new Pos(3,3,0)),"reject a two-block rise or invalid stride");
        World half=(x,y,z)->y==0?Cell.HALF:Cell.AIR;
        check(Walk.standing(half,new Point(.5,.5,.5)).equals(pos)&&pos.surface(half).y()==.5,"half slabs");
        World carpet=(x,y,z)->y==0?Cell.COVER:Cell.AIR;
        check(Walk.standing(carpet,new Point(.5,.0625,.5)).equals(pos),"carpet");
        World shaft=(x,y,z)->{
            if(z!=0||x<0||x>5||y<0)return Cell.BLOCKED;
            if(x==5&&y>=1&&y<16)return Cell.LADDER;
            if(y==0||y==15&&x!=5)return Cell.FLOOR;
            return Cell.AIR;
        };
        Point high=new Point(.5,16,.5),low=new Point(.5,1,.5);
        for(var start:List.of(high,low)){
            Point goal=start==low?high:low;
            Walk vertical=new Walk(start,goal,shaft);
            while(!vertical.advance(shaft,8)){}
            var r=vertical.path();
            check(vertical.reached&&r.size()>=24&&r.stream().filter(v->v.x()==5).count()>=14&&r.getLast().equals(Pos.of(goal)),"15 block ladder detour");
            int rung=Marker.ladderIndex(r);
            check(Marker.visibleSteps(r.stream().map(Pos::center).toList())==rung+4,"stop line inside shaft");
            check(rung>=4&&rung<=5&&r.get(rung).x()==5,"ladder cue marks entrance");
            check(Marker.ladderIndex(r.subList(rung,r.size()))==0,"climbing prompt");
            check(Walk.follow(shaft,r,r.getFirst())==r,"reuse stationary route");
            check(Walk.instruction(shaft,r).startsWith(start==high?"Ladder down":"Ladder up"),"ladder direction");
            for(int i=0;i<r.size()-1;i++){
                check(Walk.valid(shaft,r.get(i),r.get(i+1)),"ladder route remains valid");
                check(Walk.follow(shaft,r,r.get(i)).size()==r.size()-i,"same XZ on different floors");
            }
            World missing=(x,y,z)->x==5&&y==8?Cell.BLOCKED:shaft.at(x,y,z);
            check(Walk.climb(missing,new Pos(5,9,0),-1)==null,"blocked ladder step");
            check(Walk.checkedPrefix(missing,r,r.size()).size()<r.size(),"broken rung invalidates old route");
        }
        // A detour from a stale or partially unloaded trail must respect live
        // collision information even when the original search reached its goal.
        var straight=new Walk(pos.center(),new Point(22.5,1,.5));
        while(!straight.advance(flat,8)){}
        var steps=straight.path();
        var drift=new Pos(5,1,2);
        var joined=Walk.follow(flat,steps,drift);
        check(!joined.isEmpty()&&joined.getFirst().equals(drift)&&joined.getLast().equals(steps.getLast()),"two block sidestep rejoins");
        check(Walk.checkedPrefix(flat,joined,joined.size())==joined,"all connector edges checked");
        World partition=(x,y,z)->z==1&&y>0?Cell.BLOCKED:flat.at(x,y,z);
        check(Walk.follow(partition,steps,drift).isEmpty(),"no connector through wall");
        check(Walk.follow(flat,steps,new Pos(5,6,2)).isEmpty(),"no rejoin across floors");
        World changed=(x,y,z)->x==4&&z==0&&y>=1?Cell.BLOCKED:flat.at(x,y,z);
        var safe=Walk.checkedPrefix(changed,steps,12);
        check(safe.size()==4&&safe.getLast().x()==3,"keep only clear approach after world change");
        check(Walk.maintain(flat,steps,12)==steps,"unchanged trail is reused");
        World sealed=(x,y,z)->x==4?Cell.BLOCKED:flat.at(x,y,z);
        check(Walk.maintain(sealed,steps,12).equals(safe),"never splice across a closed wall");
        World second=(x,y,z)->x==9?Cell.BLOCKED:changed.at(x,y,z);
        check(Walk.maintain(second,steps,12).equals(safe),"recheck the bypass beyond the first obstacle");
        // The shortest path to the rejoin point (4,0) already passes
        // through the next step (3,0). Do not send the player out and back.
        var bend=List.of(pos,new Pos(0,1,1),new Pos(0,1,2),new Pos(1,1,2),new Pos(2,1,2),
            new Pos(3,1,2),new Pos(4,1,2),new Pos(4,1,1),new Pos(4,1,0),new Pos(3,1,0),new Pos(3,1,-1));
        World cornerCut=(x,y,z)->x==0&&z==2?Cell.BLOCKED:flat.at(x,y,z);
        var cut=Walk.maintain(cornerCut,bend,12);
        check(cut.size()==5&&cut.getLast().equals(bend.getLast())&&Walk.checkedPrefix(cornerCut,cut,12)==cut,"rejoin on first contact");
        var repair=new Walk(pos.center(),steps.getLast().center());
        while(!repair.advance(changed,8)){}
        var detour=repair.path();
        check(repair.reached&&Walk.checkedPrefix(changed,detour,detour.size())==detour,"repair goes around changed block");
        var blocked=new Walk(pos.center(),new Point(4.5,1,.5));
        check(blocked.advance(changed,8)&&blocked.reached,"reach solid pin without exhausting search");
        var stop=blocked.path().getLast();
        check(stop.x()!=4&&Routes.distance(stop.surface(changed),blocked.target)<=2,"collision-free arrival by solid pin");
        World unloaded=(x,y,z)->x>=7?Cell.BLOCKED:flat.at(x,y,z);
        var frontier=Walk.checkedPrefix(unloaded,steps,12);
        check(frontier.size()==7&&frontier.getLast().x()==6,"end before unloaded chunk");
        check(Walk.checkedPrefix(flat,steps,12)==steps,"reuse when clear");
        World trench=(x,y,z)->y==(x==1?-2:0)?Cell.FLOOR:Cell.AIR;
        check(Walk.valid(trench,pos,new Pos(2,1,0)),"one block gap");
        for(Cell bad:List.of(Cell.BLOCKED,Cell.AIR,Cell.WATER)){
            World drop=(x,y,z)->x==1&&y<1?bad:flat.at(x,y,z);
            check(Walk.jump(drop,pos,1,0)==null,"no unknown or dangerous jumps");
        }
        check(Walk.jump((x,y,z)->x==1&&y==3?Cell.BLOCKED:trench.at(x,y,z),pos,1,0)==null,"low ceiling");
        World ledge=(x,y,z)->x==1&&y==1?Cell.FLOOR:flat.at(x,y,z);
        check(Walk.valid(ledge,pos,new Pos(1,2,0)),"one block up");
        check(Walk.step((x,y,z)->x==0&&y==3?Cell.FLOOR:ledge.at(x,y,z),pos,1,0)==null,"jump headroom");
        World pool=(x,y,z)->x==1&&y==0?Cell.WATER:x==1&&y== -1?Cell.FLOOR:flat.at(x,y,z);
        check(Walk.valid(pool,pos,new Pos(1,1,0)),"shallow water with bottom");
        check(!Walk.valid((x,y,z)->x==1&&y<1?Cell.WATER:flat.at(x,y,z),pos,new Pos(1,1,0)),"deep pool");
        Walk diag=new Walk(pos.center(),new Point(12.5,1,12.5));
        while(!diag.advance(flat,8)){}
        check(diag.path().size()==13,"open diagonal");
        var route=diag.path().stream().map(Pos::center).toList();
        check(Chart.joinIndex(route,1,new Point(9.4,1,9.5))==9,"handoff");
        var folder=Files.createTempDirectory("wf-align");
        var map=new DetailMap(folder);
        var ground=new Ground();map.load(ground);
        var atlas=new Atlas();
        var spawn=atlas.all.get("warp:spawn").p();
        var w15=atlas.all.get("W15").p();
        var guide=ground.route(spawn,w15);
        ground.route(w15,spawn);
        Thread.currentThread().interrupt();
        check(ground.route(spawn,w15).isEmpty()&&Thread.interrupted(),"cancel surface routing");
        check(guide.equals(ground.route(spawn,w15)),"surface search reuse after cancellation and reverse");
        var first=Walk.waypoint(spawn,w15,guide,0);
        check(!guide.isEmpty()&&guide.contains(first)&&first.dist(spawn)>=26&&first.dist(spawn)<=28,"Wardenfall to W15 first surface leg");
        System.out.println("Wardenfall to W15 surface samples="+guide.size()+", first leg="+first.coords());
        var view=Relief.view(true);
        for(int x:new int[]{0,17,Ground.W-2,Ground.W-1})for(int z:new int[]{0,35,Ground.H-2,Ground.H-1})
            check(view.centerHeight(x,z)==view.surface(Ground.X+x*2+1,Ground.Z+z*2+1),"grid height including border");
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
        var viewport=new Chart(0,0,412,275,0,0,4,view,map,500000000L);
        var visible=new DetailMap.Key(0,0,true);
        map.cache.put(visible,new DetailMap.Cached(null,0));
        viewport.projectedY(x+.5,z+.5);
        check(map.cache.firstEntry().getKey().equals(key),"offscreen projections do not evict visible tiles");
        check(map.visibleTile(key)!=null&&map.cache.lastEntry().getKey().equals(key),"drawing promotes the tile");
        map.cache.clear();
        check(viewport.projectedY(x+.5,z+.5)==baked,"discarded tiles stop affecting projection");
        map.cache.put(key,new DetailMap.Cached(null,viewport.now()));
        check(viewport.projectedY(x+.5,z+.5)==baked,"reloaded tile starts at zero opacity");
        map.cache.put(key,new DetailMap.Cached(null,0));
        check(Math.abs(viewport.projectedY(x+.5,z+.5)-fine)<1e-6,"same key sees replacement tile");
        // A near tile can outlive the medium one after panning. Its opacity
        // and the pin height must track each other in both zoom directions.
        for(int width:new int[]{600,1920,3840})for(int direction:new int[]{1,-1}){
            double previous=direction==1?0:1;
            for(int n=0;n<=850;n++){
                double zoom=direction==1?.5+n/100.:9-n/100.;
                var c=new Chart(0,0,width,width*9/16,0,0,zoom,view,map,viewport.now());
                double alpha=c.closeWeight(),step=(alpha-previous)*direction;
                check(step>=0&&step<.02,"smooth near texture threshold");
                check(Math.abs(c.projectedY(x+.5,z+.5)-(baked+(fine-baked)*alpha))<1e-6,"near-only pin registration");
                previous=alpha;
            }
            check(previous==(direction==1?1:0),"near zoom endpoints");
        }
        var blend=new Chart(0,0,600,360,0,0,3.55,view,map,viewport.now());
        map.cache.put(key,new DetailMap.Cached(null,blend.now()-120_000_000L));
        check(Math.abs(blend.projectedY(x+.5,z+.5)-(baked+(fine-baked)*.25))<1e-6,"tile age and zoom combined");
        map.cache.put(key,new DetailMap.Cached(null,0));
        Point center=ground.center(i);
        int chunkKey=(x-Ground.X)/16+203*((z-Ground.Z)/16);
        int[] replacement=new int[256];
        replacement[((int)center.x()&15)+16*((int)center.z()&15)]=DetailMap.pack(ground.y(i)+3,0x44aaff);
        map.chunks.put(chunkKey,replacement);
        double adjusted=view.v(center)-.52*3;
        var centerKey=new DetailMap.Key((int)Math.floor(view.u(center)/96),(int)Math.floor(adjusted/96),true);
        map.cache.put(centerKey,new DetailMap.Cached(null,0));
        check(Math.abs(viewport.projectedY(center.x(),center.z())-adjusted)<1e-6,"local grid centre override");
        map.chunks.remove(chunkKey);
        check(viewport.projectedY(center.x(),center.z())==view.v(center),"public grid centre restored");
        surfaceEdges(ground);
        nearbyGate(folder,ground);
        Files.delete(folder);
        var scan=new Auctions(null);check(!scan.enabled()&&!scan.manual&&!scan.running,"paused on start");
        scan.toggle();check(scan.manual&&scan.enabled(),"manual opt-in");
        scan.toggle();check(!scan.enabled()&&!scan.manual,"cancel");
        System.out.println("Solid line clipping, corners, slabs, handoff, 900 zoom steps and default pause passed.");
    }
}
