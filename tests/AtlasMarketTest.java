package wayfinder;

import java.util.*;
import net.minecraft.network.chat.*;
import net.minecraft.server.dialog.*;
import net.minecraft.server.dialog.body.*;
import net.minecraft.core.component.DataComponents;
import java.nio.file.*;
import wayfinder.Atlas.*;
import static wayfinder.Verify.check;

final class AtlasMarketTest {
    static void durability(Path dir)throws Exception{
        String blade="Antique Blade";
        for(String line:List.of("749 Durability","ᴅᴜʀᴀʙɪʟɪᴛʏ: 749/750","Durability: 98%","0/750 Durability",
            "Durability: ?","Durability: 0/0","Durability: 750/751","Durability: 74,9/750"))
            check(!Durability.eligible(blade,0,750,List.of(line)),"worn or unclear "+line);
        for(String line:List.of("750 Durability","750 / 750 Durability","Durability: 100%","Durability: 750 / 750"))
            check(Durability.eligible(blade,0,0,List.of(line)),"full "+line);
        check(!Durability.eligible(blade,0,0,List.of()),"missing weapon durability");
        check(Durability.eligible(blade,0,750,List.of()),"native max");
        check(!Durability.eligible(blade,1,750,List.of("750 Durability")),"native damage overrides tooltip");
        check(Durability.eligible("Advanced Spellslinger",0,0,List.of("1,800 Durability","0 Charges")),"charges are separate");
        check(Durability.eligible("Wicker Bow",0,0,List.of("∞ Durability")),"infinite durability");
        check(!Durability.eligible("New gear",0,0,List.of("Durability: 5/10")),"new gear");
        var wf=new Wayfinder();
        Path path=dir.resolve("condition.json");
        try{
            wf.prefs=new Prefs(dir);
            var j=wf.journal=new Journal(path);
            String header="BROWSE\nMY LISTINGS\nSELL\n1/1\n";
            String row="500\nAntique Blade\nby Player - just now";
            var single=Journal.fields(header+row);
            // Offline bootstrap has no server data pack to bind the paper component defaults.
            var paper=net.minecraft.core.registries.BuiltInRegistries.ITEM.wrapAsHolder(net.minecraft.world.item.Items.PAPER);
            if(paper instanceof net.minecraft.core.Holder.Reference<?> ref&&!ref.areComponentsBound())
                ref.bindComponents(net.minecraft.core.component.DataComponentMap.EMPTY);
            var worn=JournalTest.itemTitle(blade).item().create();
            worn.set(DataComponents.DAMAGE,1);
            worn.set(DataComponents.LORE,new net.minecraft.world.item.component.ItemLore(
                List.of(Component.literal("750 Durability"),Component.literal("Collector: ꑛ1500"))));
            var page=new Durability.Page();
            Resale.stack(wf,worn,100,page);
            check(j.data.quotes.isEmpty(),"worn tooltip cannot teach quote");
            Resale.learn(j,blade,new Resale.Quote("Collector",2000,100,"",false));
            j.observe(single,101,page);
            check(!j.bargain&&j.toast.isEmpty()&&!Resale.below(j,j.data.history.getFirst(),101),"no damaged deal");
            check(j.data.history.size()==1,"retain normal history");
            var body=Component.literal(row).withStyle(s->s.withHoverEvent(new HoverEvent.ShowText(
                Component.literal("Antique Blade\n750 Durability\nCollector: ꑛ2,000"))))
                .append(Component.literal("\n"+row.replace("500","450")).withStyle(s->s.withHoverEvent(
                    new HoverEvent.ShowText(Component.literal("Antique Blade\n749 Durability\nCollector: ꑛ1,500")))));
            var common=new CommonDialogData(Component.literal(header),Optional.empty(),false,false,null,
                List.of(new PlainMessage(body,200)),List.of());
            var dialog=new NoticeDialog(common,null);
            var fields=Journal.fields(String.join("\n",DialogText.lines(dialog)));
            var mixed=Resale.dialog(wf,dialog,true,102);
            var offers=Journal.offers(fields,102,mixed);
            check(offers.size()==2&&Resale.below(j,offers.getFirst(),102)&&!Resale.below(j,offers.getLast(),102),"separate identical names");
            new Auctions.Pass().record(new Auctions.Page(1,1,false),offers,j,102);
            check(j.bargain&&j.toast.contains("+1,500 gross")&&j.data.history.size()==2,"alert only for full item");
            check(!j.data.history.getLast().missed().vendorEligible(),"preserve wear on missed listings");
            check(Journal.offers(fields,103,page).stream().noneMatch(Journal.Offer::vendorEligible),"ambiguous hover count");
            check(!Journal.offers(single,103,new Durability.Page()).getFirst().vendorEligible(),"no condition leak to next page");
            var stackPage=new Durability.Page();
            worn.set(DataComponents.DAMAGE,0);
            for(int left:List.of(749,750)){
                worn.set(DataComponents.LORE,new net.minecraft.world.item.component.ItemLore(
                    List.of(Component.literal(left+" ᴅᴜʀᴀʙɪʟɪᴛʏ"))));
                Resale.stack(wf,worn,103,stackPage);
            }
            var reversed=Journal.offers(fields,103,stackPage);
            check(!Resale.below(j,reversed.getFirst(),103)&&Resale.below(j,reversed.getLast(),103),"custom item lore in reverse order");
            j.flush(Runnable::run);
            var saved=new Journal(path);
            check(saved.data.history.size()==2&&saved.data.history.getFirst().vendorEligible()&&
                !saved.data.history.getLast().vendorEligible(),"condition persists");
            Files.writeString(path,Files.readString(path).replaceAll(",\"vendorEligible\":(true|false)",""));
            var legacy=new Journal(path);
            check(legacy.data.history.size()==2&&legacy.data.history.stream().noneMatch(Journal.Offer::vendorEligible),
                "unverified legacy rows wait for rescan");
            j.limit(blade,600);j.toast="";
            j.observe(Journal.fields(header+row.replace("500","444")),103,page);
            check(j.toast.contains("444 each")&&!j.toast.contains("gross"),"manual watchlist remains independent");
            System.out.println("Vendor durability, mixed AH dialog, saved history and watchlist checks passed.");
        }finally{wf.worker.shutdownNow();Files.deleteIfExists(path);}
    }
    static void tileScheduling(Path dir,Ground ground){
        var map=new DetailMap(dir);
        map.base=ground;map.busy=true;map.refresh(true);
        int size=DetailMap.LIGHT_PX;
        int[] pixels=new int[size*size];
        var c=new Chart(17,21,384,384,-48,48,4,Relief.FLAT,map,900_000_000L);
        // Queue painted results after the camera has moved away. Nothing
        // outside the viewport may require an actual texture manager.
        for(int i=0;i<43;i++){
            var key=new DetailMap.Key(i,0,false);
            map.ready=new DetailMap.Result(key,pixels,0,size);
            map.draw(c,null);
            check(map.cache.get(key).pending()!=null&&map.cache.get(key).fade(c.now())==0,"pending terrain has no projection weight");
        }
        check(map.cache.size()==40&&map.cache.firstEntry().getKey().x()==3,"pending tile eviction");
        map.trim(c.now()+4_000_000_000L);
        check(map.cache.size()==38,"idle trim skips GPU release for pending tiles");
        map.refresh(false);
        check(map.cache.isEmpty(),"preset change clears pending tiles");
        // At exactly one tile across, the adjacent edges fall on the clip
        // boundary. The same checks also cover a negative tile coordinate.
        check(map.drawLayer(c,null,false).equals(new DetailMap.Key(-1,0,false)),"clipped near tile");
        check(map.drawLayer(c,null,true).equals(new DetailMap.Key(-1,0,false,true)),"clipped medium tile");
        map.ready=new DetailMap.Result(new DetailMap.Key(-1,0,false),pixels,0,size);
        map.draw(c,null);
        check(map.cache.isEmpty(),"late tile with obsolete size ignored");
    }
    static void run()throws Exception{
        Path dir=Files.createTempDirectory("wf-checks");
        try{
            var atlas=new Atlas();var index=new MapIndex(atlas,new Routes(atlas));
            Point here=atlas.all.get("warp:spawn").p();
            var all=index.search(0,"",here);
            var sidebar=new MapIndex.Sidebar();
            sidebar.build(all,true);
            check(sidebar.lines.size()==all.size()+sidebar.headers.size(),"headers separate from destinations");
            check(sidebar.headers.size()>=8&&sidebar.lines.getFirst().section()==MapIndex.Section.MINES,"section order");
            for(int n=1;n<all.size();n++)check(MapIndex.Section.of(all.get(n-1)).ordinal()<=MapIndex.Section.of(all.get(n)).ordinal(),"sorted sections");
            for(int slots:new int[]{1,2,3,8,20,40}){
                var seen=new HashSet<Place>();
                for(int off=0;off<=sidebar.limit(slots);off++){
                    var top=sidebar.at(off,0,slots);
                    if(slots>1)check(top.place()==null,"sticky header");
                    for(int slot=0;slot<slots;slot++){
                        var entry=sidebar.at(off,slot,slots);
                        if(entry!=null&&entry.place()!=null)seen.add(entry.place());
                    }
                }
                check(seen.containsAll(all),"all entries reachable");
            }
            sidebar.folded.addAll(sidebar.headers.keySet());sidebar.build(all,true);
            check(sidebar.lines.size()==sidebar.headers.size(),"folded overview");
            sidebar.folded.remove(MapIndex.Section.SKULLS);sidebar.build(all,true);
            check(sidebar.lines.size()==sidebar.headers.size()+30,"reopen collectibles");
            sidebar.build(all,false);check(sidebar.lines.size()==all.size(),"flat category filters");
            var skulls=index.search(1,"",here);
            var mines=index.search(2,"",here);
            var places=index.search(3,"",here);
            check(skulls.size()==30&&mines.size()==38&&places.size()+68==all.size(),"combined map");
            check(places.stream().filter(Routes::mob).map(m->m.id().split("/")[1]).distinct().count()==231,"camp locations");
            check(index.search(0,"A",here).getFirst().type().equals("Mine A"),"letter search");
            check(index.search(0,"Crystal Elk",here).stream().anyMatch(Routes::mob),"mob search");
            check(index.search(0,"Skull W25",here).getFirst().id().equals("W25"),"skull search");
            var far=new Point(here.x()+100,here.y(),here.z());
            var empty=List.<String>of();
            var exact=new Place("a","npc","Test-Vendor",far,"","",empty,empty,empty,empty);
            var near=new Place("b","npc","Test Vendor Two",here,"","",empty,empty,empty,empty);
            index.add(near);index.add(exact);
            check(index.search(MapIndex.ALL," TEST vendor ",here).equals(List.of(exact,near)),"normalized exact name before distance");
            check(index.search(MapIndex.PLACES,"testvend",here).equals(List.of(near,exact)),"nearby partial name first");
            check(index.search(MapIndex.PLACES,"testvend",far).equals(List.of(exact,near)),"distance follows the player");
            for(String[] pair:new String[][]{
                {"Card Pack","set_one_pack"},{"Rare Card Pack","set_one_rare_pack"},
                {"Card Pack (Ultra Rare)","set_one_ultra_rare_pack"},{"Zombie Horse Card","setone_common_zombie_horse"},
                {"Uncommon Creeper Card","setone_uncommon_creeper"},{"Warden Card [Rare]","setone_rare_warden"},
                {"Ultra Rare Elder Guardian Card","setone_ur_elder_guardian"},{"Treasure Room Blueprint","blueprint_treasure_room"},
                {"Sapphire Gemplate","gemplate_sapphire"},{"Silk Moth Egg","pets_egg_silkmoth"},
                {"Stabilized Core Lv. III","stabilized_core_3"},{"Unstable Core Lv. II","unstable_core_2"},
                {"Cardinal",""},{"Card Pack Token",""},{"Rare Sword",""}
            })check(PackArt.alias(PackArt.slug(pair[0])).equals(pair[1]),"market artwork "+pair[0]);
            check(PackArt.head("Crystal Elk").equals("elk")&&PackArt.slug("Experience Bomb").equals("experience_bomb"),"resource names");
            Place p=skulls.getFirst();var prefs=new Prefs(dir);
            MapIndex.eye(prefs,p);check(!MapIndex.visible(prefs,p)&&!MapIndex.found(prefs,p),"eye independent");
            MapIndex.check(prefs,p);MapIndex.eye(prefs,p);prefs=new Prefs(dir);
            check(MapIndex.found(prefs,p)&&MapIndex.visible(prefs,p),"show completed");
            prefs.toggle("skullsVisible");check(!MapIndex.visible(prefs,p)&&MapIndex.visible(prefs,mines.getFirst()),"global eye");
            MapIndex.check(prefs,p);prefs.toggle("skullsVisible");check(MapIndex.visible(prefs,p)&&!MapIndex.found(prefs,p),"restore");
            var detail=new DetailMap(dir);var ground=new Ground();detail.load(ground);
            tileScheduling(dir,ground);
            int[] samples=new int[256];
            samples[4]=DetailMap.pack(108,0x765432);samples[5]=DetailMap.pack(110,0x20c26a);
            detail.chunks.put(114+71*203,samples);
            check(detail.source(4,0)!=detail.source(5,0),"adjacent blocks within same public cell");
            var flat=new Chart(0,0,400,240,4.5,.5,6,Relief.FLAT,detail);
            check(flat.terrainPin(200,120).p().y()==109&&flat.terrainPin(206,120).p().y()==111,"1x1 point selection");
            check(flat.terrainPin(-5,0)==null,"outside map");
            var tilted=Relief.view(true);
            var view=new Chart(0,0,400,240,tilted.u(here),tilted.v(here),1.6,tilted,detail);
            var pick=view.terrainPin(200,120);check(pick!=null&&Math.abs(view.py(pick.p())-120)<=2&&Math.abs(view.px(pick.p())-200)<=2,"inverse tilt");
            for(boolean mode:new boolean[]{false,true}){
                int[] image=detail.render(new DetailMap.Key(0,0,mode,true));
                check(Arrays.stream(image).anyMatch(pixel->pixel!=0xff101f30),"medium layer");
            }
            // Texture changes must preserve the recorded surface and give
            // identical output after evicting and repainting a close tile.
            int[] channels={0x00123456,0x807fed42,0xffff0000,0xff0000ff,0xff00ff00};
            check(DetailMap.nativePixels(channels)==channels,"reuse map pixel buffer");
            check(Arrays.equals(channels,new int[]{0x00563412,0x8042ed7f,0xff0000ff,0xffff0000,0xff00ff00}),"native tile color and alpha");
            try{
                new DetailMap.Tile(channels,2);
                throw new AssertionError("accepted partial tile");
            }catch(IllegalArgumentException expected){}
            var closeKey=new DetailMap.Key(-3,3,true);
            int recorded=detail.source(5,0);
            for(int size:new int[]{DetailMap.PX,DetailMap.LIGHT_PX}){
                var pixels=detail.render(closeKey,size);
                check(pixels.length==size*size&&Arrays.stream(pixels).allMatch(v->v>>>24==255),"opaque terrain");
                check(Arrays.stream(pixels).distinct().limit(256).count()==256,"close terrain detail");
                check(Arrays.equals(pixels,detail.render(closeKey,size)),"stable terrain texture");
            }
            check(detail.source(5,0)==recorded,"cosmetic rendering preserves terrain");
            durability(dir);
            var j=new Journal(dir.resolve("journal.json"));
            check(Journal.fields("\ue112  \u1d00\ue0ff\u0299\r\n \u2003\ua900A  B\u2003\uf8ff\ua45b45")
                .equals(List.of("ab","A  B","45")),"decode small caps, spacers, icon ranges and whitespace");
            check(Journal.fields("\r\n\ue0ff\ue000\ua9ff\ua64f").isEmpty(),"ignore empty fields");
            check(Resale.clean("GEMTOKEN\ue123\ua45b50").equals("GEMTOKEN \ua45b50"),"keep gem icon without replacing ordinary text");
            check(Resale.quote(List.of("Collector: GEMTOKEN500"),"",100)==null,"literal text is not a gem icon");
            check(Resale.quote(List.of("BLACK\tMarket: \ua45b3,500"),"",100).vendor().equals("Black Market"),"vendor spacing and case");
            var collector=Resale.quote(List.of("ᴄᴏʟʟᴇᴄᴛᴏʀ: ꑛ100"),"kibble",100);
            check(collector!=null&&collector.unit()==100,"observed Collector format");
            check(Resale.quote(List.of("ʀᴇǫ. Ꜹ ʟᴠ 20ᴄᴏʟʟᴇᴄᴛᴏʀ: ꑛ2,000"),"hatchet",100).unit()==2000,"equipment format");
            check(Resale.quote(List.of("Black Market: 1,200 gems"),"",100).unit()==1200,"Black Market explicit gem price");
            var villager=Resale.quote(List.of("ʀᴀʀɪᴛʏ: Common","MB01 - 07/67\ue119ʀᴏɢᴜᴇ ʙᴀɴᴋᴇʀ: ꑛ2,000"),"",100);
            check(villager!=null&&villager.vendor().equals("Rogue Banker")&&villager.unit()==2000,"common card footer");
            check(Resale.quote(List.of("MB01 - 29/67  ROGUE BANKER: ꑛ5,000"),"",100).unit()==5000,"uncommon card footer");
            check(Resale.quote(List.of("Rogue Banker: 5,000 shards"),"",100)==null,"reject non-gem card values");
            check(Resale.name("ᴡɪᴛʜᴇʀ ᴄᴀʀᴅ").equals("Wither Card"),"normalize card title");
            check(Resale.name("ᴇɴᴅᴇʀ ᴅʀᴀɢᴏɴ ᴄᴀʀᴅ x3").equals("Ender Dragon Card"),"multiword card stack");
            check(Resale.name("Rare Villager Card").equals("Rare Villager Card"),"keep rarity");
            Resale.learn(j,Resale.name("ᴠɪʟʟᴀɢᴇʀ ᴄᴀʀᴅ"),villager);
            check(!Resale.below(j,new Journal.Offer("Villager Card",3,6000,1,1,false,"seen",101),101),"break-even stack");
            check(Resale.below(j,new Journal.Offer("Villager Card",3,5999,1,1,false,"seen",101),101),"profitable stack");
            for(String s:List.of("Collector: 10 shards","Collector: 20","Collector: ꑛ5k","4x sell value","Buy: ꑛ200","Black Market: ꑛ20,00","Collector: ꑛ30 per stack"))
                check(Resale.quote(List.of(s),"",100)==null,"skip "+s);
            check(Resale.quote(List.of("Unsellable","Collector: ꑛ500"),"",100)==null,"unsellable");
            Resale.learn(j,"Pet Kibble",collector);
            String raw="BROWSE\nMY LISTINGS 1...\nSELL\n1/300\n599\nPet Kibble x6\nby Player - just now";
            j.observe(raw,120);check(j.bargain&&j.toast.contains("Collector")&&j.toast.contains("x6"),"under vendor alert");
            j.toast="";j.observe(raw,121);check(j.toast.isEmpty(),"deduplicate");
            j.observe(raw.replace("599","600"),122);check(!j.bargain,"equal");
            j.observe(raw.replace("599","601"),123);check(!j.bargain,"above");
            j.observe(raw.replace("Kibble","Kibble II"),124);check(!j.bargain,"variant");
            var settings=new Prefs(dir);
            check(settings.vendorMargin()==0,"default all profitable offers");
            settings.set("vendorMargin",10);
            j.vendorMargin=new Prefs(dir).vendorMargin();
            check(j.vendorMargin==10,"saved margin");
            j.observe(raw.replace("599","541"),125);check(!j.bargain&&j.toast.isEmpty(),"below margin by one gem");
            j.observe(raw.replace("599","540"),125);
            check(j.bargain&&j.toast.contains("+60 gross (10.0%)"),"exact collector margin and total profit");
            check(Resale.below(j,new Journal.Offer("Villager Card",3,5400,1,1,false,"seen",125),125),"exact card margin");
            check(!Resale.below(j,new Journal.Offer("Villager Card",3,5401,1,1,false,"seen",125),125),"card margin rounding");
            check(!Resale.below(j,new Journal.Offer("Villager Card",3,5000,1,1,false,"missing",125),125),"ignore absent cards");
            check(!Resale.meetsMinimums(new Resale.Quote("Collector",Long.MAX_VALUE,125,"",false),
                new Journal.Offer("Test",3,1,1,1,false,"seen",125),10,0),"reject overflowing payout");
            check(settings.vendorProfit()==0,"flat profit disabled by default");
            for(String bad:List.of("","2,00","-2000","2.5","1000000000000")){
                try{Prefs.parseProfit(bad);throw new AssertionError("invalid flat amount");}
                catch(NumberFormatException expected){}
            }
            settings.set("vendorProfit",Prefs.parseProfit("2,000"));
            j.vendorProfit=new Prefs(dir).vendorProfit();
            check(j.vendorProfit==2000,"flat amount persisted");
            var stack=new Journal.Offer("Villager Card",3,4000,1,1,false,"seen",125);
            check(Resale.below(j,stack,125),"exact 2,000 gems on a stack");
            var vendor=Resale.valid(j,stack.name(),125);
            var listing=new Journal.Offer(stack.name(),3,4000,1,1,false,"seen",125,"Seller");
            var row=Menu.OfferRow.prepare(null,listing,vendor,350,true,184);
            check(row.title().equals("1,333.33 each   x3  •  @Seller  /  +2,000 gross (33.3%)")&&row.tail().equals("Seen  now"),"market stack price and gross");
            check(Menu.OfferRow.prepare(row,listing,vendor,350,true,184)==row,"reuse visible listing");
            check(Menu.OfferRow.prepare(row,listing,vendor,350,true,185).tail().equals("Seen  1m ago"),"listing age updates");
            check(!Menu.OfferRow.prepare(row,listing,vendor,210,true,184).title().contains("gross"),"narrow listing");
            check(Menu.OfferRow.prepare(row,listing,vendor,350,false,184).title().endsWith("4,000 total"),"changed margin");
            var better=new Resale.Quote("Collector",3000,184,"",false);
            check(Menu.OfferRow.prepare(row,listing,better,350,true,184).title().contains("+5,000 gross"),"vendor payout refresh");
            check(Menu.OfferRow.prepare(row,listing.missed(),vendor,350,false,184).tail().startsWith("Missed once"),"listing status refresh");
            check(!Menu.OfferRow.prepare(row,stack,vendor,350,true,184).title().contains("Seller"),"seller refresh on scroll");
            check(!Resale.below(j,new Journal.Offer("Villager Card",3,4001,1,1,false,"seen",125),125),"one gem short despite high percentage");
            j.vendorMargin=34;check(!Resale.below(j,stack,125),"profit passes but margin fails");
            j.vendorMargin=0;
            String cards=raw.replace("Pet Kibble x6","Villager Card x3");
            j.toast="";j.observe(cards.replace("599","4001"),126);
            check(!j.bargain&&j.toast.isEmpty(),"no alert below flat amount");
            j.observe(cards.replace("599","4000"),127);
            check(j.bargain&&j.toast.contains("+2,000 gross"),"stack profit alert at threshold");
            settings.set("vendorProfit",0);j.vendorProfit=new Prefs(dir).vendorProfit();
            check(Resale.below(j,new Journal.Offer("Villager Card",3,5999,1,1,false,"seen",128),128),"zero restores any profit");
            settings.set("vendorMargin",120);check(settings.vendorMargin()==99,"margin upper bound");
            settings.set("vendorMargin",-1);check(settings.vendorMargin()==0,"margin lower bound");
            j.resaleAlerts=false;j.observe(raw.replace("599","510"),126);check(!j.bargain,"opt out");
            check(!Resale.below(j,new Journal.Offer("Pet Kibble",6,510,0,1,true,"listed",130),130),"personal listing");
            j.data.quotes.put("skeleton card",villager);
            j.flush(Runnable::run);var restored=new Journal(j.file);
            check(Resale.valid(restored,"Skeleton Card",140).unit()==2000&&!restored.data.quotes.containsKey("skeleton card"),"reload legacy card quotes");
            check(Resale.valid(restored,"Pet Kibble",140).unit()==100,"persisted price");
            check(Resale.valid(restored,"Pet Kibble",90000)==null,"expired quote");
            Resale.learn(j,"Pet Kibble",new Resale.Quote("Collector",150,160,"kibble+",false));
            check(Resale.valid(j,"Pet Kibble",160)==null,"ambiguous");
            System.out.println("Combined map, eyes, block picking, both medium views, tooltip resale, variants and alerts passed.");
        }finally{
            for(String file:List.of("journal.json","settings.properties","timers.tsv"))Files.deleteIfExists(dir.resolve(file));
            Files.delete(dir);
        }
    }
}
