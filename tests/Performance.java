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
        var wf=new Wayfinder();
        try{
            long[] reads={0};
            Walk.World flat=(x,y,z)->{
                reads[0]++;
                return y<1?Walk.Cell.FLOOR:Walk.Cell.AIR;
            };
            var origin=new Atlas.Point(.5,1,.5);
            var goal=new Atlas.Point(21.5,1,21.5);
            wf.origin=origin;wf.localAge=-200;
            wf.dest=new Atlas.Place("test","pin","Goal",goal,"","",List.of(),List.of(),List.of(),List.of());
            for(int i=0;i<100&&!wf.localComplete;i++){wf.age++;wf.guide(origin,flat,true);}
            Verify.check(wf.localComplete,"benchmark setup");
            measure("6000 guidance ticks",()->{
                reads[0]=0;
                long hash=1;
                for(int i=0;i<6000;i++){
                    var p=i%4==0?new Atlas.Point(.6,1,.5):origin;
                    wf.age++;wf.guide(p,flat,true);
                    hash=31*hash+wf.localLine.hashCode();
                }
                return hash;
            });
            System.out.println("Guidance collision reads per tick "+reads[0]/6000);
        }finally{wf.worker.shutdownNow();Auctions.instance=null;}
        var stroke=Stroke.begin(0,0,1920,1080);
        var random=new Random(47);
        for(int i=0;i<256;i++){
            float x=random.nextInt(200,1720),y=random.nextInt(200,880);
            stroke.line(x,y,x+random.nextInt(-180,181),y+random.nextInt(-180,181));
        }
        Verify.check(stroke.n==1024,"route segment setup");
        var pose=new org.joml.Matrix3x2fStack(4);
        var corner=new org.joml.Vector2f();
        measure("512000 route transforms",()->{
            double sum=0;
            for(int frame=0;frame<1000;frame++)for(int pass=0;pass<2;pass++){
                float width=pass==0?4.5f:1.82f;
                for(int i=0;i<stroke.n;i+=4){
                    pose.pushMatrix();
                    stroke.transform(pose,i,width);
                    pose.transformPosition(64,4,corner);
                    sum+=corner.x+corner.y;
                    pose.popMatrix();
                }
            }
            return Math.round(sum/1000);
        });
        measure("30000 counters",()->{
            long hash=1;
            for(int i=0;i<30000;i++)hash=31*hash+Book.fmt(i*30303L).hashCode();
            return hash;
        });
        // Minecraft's text splitter with deterministic advances. No GPU or font pack required.
        var splitter=new net.minecraft.client.StringSplitter((cp,style)->cp=='i'?2:cp==' '?4:6);
        measure("2400 stats menu frames",()->{
            long hash=1;
            var s=new MiningStats();
            s.hud(StatsTest.hud(13,"500K"),1000);
            s.message("XP Info\nTotal XP: 365,000",1000);
            s.message("XP Info\nTotal XP: 366,000.25\nXP to next rank: 6,089.80",61000);
            for(int frame=0;frame<2400;frame++){
                long t=61000+frame*1000L/60;
                if(frame%30==0)s.hud(StatsTest.hud(13,(600+frame/30)+"K"),t);
                var table=s.table(t);
                hash=31*hash+table.totals().hashCode()+table.rates().hashCode()+table.badge().hashCode()+table.cost().hashCode();
            }
            return hash;
        });
        measure("12000 mutation frames",()->{
            long hash=1;
            var quests=new Journal.Quest[4];
            var slots=new UpgradeLayout.Labels[quests.length];
            Arrays.setAll(slots,i->new UpgradeLayout.Labels());
            for(int i=0;i<quests.length;i++)
                quests[i]=new Journal.Quest("Archaeologist "+i,75+i,23500,50000,1500,0,0,Map.of());
            // Four simultaneous upgrades, idle and then mining at twenty updates per second.
            for(int frame=0;frame<12000;frame++){
                int room=frame%1200<600?169:115;
                for(int i=0;i<quests.length;i++){
                    if(frame>=6000&&frame%3==0)quests[i]=quests[i].step();
                    var q=quests[i];
                    String state=frame%240<24&&i==0?"Checking":"";
                    var labels=slots[i];
                    labels.update(q,state,room,frame/60,splitter);
                    hash=31*hash+labels.levelWidth+labels.levels.hashCode()+labels.title.hashCode()+labels.progress.hashCode();
                }
            }
            return hash;
        });
        var mines=List.of("Depths of Despair","Lair of Anubis","Warden's Sanctum",
            "Lakeside Grotto","Oceanic Cavern","Magma Chamber").stream()
            .map(name->new Prefs.Mine(name,0,18000,1800)).toList();
        measure("12000 timer frames",()->{
            long hash=1;
            for(int t=0;t<200;t++){
                int second=t+1700;
                var clocks=mines.stream().map(m->m.read(second)).toList();
                int room=switch(t/50){case 0->1400;case 1->820;case 2->510;default->136;};
                var plan=TimerStrip.plan(clocks,6,room,270,true,true,s->(int)splitter.stringWidth(s),
                    (s,w)->splitter.plainHeadByWidth(s,w,net.minecraft.network.chat.Style.EMPTY));
                for(int frame=0;frame<60;frame++)for(var cell:plan.cells()){
                    int tx=plan.width()-6-cell.timeWidth();
                    hash=31*hash+cell.time().hashCode();hash=31*hash+tx;hash=31*hash+cell.label().hashCode();
                }
            }
            return hash;
        });
        var titles=List.of("Lynx Claws","Pet Kibble x6","\ue111\u1d20\u026a\u029f\u029f\u1d00\u0262\u1d07\u0280 \u1d04\u1d00\u0280\u1d05",
            "\ue119Elder\ue0ff Treasure Map","Rare Dragon Card x3","Gold Ore");
        var lore=List.of(List.of("\ue114Collector: \ua45b1,200"),List.of("Black Market: 50 gems"),
            List.of("MB01 - 07/67\ue119Rogue Banker: \ua45b2,000"),List.of("No sell value"),
            List.of("Gems: 60","Unsellable"),List.of("Collector: \ua45b6,700"));
        measure("7200 inventory tooltips",()->{
            long hash=1;
            for(int i=0;i<7200;i++){
                int k=i%titles.size();
                hash=31*hash+Resale.name(titles.get(k)).hashCode();
                var q=Resale.quote(lore.get(k),"",123);
                if(q!=null)hash=31*hash+q.unit()+q.vendor().hashCode();
            }
            return hash;
        });
        String dialog="BROWSE\nMY LISTINGS 1...\nSELL\nNEWEST\n1/28\n"+
            "1,240\ue111\ue114Pet Kibble \u00d72\nby Player - 3h ago\n".repeat(24);
        measure("500 AH pages field decoding",()->{
            long hash=1;
            for(int i=0;i<500;i++)hash=31*hash+Journal.fields(dialog).hashCode();
            return hash;
        });
        long epoch=100000;
        var quote=new Resale.Quote("Collector",2000,epoch,"",false);
        var listings=new ArrayList<Journal.Offer>();
        for(int i=0;i<20;i++)listings.add(new Journal.Offer("Pet Kibble",3,4000+257*i,i,1,
            false,i%6==0?"missing":"seen",epoch-3800-i,"Seller"+i));
        measure("1800 market frames",()->{
            long hash=1;
            var rows=new Menu.OfferRow[8];
            for(int frame=0;frame<1800;frame++){
                int first=frame/180,W=frame<900?350:220;
                for(int slot=0;slot<8;slot++){
                    var o=listings.get(first+slot);
                    boolean below=Resale.meetsMinimums(quote,o,5,100);
                    var line=Menu.OfferRow.prepare(rows[slot],o,quote,W,below,epoch+frame/60);
                    rows[slot]=line;
                    hash=31*hash+line.title().hashCode();hash=31*hash+line.tail().hashCode();
                }
            }
            return hash;
        });
        var index=new MapIndex(atlas,new Routes(atlas));
        var names=List.of("","m","mi","min","mine","mine a","cr","crys","crystal elk","skull","W25","iron");
        measure("120 map searches",()->{
            long hash=1;
            for(int i=0;i<10;i++)for(var q:names)
                for(var place:index.search(MapIndex.ALL,q,spawn))hash=31*hash+place.id().hashCode();
            return hash;
        });
        var book=new Codex();
        var font=CodexTest.testFont(splitter);
        var descriptions=book.entries.values().stream().filter(e->e.tab()==0&&e.facts().size()>=8).limit(20).toList();
        Verify.check(!descriptions.isEmpty(),"description fixture");
        measure("2400 Codex info frames",()->{
            long hash=1;
            var body=new CodexView.TextBlock();
            for(int frame=0;frame<2400;frame++){
                var item=descriptions.get(frame/120%descriptions.size());
                int width=frame%360<240?196:288;
                var lines=body.wrap(font,item.note(),item.facts(),width,frame/60);
                int intro=body.intro;
                hash=31*hash+intro+lines.size()*17;
            }
            return hash;
        });
        var terms=List.of("","c","ca","car","card","card pack","l","lynx","chest","diamond");
        measure("300 Codex searches",()->{
            long hash=1;
            for(int i=0;i<10;i++)for(var q:terms)for(int tab=0;tab<3;tab++)
                for(var item:book.filter(tab,0,q,null))hash=31*hash+item.name().hashCode();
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
            var journal=new Journal(temp.resolve("journal.json"));
            for(int t=0;t<672;t++)for(int i=0;i<96;i++)
                PriceTrend.add(journal.data,new Journal.Offer("Item "+i,1,i+1,0,1,false,"seen",t*900L));
            var offer=new Journal.Offer("Item 0",1,100,1,1,false,"seen",671*900L);
            // Only measure the client tick. Queue snapshots without running the disk writer.
            measure("24 journal snapshots",()->{
                var pending=new ArrayList<Runnable>();
                for(int i=0;i<24;i++){
                    if(i%4==0)PriceTrend.add(journal.data,offer);
                    journal.dirty=true;
                    journal.flush(pending::add);
                }
                Verify.check(pending.size()==24,"journal submissions");
                return journal.data.prices.size();
            });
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
