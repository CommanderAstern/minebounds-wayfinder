package wayfinder;
import wayfinder.Atlas.*;
import net.minecraft.world.phys.Vec3;
import wayfinder.Walk.*;
import java.util.*;
import java.nio.file.*;
import java.io.*;
import java.util.zip.*;

class Verify {
    static void check(boolean pass,String s){if(!pass)throw new AssertionError(s);}
    public static void main(String[] args)throws Exception{
        for(long n:new long[]{0,1,-5,999,1000,-1000,12345678,999999999999L,Long.MIN_VALUE,Long.MAX_VALUE})
            check(Book.fmt(n).equals(String.format(Locale.US,"%,d",n)),"grouped counter "+n);
        StatsTest.run();
        CodexTest.run();
        JournalTest.run();
        AtlasMarketTest.run();
        EchoMineTest.run();
        ExtrasTest.run();
        GuidanceTest.run();
        MarkerTest.main(args);
        var press=new net.minecraft.client.input.MouseButtonEvent(50,60,
          new net.minecraft.client.input.MouseButtonInfo(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT,0));
        check(press.buttonInfo().isLeftMouse()&&press.x()==50&&press.y()==60,"Minecraft pointer event");
        check(Plushies.identified("minecraft:paper","minecraft:paper",1361f,"Fossil Dragon Plushie"),"model");
        check(!Plushies.identified("minecraft:paper","minecraft:paper",1361f,"Paper"),"unrelated item");
        check(!Plushies.identified("minecraft:paper","minecraft:paper",1360f,"Fossil Dragon Plushie"),"unrelated number");
        var pin=new Plushies.Pin(146,115,339);
        var eye=new Vec3(146.5,115.5,336);
        check(Plushies.alongRay(eye,new Vec3(0,0,1),4,pin)<4,"click");
        check(!Double.isFinite(Plushies.alongRay(eye,new Vec3(0,0,1),2,pin)),"obstruction");
        check(!Double.isFinite(Plushies.alongRay(eye,new Vec3(1,0,0),5,pin)),"miss");
        var folder=Files.createTempDirectory("wf-check");
        for(int old=1;old<=4;old++){
            Files.writeString(folder.resolve("settings.properties"),"ahDelay="+old);
            var migrated=new Prefs(folder);
            int preset=migrated.num("ahPageDelay",1,5);
            check(Auctions.DELAYS[preset-1]==new int[]{600,2500,3000,5000}[old-1],"AH timing migration");
        }
        Files.delete(folder.resolve("settings.properties"));
        Prefs cfg=new Prefs(folder);
        check(!cfg.on("lowPower"),"full quality by default");
        cfg.toggle("lowPower");
        check(new Prefs(folder).on("lowPower")&&cfg.on("motion"),"low power retains map motion setting");
        cfg.toggle("lowPower");
        check(!cfg.on("ahAllPages")&&new Auctions(null).refresh(),"fresh install defaults to one response");
        check(!cfg.on("rankaOnly")&&cfg.on("ahSummary"),"mute opt-in and scan summary defaults");
        check(Wayfinder.memberChat("ABC \ua8f6 \ue154\ua8eb [Player head] Player: hi"),"member glyph");
        check(Wayfinder.memberChat("[MEMBER] Name: test"),"badge");
        check(!Wayfinder.memberChat("\ua8f6 \ue154\ua8ee [Player head] Name: member hi"),"higher rank");
        check(!Wayfinder.memberChat("Name: [MEMBER] Someone: hey")&&!Wayfinder.memberChat("Member joined"),"ordinary text");
        var quest=new Journal.Quest("Test",42,485,750,1,1,100,Map.of());
        check(quest.total()==585&&quest.progress()==485,"one unit per local break");
        check(quest.read(570,3).total()==570,"exact sync clears estimate");
        var calibration=new Journal(null);
        var checks=new QuestSync(null);
        checks.routes.put("Test",new QuestSync.Route(List.of(),42,750));
        calibration.data.quests.put("Test",quest.read(741,4));
        for(int i=0;i<8;i++)calibration.mined();
        checks.toggle();
        check(checks.pending(calibration,Long.MAX_VALUE)==null,"no timed checks below goal");
        calibration.mined();
        check("Test".equals(checks.pending(calibration,100)),"check on final break");
        calibration.pendingGoals.remove("Test");
        for(int i=0;i<100;i++)calibration.mined();
        check(checks.pending(calibration,Long.MAX_VALUE)==null,"one attempt per crossing");
        calibration.data.quests.put("Test",quest.read(748,5));
        calibration.mined();
        check(checks.pending(calibration,Long.MAX_VALUE)==null,"mine the remaining amount");
        calibration.mined();
        checks.nextAllowed=30000;
        check(checks.pending(calibration,29999)==null&&"Test".equals(checks.pending(calibration,30000)),"space out separate checks");
        calibration.data.quests.put("Test",quest.read(750,6));
        calibration.mined();
        check(checks.pending(calibration,Long.MAX_VALUE)==null&&!checks.canCheck(calibration.data.quests.get("Test")),"stop on confirmed goal");
        var sample=new Journal(folder.resolve("trend.json"));
        long then=900000;
        var current=List.of(new Journal.Offer("Stone",2,100,1,1,false,"seen",then),
            new Journal.Offer("Stone",1,100,2,1,false,"seen",then),
            new Journal.Offer("Stone",1,900,3,1,true,"listed",then));
        sample.recordOffers(current,then);sample.recordOffers(current,then);
        sample.recordOffers(List.of(new Journal.Offer("Stone",2,100,1,1,false,"seen",then+1800)),then+1800);
        var graph=PriceTrend.graph(sample.data,"Stone",then+1800,0);
        check(graph.points()[21].mean()==75&&graph.points()[21].count()==2&&graph.points()[22]==null&&graph.points()[23].mean()==50,"means, gaps and rescans");
        check(PriceTrend.graph(sample.data,"Stone",then+1800,1).points()[23].count()==3,"hourly rollup");
        sample.flush(Runnable::run);
        var loaded=new Journal(sample.file);
        check(PriceTrend.graph(loaded.data,"Stone",then+1800,2).points()[27].mean()==200.0/3,"trend persistence");
        loaded.simulate(true);loaded.simulate(false);
        check(loaded.demo.contains("TEST")&&!loaded.dirty&&loaded.data.history.size()==3,"preview isolation");
        var writes=new ArrayDeque<Runnable>();
        loaded.dirty=true;loaded.flush(writes::add);
        // Touch both a historical and the latest window before either save runs.
        var late=new Journal.Offer("Stone",1,25,4,1,false,"seen",then);
        var recent=new Journal.Offer("Coal",1,70,5,1,false,"seen",then+1800);
        loaded.recordOffers(List.of(late,recent),then+1800);
        loaded.flush(writes::add);
        PriceTrend.add(loaded.data,late);
        PriceTrend.trim(loaded.data,then+604800+1800);
        writes.remove().run();
        var firstSave=new Journal(sample.file).data.prices;
        check(firstSave.get(then).get("Stone").count()==2&&!firstSave.get(then+1800).containsKey("Coal"),"queued prices isolated");
        writes.remove().run();
        var secondSave=new Journal(sample.file).data.prices;
        check(secondSave.get(then).get("Stone").count()==3&&secondSave.get(then+1800).get("Coal").mean()==70,"late prices saved");
        check(!Files.readString(sample.file).contains("sharedWindows"),"snapshot state stays local");
        check(loaded.data.prices.isEmpty(),"expire old windows");
        Files.delete(sample.file);
        System.out.println("Price windows, duplicates, persistence, alert demos and member badge checks passed.");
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
        String oldGrotto="Lakeside Grotto\t2026-12-21T20:00:00+00:00\t18000\t0";
        var grotto=cfg.mines.stream().filter(m->m.name().equals("Lakeside Grotto")).findFirst().orElseThrow();
        check(grotto.duration()==1800&&grotto.cycle()==18000,"Grotto has a 30-minute open window");
        check(Prefs.parse(List.of(oldGrotto)).getFirst().equals(grotto),"upgrade copied Grotto schedule");
        check(Prefs.parse(List.of(oldGrotto.replace("20:00","21:00"))).getFirst().duration()==0,"honor custom schedule");
        long opening=grotto.epoch()+23L*grotto.cycle();
        check(TimerStrip.time(grotto.read(opening)).full().equals("Open 30m 00s"),"Grotto opening");
        check(TimerStrip.time(grotto.read(opening+1020)).compact().equals("Open 13m 00s"),"Grotto past first minute");
        check(grotto.read(opening+1799).seconds()==1&&grotto.read(opening+1799).open(),"last open second");
        check(!grotto.read(opening+1800).open()&&grotto.read(opening+1800).seconds()==16200,"Grotto closes on time");
        for(var m:cfg.mines){
            boolean nineHours=m.name().equals("Depths of Despair")||m.name().equals("Warden's Sanctum");
            check(m.duration()==1800&&m.cycle()==(nineHours?32400:18000),"opening schedule "+m.name());
        }
        for(String legacy:List.of("Depths of Despair\t2026-12-22T02:00:00+00:00\t18000\t1800",
                                  "Warden's Sanctum\t2026-12-22T06:30:00+00:00\t18000\t1800")){
            var mine=Prefs.parse(List.of(legacy)).getFirst();
            check(cfg.mines.contains(mine),"upgrade copied schedule "+mine.name());
            var custom=Prefs.parse(List.of(legacy.replace("2026-12-22","2026-12-23"))).getFirst();
            check(custom.cycle()==18000,"keep custom schedule "+mine.name());
            long sync=mine.epoch()+300;
            cfg.align(mine,sync);
            var synced=new Prefs(folder);
            var afterFive=synced.reading(mine,sync+18000);
            check(!afterFive.open()&&afterFive.seconds()==14400,"no false five-hour opening "+mine.name());
            var next=synced.reading(mine,sync+32400);
            check(next.open()&&next.seconds()==1800&&!synced.reading(mine,sync+34200).open(),"synced nine-hour cycle "+mine.name());
            cfg.restore(mine);
        }
        var clock=cfg.mines.getFirst();
        long observed=clock.epoch()+9000;
        cfg.align(clock,observed);
        var fresh=new Prefs(folder);
        check(fresh.reading(clock,observed).open()&&fresh.custom(clock),"in-game sync");
        fresh.restore(clock);check(!new Prefs(folder).reading(clock,observed).open(),"reset schedule");
        cfg.restore(clock);
        check(cfg.allTimers()&&cfg.timerCount()==6,"default all mine timers");
        cfg.toggle(cfg.mines.getFirst().key());cfg.toggle("done.W25");cfg.set("rows",4);
        Prefs reload=new Prefs(folder);
        check(reload.clocks(0).size()==5&&reload.on("done.W25")&&reload.num("rows",2,6)==4,"persistence");
        check(!reload.allTimers()&&reload.timerCount()==4,"preserve legacy display limit");
        reload.set("timerAll",true);
        check(new Prefs(folder).allTimers()&&reload.timerCount()==6&&reload.clocks(0).size()==5,"all respects disabled mines");
        reload.set("timerAll",false);
        check(reload.timerCount()==4,"restore saved display limit");
        check(reload.on("nearby")&&!reload.on("done.W12"),"new player");
        check(a.all.size()==386,"catalogue");
        for(int i=1;i<=30;i++)check(a.all.containsKey("W"+i),"skull");
        for(char c='A';c<='Z';c++)check(a.lookup("mine",""+c,spawn).getFirst().type().equals("Mine "+c),"mine "+c);
        Point s=new Point(.5,0,.5),t=new Point(6.5,0,.5);
        Walk walk=new Walk(s,t);
        World test=(x,y,z)->(x==2&&z==0)?Cell.BLOCKED:y<0?Cell.FLOOR:Cell.AIR;
        while(!walk.advance(test,4)){}
        var path=walk.path();
        check(path.size()==7&&path.getLast().equals(Pos.of(t)),"detour");
        check(Walk.step((x,y,z)->Cell.AIR,Pos.of(s),1,0)==null,"cliff");
        check(Walk.step((x,y,z)->y==1?Cell.BLOCKED:Cell.AIR,Pos.of(s),1,0)==null,"head");
        check(cfg.on("relief"),"default tilted");
        Relief projection=Relief.view(true);
        check(projection.tilted()&&!Relief.FLAT.tilted(),"load relief");
        check(Math.abs(projection.u(100,0)-80)<1e-6&&Math.abs(projection.u(0,100)+60)<1e-6,"compass axes");
        check(Math.abs(projection.yaw(Math.PI)-Math.atan2(.6,.48))<1e-6,"north");
        var bounds=new Relief.Bounds(projection);
        for(Place poi:a.all.values()){
            double u=projection.u(poi.p()),v=projection.v(poi.p());
            check(u>=Relief.X&&u<Relief.X+Relief.W&&v>=Relief.Y&&v<Relief.Y+Relief.H,"world extents "+poi.name());
            check(Relief.FLAT.u(poi.p())==poi.p().x()&&Relief.FLAT.v(poi.p())==poi.p().z(),"flat map");
            if(poi.layer().equals("skull")){
                check(u>Relief.DX&&u<Relief.DX+Relief.DW&&v>Relief.DY&&v<Relief.DY+Relief.DH,"Wardenfall extent");
                bounds.add(poi.p());
            }
        }
        check(bounds.scale(400,200)>0,"scale");
        try(var in=new java.io.DataInputStream(new java.util.zip.GZIPInputStream(Verify.class.getResourceAsStream("/wf-relief.gz")))){
            for(int i=0;i<Ground.N;i++){
                int height=in.readShort();
                if(i%47==0&&height>-64&&i%Ground.W<Ground.W-1&&i/Ground.W<Ground.H-1){
                    double x=Ground.X+2*(i%Ground.W)+1,z=Ground.Z+2*(i/Ground.W)+1;
                    check(projection.surface(x,z)==height,"height registration");
                    check(Math.abs(projection.v(x,z)-(.36*x+.48*z-.52*(height-96)))<.001,"projected sample");
                }
            }
            check(in.read()==-1,"projection length");
        }
        System.out.println("2.5D height alignment, orientation, all 386 destinations and flat mode passed.");
        Routes routes=new Routes(a);
        check(routes.mines.size()==45&&routes.camps.size()==272,"catalogue count");
        check(routes.camps.stream().map(Place::name).distinct().count()==89,"mob types");
        var pits=a.lookup("block","Cobalt",spawn);
        check(pits.size()==7&&pits.stream().allMatch(Deadlands::pit),"all possible Cobalt pits");
        check(pits.stream().map(Place::p).distinct().count()==7,"distinct PvP sites");
        var pitIndex=new MapIndex(a,routes);
        for(var pool:Deadlands.POOLS){
            var found=pitIndex.search(MapIndex.MINES,pool.title(),spawn);
            check(found.size()==7&&found.containsAll(pits),"Codex map search "+pool.title());
            check(Deadlands.POOLS.get(Deadlands.variant(pool.title()))==pool,"matching PvP block list");
        }
        check(Deadlands.variant("Cobalt")==2&&Deadlands.variant("emerald ore")==1,"ore search selects variant");
        check(Deadlands.POSSIBLE.size()==20&&Deadlands.POOLS.get(0).ores().size()==10&&
            Deadlands.POOLS.get(1).ores().size()==8&&Deadlands.POOLS.get(2).ores().size()==8,"PvP block tables");
        for(int width:new int[]{162,224,330,460,600,1000})for(int room=56;room<=480;room++){
            var grid=Deadlands.layout(width,room);
            int rows=grid.per()/grid.cols();
            check(rows>0&&(grid.hint()?51:37)+rows*grid.pitch()<=room,"PvP panel bounds");
            for(var pool:Deadlands.POOLS){
                int items=pool.ores().size();
                check(Math.ceilDiv(items,grid.per())*grid.per()>=items,"all PvP blocks reachable");
            }
        }
        check(Deadlands.remaining(1799)==1&&Deadlands.remaining(1800)==1800&&Deadlands.remaining(3600)==1800,"half-hour redraw");
        check(routes.parse("Deadlands to Pit 7",spawn).to().p().equals(new Point(-1628,61,-382)),"PvP alias from gate");
        var ab=routes.parse("A to B",spawn);
        check(ab.from().type().equals("Mine A")&&ab.to().type().equals("Mine B"),"A to B");
        check(ab.needsStart(spawn)&&!ab.needsStart(ab.from().p()),"start auto advance");
        Point first=ab.from().p();
        check(ab.needsStart(new Point(first.x(),first.y()+12,first.z())),"different floor");
        check(routes.parse("A to A",spawn)==null&&routes.parse("A to fake",spawn)==null,"reject invalid");
        var elk=routes.parse("Mine A to mob Crystal Elk",spawn);
        check(elk.to().name().equals("Crystal Elk")&&Routes.mob(elk.to()),"mob label");
        check(routes.parse("Lakeside Grotto to Warden's Sanctum",spawn)!=null,"special mines");
        check(routes.parse("Here to Crystal Elk",spawn).from()==null,"here to mob");
        var names=routes.camps.stream().map(Place::name).distinct().toList();
        int pairs=0,mobPairs=0;
        for(Place mine:routes.mines){
            for(Place goal:routes.mines)if(goal!=mine){
                var trip=routes.parse(Routes.shortName(mine)+" to "+Routes.shortName(goal),spawn);
                check(trip!=null&&trip.from()==mine&&trip.to()==goal,"mine pair "+mine.name()+" -> "+goal.name());pairs++;
            }
            for(String name:names){
                Place near=routes.resolveMob(name,mine.p());
                check(near!=null&&near.name().equals(name),"species "+name);
                for(Place camp:routes.camps)if(camp.name().equals(name))
                    check(mine.p().dist(near.p())<=mine.p().dist(camp.p()),"nearest camp");
                mobPairs++;
            }
        }
        System.out.println("Resolved "+pairs+" mine pairs and "+mobPairs+" nearest mob camp queries.");
        var survey=new Survey(folder,null);Ground g=survey.ground();
        int key=115+91*203;short[] values=new short[64];
        for(int j=0;j<64;j++)values[j]=(short)(1+g.y(115*8+j%8+(91*8+j/8)*Ground.W));
        check(survey.merge(key,values),"height patch");
        int[] surface=new int[256];
        for(int n=0;n<surface.length;n++)surface[n]=DetailMap.pack(n+80,n*0x10203);
        survey.detail.chunks.put(key,surface);survey.detail.changes++;
        survey.dirty++;survey.flush();
        // The previous readers consume individual big-endian values. Verify
        // both files independently so a matching codec error cannot hide.
        try(var in=new DataInputStream(new GZIPInputStream(Files.newInputStream(survey.file)))){
            check(in.readInt()==0x57463131&&in.readInt()==1&&in.readInt()==key,"survey header");
            for(short h:values)check(in.readShort()==h,"legacy height reader");
            check(in.read()==-1,"survey trailer");
        }
        try(var in=new DataInputStream(new GZIPInputStream(Files.newInputStream(survey.detail.file)))){
            check(in.readInt()==0x57463231&&in.readInt()==1&&in.readInt()==key,"surface header");
            for(int pixel:surface)check(in.readInt()==pixel,"legacy surface reader");
            check(in.read()==-1,"surface trailer");
        }
        // A truncated second record must not inherit bytes from the first.
        try(var out=new DataOutputStream(new GZIPOutputStream(Files.newOutputStream(survey.file)))){
            out.writeInt(0x57463131);out.writeInt(2);out.writeInt(key);
            for(short h:values)out.writeShort(h);
            out.writeInt(key+1);out.writeShort(20);
        }
        var survey2=new Survey(folder,null);survey2.ground();
        check(Arrays.equals(values,survey2.tiles.get(key))&&survey2.tiles.size()==1&&!survey2.error.isEmpty(),"partial survey recovery");
        check(Arrays.equals(surface,survey2.detail.chunks.get(key)),"surface cache");
        Files.delete(survey.detail.file);
        System.out.println("Settings, map cache, local collision, countdown and POI checks passed.");
        Map<String,Integer> rough=new HashMap<>(),success=new HashMap<>(),counts=new HashMap<>();List<Long> ms=new ArrayList<>();
        g=new Ground();
        for(var trip:List.of(ab,elk)){
            var foot=routes.preview(trip.from().p(),trip.to(),g);
            System.out.println("Mine A to "+trip.to().name()+" / "+foot.caption());
            check(!foot.path().isEmpty()||foot.rough()&&foot.caption().contains("Bearing"),"walking route or bearing");
            if(!foot.path().isEmpty())check(foot.path().getLast().dist(trip.to().p())<=16,"walk endpoint");
            var goal=trip.to().p();
            check(Routes.arrived(new Point(goal.x()+2,goal.y(),goal.z()),trip.to()),"two-block arrival");
            check(!Routes.arrived(new Point(goal.x(),goal.y()+2.01,goal.z()),trip.to()),"different floor");
            check(!Routes.arrived(new Point(goal.x()+1.5,goal.y(),goal.z()+1.5),trip.to()),"diagonal outside radius");
            check(Routes.destination(trip.to()).contains(trip.to().name()),"target in pointer");
        }
        for(var p:a.all.values())if(List.of("mines","special","skull").contains(p.layer())){
            counts.merge(p.layer(),1,Integer::sum);
            long now=System.nanoTime();var route=g.route(spawn,p.p());
            ms.add((System.nanoTime()-now)/1000000);
            if(Deadlands.pit(p))check(!route.isEmpty(),"PvP surface route "+p.name());
            if(route.isEmpty()){
                var flights=a.flights(spawn,p.p());
                check(flights.size()>1,"flight fallback "+p.name());
                for(int i=1;i<flights.size();i++)check(flights.get(i-1).flights().contains(flights.get(i).id()),"connection");
                System.out.print(p.name()+" | ");continue;
            }
            check(route.getLast().dist(p.p())<17,"goal");
            success.merge(p.layer(),1,Integer::sum);if(g.approximate)rough.merge(p.layer(),1,Integer::sum);
        }
        check(success.get("skull")==30,"all skulls");
        check(success.get("mines")==26&&success.get("special")>=11,"surface fallback coverage");
        Collections.sort(ms);
        System.out.println("Approximate "+rough);System.out.println("\nSurface routes from Wardenfall "+success+" out of "+counts+" median="+ms.get(40)+"ms p95="+ms.get(ms.size()*95/100)+"ms");
        for(String f:List.of("timers.tsv","survey.gz","settings.properties"))Files.deleteIfExists(folder.resolve(f));Files.delete(folder);
    }
}

