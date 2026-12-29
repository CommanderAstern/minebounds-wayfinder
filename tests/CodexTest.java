package wayfinder;

import java.util.*;
import java.nio.file.*;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.input.KeyEvent;
import static com.mojang.blaze3d.platform.InputConstants.*;
import static wayfinder.Verify.check;

final class CodexTest {
    static void slots(){
        var book=new Codex();
        var h=new SlotHighlight();
        check(!h.enabled()&&!h.click(20,25,0),"one click only focuses");
        check(!h.click(20,25,301)&&!h.click(30,25,350),"reject slow or distant clicks");
        h.cancelClick();
        check(!h.click(30,25,360)&&h.click(31,26,480)&&h.enabled(),"enable with a close pair");
        var ore=JournalTest.itemTitle("ᴅɪᴀᴍᴏɴᴅ\ue113ᴏʀᴇ x3").item().create();
        var custom=JournalTest.itemTitle("Renamed Diamond Ore").item().create();
        var chest=JournalTest.itemTitle("Chest").item().create();
        h.update("diamond ore",book.filter(0,0,"diamond ore",null),true);
        check(h.matches(book,ore)&&h.matches(book,custom)&&!h.matches(book,chest),"visible slot names and small caps");
        check(!h.matches(book,net.minecraft.world.item.ItemStack.EMPTY),"leave empty slots alone");
        h.update("diamond ore",book.filter(0,0,"diamond ore",Set.of("Diamond Ore")),false);
        check(h.matches(book,ore)&&!h.matches(book,custom),"respect bookmarks");
        h.update("melee pierce",book.filter(0,0,"melee pierce",null),true);
        check(h.matches(book,JournalTest.itemTitle("Lynx Claws").item().create()),"same description search as the grid");
        var warden=JournalTest.itemTitle("ᴡᴀʀᴅᴇɴ ᴄᴀʀᴅ").item().create();
        var lore=net.minecraft.core.component.DataComponents.LORE;
        h.update("#66",book.filter(0,0,"#66",null),true);
        check(!h.matches(book,warden),"ambiguous card title");
        for(String code:List.of("MB01 - 66/67","MB01 - 60/67","MB02 - 66/67","MB01 - 66/67 MB01 - 58/67")){
            warden.set(lore,new net.minecraft.world.item.component.ItemLore(List.of(net.minecraft.network.chat.Component.literal(code))));
            check(h.matches(book,warden)==code.equals("MB01 - 66/67"),"exact printed edition "+code);
        }
        h.update(" ",List.of(),true);
        check(h.enabled()&&!h.searching()&&!h.matches(book,ore),"blank query leaves everything undimmed");
        h.click(10,10,600);h.detach();
        check(!h.click(10,10,650)&&h.click(10,10,790)&&!h.enabled(),"a double-click cannot span screens");
        h.update("chest",book.filter(0,0,"chest",null),true);
        check(!h.searching()&&!h.matches(book,chest),"stop highlighting without clearing the query");
        for(int rows=1;rows<=6;rows++)for(int height:new int[]{228,240,300,480}){
            int y=CodexView.hintY(height,rows);
            check(y==-1||y>=(height+114+18*rows)/2&&y+10<=height,"shortcut below last chest slot");
        }
        check(CodexView.hintY(228,6)==-1&&CodexView.hintY(360,6)==297,"large chest hint clearance");
        System.out.println("Chest and inventory search, card editions, double-click toggle and slot clearance passed.");
    }
    static void tradingCards(Codex c){
        var set=c.filter(0,0,"mb01",null);
        check(set.size()==67,"complete MB01 set");
        for(int n=1;n<=67;n++){
            var card=set.get(n-1);
            String label=(n<10?"0":"")+n+"/67 MB01";
            check(card.mb01()==n&&card.name().contains(" Card · "),"number order "+label);
            check(card.sub().equals(label+" · Trading Card")&&card.facts().contains("Set One · "+label),"visible number "+label);
            check(card.shortTitle().equals(card.name()+" · "+label),"compact label "+label);
            check(c.filter(0,0,label,null).equals(List.of(card))&&c.filter(0,0,"#"+n,null).equals(List.of(card)),"unique search "+label);
        }
        var warden=c.entries.get("Warden Card · Ultra Rare");
        check(warden.mb01()==66&&c.filter(0,0,"MB01 - 66/67",null).equals(List.of(warden)),"printed footer");
        check(c.filter(0,0,"6/67",null).equals(List.of(c.entries.get("Alex Card · Rare"))),"short number is exact");
        check(c.filter(0,0,"MB01",Set.of(warden.name())).equals(List.of(warden)),"saved card by stable title");
        check(c.filter(0,1,"#66",null).isEmpty()&&c.filter(0,0,"#00",null).isEmpty()&&
            c.filter(0,0,"MB02 - 66/67",null).isEmpty()&&c.filter(0,0,"68/67 MB01",null).isEmpty(),"invalid and excluded editions");
        for(String pack:List.of("Card Pack","Rare Card Pack","Ultra Rare Card Pack"))
            check(c.entries.get(pack).mb01()==0&&!c.entries.get(pack).sub().contains("MB01"),"unnumbered pack "+pack);
    }
    static net.minecraft.client.gui.Font testFont(net.minecraft.client.StringSplitter splitter){
        return new net.minecraft.client.gui.Font(null){
            @Override public List<net.minecraft.util.FormattedCharSequence> split(net.minecraft.network.chat.FormattedText text,int width){
                var lines=splitter.splitLines(text,width,net.minecraft.network.chat.Style.EMPTY);
                return net.minecraft.locale.Language.getInstance().getVisualOrder(lines);
            }
        };
    }
    static void descriptions(){
        var font=testFont(new net.minecraft.client.StringSplitter((cp,style)->6));
        var body=new CodexView.TextBlock();
        var facts=new ArrayList<>(List.of("Crafted","Rare"));
        var guide=body.wrap(font,"Item note",facts,80,1);
        check(guide.size()==3&&body.intro==1,"guide heading and facts");
        check(body.wrap(font,"Item note",List.copyOf(facts),80,1)==guide,"scroll reuses the wrapped guide");
        var bag=body.wrap(font,null,facts,80,1);
        check(bag.size()==2&&body.intro==0,"bag has no guide heading");
        facts.set(0,"Found in the mountains");
        var changed=body.wrap(font,null,facts,80,1);
        check(changed!=bag&&changed.size()>2,"updated lore reflows within the same second");
        var resized=body.wrap(font,null,facts,220,1);
        check(resized.size()==2,"resize rewraps the item");
        var fresh=body.wrap(font,null,facts,220,2);
        check(fresh!=resized,"refresh font measurements");
        body.clear();
        check(body.wrap(font,null,facts,220,2)!=fresh,"discard bag text on close");
    }
    static void sharedCatalogue(Path path)throws Exception{
        var wf=new Wayfinder();
        var gate=new java.util.concurrent.CountDownLatch(1);
        try{
            wf.prefs=new Prefs(path);
            wf.worker.submit(()->gate.await(5,java.util.concurrent.TimeUnit.SECONDS));
            check(wf.portrait("Crystal Elk")==null,"compact marker during load");
            check(wf.crafting()==null&&!wf.codexFailed(),"inventory waits without decoding on client");
            wf.prefs.values.setProperty(Crafting.KEY,"2:Lynx Claws");
            gate.countDown();
            wf.worker.submit(()->{}).get(5,java.util.concurrent.TimeUnit.SECONDS);
            var portrait=wf.portrait("Crystal Elk");
            var craft=wf.crafting();
            check(portrait!=null&&craft!=null&&portrait==craft.book.portraits.get("Crystal Elk"),"shared portrait catalogue");
            check(craft==wf.crafting()&&craft.quantity("Lynx Claws")==2,"load pins once from current preferences");
            check(wf.portrait("Crystal Elk")==portrait,"portrait reuse after crafting opens");
        }finally{gate.countDown();wf.worker.shutdownNow();}
    }
    static void run() throws Exception {
        descriptions();
        check(Menu.NAV.length==Menu.GROUPS.length&&Menu.ORDER.length==5&&Menu.ORDER.length==Menu.GROUPS.length,"aligned menu icons");
        check(!Arrays.asList(Menu.GROUPS).contains("Codex")&&Arrays.stream(Menu.ORDER).noneMatch(i->i==10),"no Codex navigation tab");
        check(CodexView.widthStep(new KeyEvent(KEY_RIGHT,KEYCODE_RIGHT,0,false))==1,"widen with right");
        check(CodexView.widthStep(new KeyEvent(KEY_NUMPAD4,0,0,false))==-1,"narrow with keypad");
        check(CodexView.widthStep(new KeyEvent(KEY_NUMPAD6,0,0,false))==1,"widen with keypad");
        check(CodexView.widthStep(new KeyEvent(KEY_A,KEYCODE_A,0,false))==0,"ignore unrelated key");
        for(int button:new int[]{MOUSE_BUTTON_LEFT,MOUSE_BUTTON_RIGHT,MOUSE_BUTTON_MIDDLE}){
            var event=new MouseButtonEvent(10,10,new MouseButtonInfo(button,0));
            check(CodexView.bookmarkClick(event)==(button==MOUSE_BUTTON_RIGHT),"right click only");
        }
        for(int w:new int[]{386,480,578,640,960,1280,1920}){
            for(int h:new int[]{228,270,360,684,1080}){
                for(boolean shifted:new boolean[]{true,false}){
                    if(shifted&&w<578)continue;
                    var dock=CodexView.inventoryDock(w,h,shifted,CodexView.AUTO);
                    int oldWidth=0;
                    for(int columns=5;columns<=24;columns++){
                        var manual=CodexView.inventoryDock(w,h,shifted,columns);
                        check(manual.width()>=oldWidth&&manual.width()<=10+19*columns,"width steps");
                        check(manual.height()==dock.height()&&manual.top()==dock.top(),"unchanged height");
                        check(w-manual.width()>w/2+(shifted?165:90),"manual width clears slots");
                        int expected=(shifted&&w==1280)?Math.min(columns,23):columns;
                        if(w>=1280)check(CodexView.inventoryGrid(manual,1,true).cols()==expected,"requested columns with recipe book clearance");
                        oldWidth=manual.width();
                    }
                    check(dock.width()<=186&&dock.width()>=97,"narrow column");
                    check(dock.top()==2&&dock.top()+dock.height()==h-2,"full height");
                    for(int filters:new int[]{1,2})for(boolean items:new boolean[]{true,false}){
                        var grid=CodexView.inventoryGrid(dock,filters,items);
                        check(grid.top()-19==dock.top()+57+15*(filters-1),"pager clears filters");
                        check(grid.bottom()==h-26,"search anchored below grid");
                        if(items)for(int reminder:new int[]{14,24,34}){
                            var lit=CodexView.inventoryGrid(dock,filters,true,reminder);
                            check(lit.bottom()==grid.bottom()-reminder&&lit.top()==grid.top()&&lit.cols()==grid.cols()&&
                                (lit.bottom()-lit.top())/lit.lines()>=19,"reminder never overlaps tiles or search");
                        }
                        check((grid.bottom()-grid.top())/grid.lines()>=(items?19:42),"no overlapping rows");
                        check((dock.width()-10)/grid.cols()>=(items?19:56),"tile width");
                        if(w==1280&&h==684&&items&&filters==1)
                            check(grid.cols()==9&&grid.lines()==30,"full-height 270 item grid");
                    }
                    check(w-dock.width()>w/2+(shifted?165:90),"inventory clear");
                    check(!dock.contains(w,w-2,1)&&!dock.contains(w,w/2,h/2),"no click interception outside");
                    check(dock.contains(w,w-2,h/2),"dock hover");
                }
            }
        }
        var c=new Codex();
        var mineRows=c.entries.values().stream().flatMap(e->e.rows().stream()).filter(r->r.label().contains("PvP Mine")).toList();
        check(mineRows.size()==26&&mineRows.stream().allMatch(r->Deadlands.POOLS.stream().anyMatch(p->p.title().equals(r.label()))),
            "all PvP Codex sources link to a pit type");
        var maxima=new TreeMap<String,Integer>(String.CASE_INSENSITIVE_ORDER);
        for(var e:c.entries.values())for(String fact:e.facts()){
            if(fact.startsWith("Base Durability · ")&&!fact.endsWith("∞"))
                maxima.put(e.name(),Integer.parseInt(fact.substring("Base Durability · ".length())));
        }
        check(!maxima.isEmpty()&&maxima.equals(Durability.MAX),"market durability table matches Codex");
        for(var camp:new Routes(new Atlas()).camps){
            var image=c.portraits.get(camp.name());
            check(image!=null&&image.tab()==2&&image.icon()>=0&&image.icon()<220,"missing map portrait "+camp.name());
        }
        for(int i=0;i<3;i++)check(c.filter(i,0,"",null).size()==new int[]{1241,29,117}[i],"section "+i);
        for(var e:c.entries.values()){
            if(e.tab()==0){
                check(!e.note().isBlank()&&!e.note().contains("No source recorded")&&!e.facts().isEmpty(),"description for "+e.name());
                check(e.facts().stream().noneMatch(v->v.isBlank()||v.contains("/wiki/")||v.contains("http")),"plain item facts "+e.name());
            }
            check(!e.name().contains("|")&&!e.name().isBlank(),"bookmark key");
            check(e.icon()>=0?e.icon()<(e.tab()==0?1036:206):e.vanilla().matches("[a-z0-9_]+"),"art "+e.name());
            for(var row:e.rows()){
                if(row.target().startsWith("@"))check(Integer.parseInt(row.target().substring(1))<e.spots().size(),"spot");
                else check(row.target().isEmpty()||c.entries.containsKey(row.target()),"link "+row.target());
            }
        }
        var claws=c.entries.get("Lynx Claws");
        check(claws.note().contains("0.25s")&&claws.facts().contains("Collector · 9,000 gems"),"claw effect and payout");
        check(c.filter(0,0,"melee pierce",null).contains(claws),"stat search");
        check(c.filter(0,0,"bank bonus shards",null).contains(c.entries.get("Crystal Extractor")),"effect search");
        check(c.entries.get("Topaz Gemplate").rows().stream().anyMatch(r->r.target().equals("Uncut Topaz")&&r.amount()==2),"wiki ingredients");
        check(c.entries.get("Warden Card · Common").facts().stream().anyMatch(v->v.contains("2,000 gems")),"variant payout");
        check(c.filter(0,0,"Lynx Pelt",null).getFirst().name().equals("Lynx Pelt"),"exact item before text hits");
        check(c.filter(0,0,"Keen Jab",null).getFirst().name().equals("Copper Sword"),"client special");
        check(c.entries.get("Trainer's Spellslinger").facts().contains("Energy · 25"),"client energy");
        check(c.entries.get("Coin Purse").facts().stream().anyMatch(v->v.contains("Variable payout")),"variable payout");
        check(Codex.loreLine("27\ue113\ua738\ue113ꜱᴛʀᴇɴɢᴛʜ").equals("27 Melee strength"),"client strength");
        check(Codex.loreLine("\ue113Your next cast has\ue114125%\ue113\ue003\ue113Strength.").equals("Your next cast has 125% Strength."),"tooltip spacing");
        check(Codex.loreLine("ᴏᴡɴᴇʀ: Example").isEmpty()&&Codex.loreLine("Bound to XYZ").isEmpty(),"hide personal data");
        check(c.byTitle.get(Codex.lower(Resale.name("ᴇʟᴅᴇʀ ᴛʀᴇᴀꜱᴜʀᴇ ᴍᴀᴘ"))).equals("Elder Treasure Map"),"small caps");
        check(!c.byTitle.containsKey("warden card"),"never assume a rarity");
        var sawyer=c.entries.get("Sawyer");
        check(sawyer.rows().size()==292&&c.filter(1,1,"Chest",null).contains(sawyer),"Sawyer");
        var chest=c.entries.get("Chest");
        check(chest.spots().getFirst().place("Chest").p().equals(new Atlas.Point(50,118,200)),"Sawyer coordinates");
        check(chest.rows().stream().map(Codex.Row::cost).toList().equals(List.of("Shop stock","20,000 gems","1","2","48 h")),"Furnisher prices");
        check(c.filter(2,0,"Lynx Pelt",null).contains(c.entries.get("Lynx")),"mob search");
        check(c.details(c.entries.get("Lynx Pelt"),true,"").stream().anyMatch(r->r.target().equals("Lynx Claws")),"reverse recipe");
        check(c.filter(0,0,"Warden Card",null).size()==4,"card variants");
        tradingCards(c);
        var cards=c.filter(0,0,"  CaRd  ",null);
        var order=c.filter(0,0,"",null);
        int previousRank=-1,previousPosition=-1;
        for(var item:cards){
            String title=Codex.lower(item.name());
            int rank=title.startsWith("card")?0:title.contains("card")?1:2;
            int position=order.indexOf(item);
            check(rank>previousRank||rank==previousRank&&position>previousPosition,"stable Codex search relevance");
            previousRank=rank;previousPosition=position;
        }
        check(cards.size()>4&&cards.equals(c.filter(0,0,"card",null)),"case and whitespace in item searches");
        check(c.entries.get("Jasper").rows().stream().filter(r->r.label().equals("Pet Kibble")).count()==2,"bundle sizes");
        check(c.filter(0,0,"",Set.of("Chest")).equals(List.of(chest)),"saved only");
        Path path=Files.createTempDirectory("wf-codex-");
        try{
            sharedCatalogue(path);
            var p=new Prefs(path);
            Theme.load(p);
            check(Theme.palette==Theme.OBSIDIAN&&Theme.palette.accent==0xffe4b5ff,"Obsidian by default");
            p.set("hudOpacity",37);
            p.set("craftBatches","1:Charred Ballista");
            Theme.AMETHYST.select(p);
            check(Theme.palette==Theme.AMETHYST&&Codex.background(p)==0x99141414,"live style with Codex opacity");
            var savedStyle=new Prefs(path);
            Theme.palette=Theme.CLASSIC;
            Theme.load(savedStyle);
            check(Theme.palette==Theme.AMETHYST&&HudLayout.savedOpacity(savedStyle)==37
                &&"1:Charred Ballista".equals(savedStyle.values.getProperty("craftBatches")),"style reload preserves HUD and pins");
            for(var style:Theme.values()){
                check(Set.of(style.localRoute(),style.worldRoute(),style.roughRoute()).size()==3,"distinct routes");
                check(style.color(0x59091420,style.bg)>>>24==0x59,"preserve alpha");
            }
            Theme.OBSIDIAN.select(p);
            Theme.palette=Theme.CLASSIC;
            var obs=new Prefs(path);
            Theme.load(obs);
            check(Obsidian.active()&&Codex.background(obs)==0x9913111e,"Obsidian style reload and opacity");
            check(Obsidian.wide(480,256)&&!Obsidian.wide(479,256)&&!Obsidian.wide(480,255),"compact layout thresholds");
            check(Obsidian.alpha(Theme.palette.bg,0)==0x13111e&&Obsidian.alpha(Theme.palette.bg,128)==0x8013111e,"transparent bevels");
            check(HudLayout.savedOpacity(obs)==37&&"1:Charred Ballista".equals(obs.values.getProperty("craftBatches")),"Obsidian preserves pins and HUD");
            for(int width:new int[]{480,512,640,854,1280,1920,2560}){
                int dock=Obsidian.dockWidth(width);
                check((width-dock)/2>=48,"dock side clearance");
                for(boolean hasButton:List.of(false,true)){
                    var d=new Obsidian.Dock(dock,hasButton);
                    check(d.primary()+88==dock-8,"right inset");
                    if(hasButton)check(d.actions()+58+6==d.primary(),"action gutter");
                    for(int distanceWidth:new int[]{12,26,38,55}){
                        int max=d.titleLimit(distanceWidth);
                        check(max>0&&d.distanceX(max)+distanceWidth<=d.actions()-12,"name and distance fit");
                        check(d.textLeft()+Math.min(6,(d.textRight()-d.textLeft()-22)/18)*18+22<=d.textRight(),"materials fit");
                    }
                }
            }
            for(int height:new int[]{256,270,360,480,684,1080}){
                int top=Obsidian.railTop(height),last=top+4*Obsidian.RAIL_STEP+Obsidian.RAIL_SIZE;
                check(top>49&&last<height-50&&Math.abs(top-(height-last))<=1,"rail alignment");
                check(Obsidian.RAIL_LEFT+Obsidian.RAIL_SIZE+3<Obsidian.panelLeft()-5,"toolbar clears directory");
            }
            p.set("theme","unknown");
            Theme.load(p);
            check(Theme.palette==Theme.OBSIDIAN,"unknown style fallback");
            Theme.CLASSIC.select(p);
            Theme.palette=Theme.OBSIDIAN;
            Theme.load(new Prefs(path));
            check(Theme.palette==Theme.CLASSIC,"explicit Classic survives default change");
            p.set("hudOpacity",null);
            p.set("craftBatches",null);
            check(Codex.enabled(p)&&Codex.initialTab(p,2)==2&&Codex.background(p)==0x99091420,"inventory defaults");
            check(Codex.Option.ALL.length==2*Codex.Option.PER_GROUP,"all settings visible");
            for(var opt:Codex.Option.ALL){
                for(int i=0;i<opt.choices.length;i++){
                    check(opt.index(p)==i,"setting cycle "+opt);
                    opt.next(p);
                }
                check(opt.index(p)==0,"setting wraps "+opt);
            }
            Codex.Option.START.next(p);
            Codex.Option.BACKGROUND.next(p);
            check(Codex.initialTab(p,2)==0&&Codex.background(p)==0xcc091420,"custom display");
            var pair=List.of(sawyer,chest);
            check(Codex.sorted(pair,1,Set.of()).getFirst()==chest,"alphabetical");
            check(Codex.sorted(pair,2,Set.of()).getFirst()==sawyer,"reverse");
            check(Codex.sorted(pair,3,Set.of("Chest")).getFirst()==chest&&pair.getFirst()==sawyer,"saved first");
            check(p.num("codexColumns",CodexView.AUTO,24)==CodexView.AUTO,"automatic on first launch");
            p.set("codexColumns",13);
            check(new Prefs(path).num("codexColumns",CodexView.AUTO,24)==13,"saved width");
            check(c.saved(p).isEmpty(),"no example pins");
            check(Crafting.panelWidth(1280,110)==177&&Crafting.panelWidth(1280,193)==193
                &&Crafting.panelWidth(1280,300)==238&&Crafting.panelWidth(220,230)==212,"icon and count space on narrow and wide HUDs");
            check(Crafting.defaultTop(684,96,false)>40&&Crafting.defaultTop(684,96,true)>112+79
                &&Crafting.defaultTop(228,96,true)+96<228,"crafting clears badge and fits short windows");
            var craft=new Crafting(c,p);
            check(craft.pins().isEmpty()&&craft.progress(Map.of())==0,"tracker initially off");
            craft.set("Chest",1);craft.set("Lynx Claws",100);
            check(craft.pins().isEmpty(),"recipes only and quantity bounds");
            check(craft.current(0).item()==claws,"craft preview icon");
            craft.set("Lynx Claws",2);
            craft.set("Lynxhide Weave",1);
            check(craft.current(0).item()==claws&&craft.current(0).label().contains("×2")
                &&craft.current(4).item()==c.entries.get("Lynxhide Weave")&&craft.current(8).item()==claws,"rotating pins keep names and art paired");
            check(c.filter(0,5,"",null,craft.pins()).size()==2&&c.filter(0,5,"claws",null,craft.pins()).equals(List.of(claws)),"pinned filter and query");
            check(craft.need("Lynx Pelt")==3&&craft.need("Feral Claw")==8,"combine shared materials");
            check(craft.progress(Map.of("Lynx Pelt",8,"Feral Claw",5))==50,"cap excess per ingredient");
            check(craft.progress(Map.of("Lynx Pelt",3,"Feral Claw",8,"Basic Thread",1,"Primitive Metal",4))==100,"materials ready");
            craft.set("Lynx Claws",1);
            craft.set("Shard Bomb",3);
            check(craft.fee()==1500&&craft.need("Gems")==0&&craft.need("Saltpeter")==6,"fees separate from stacks");
            var restored=new Crafting(c,new Prefs(path));
            check(restored.quantity("Shard Bomb")==3&&restored.need("Lynx Pelt")==2&&c.saved(p).isEmpty(),"pins persist independently");
            for(String name:List.copyOf(craft.pins()))craft.set(name,0);
            check(!p.values.containsKey(Crafting.KEY)&&craft.need("Lynx Pelt")==0,"unpin clears requirements");
            p.set(Crafting.KEY,"bad|a:Chest|0:Lynx Claws|5:stale|2:Lynx Claws");
            check(new Crafting(c,p).pins().equals(Set.of("Lynx Claws")),"ignore invalid or removed recipes");
            check(c.entries.values().stream().filter(Crafting::recipe).count()==188,"all recipes pinnable");
            for(var e:c.entries.values())if(Crafting.recipe(e)){
                check(e.icon()>=0&&e.rows().stream().anyMatch(r->r.amount()>0&&!r.target().isEmpty()),"recipe art and materials "+e.name());
                for(var row:e.rows())if(row.amount()>0&&!row.target().isEmpty()){
                    var item=c.entries.get(row.target());
                    check(item.tab()==0&&item.icon()>=0,"HUD ingredient art "+row.label());
                }
                for(var row:e.rows())if(row.amount()>0)
                    check(row.label().equals("Gems")||row.label().equals(row.target()),"ingredient key "+row.label());
            }
            p.set("codexPins","Chest|Sawyer|Lynx|obsolete");
            p.toggle(Codex.ENABLED);
            Prefs off=new Prefs(path);
            check(!Codex.enabled(off)&&Codex.initialTab(off,2)==0&&off.num("codexColumns",1,24)==13,"disable preserves settings");
            check(c.saved(off).contains("Sawyer"),"disable preserves pins");
            off.toggle(Codex.ENABLED);
            check(Codex.enabled(new Prefs(path)),"enable again");
            check(new ArrayList<>(c.saved(new Prefs(path))).equals(List.of("Chest","Sawyer","Lynx")),"bookmark reload");
        }finally{
            Files.deleteIfExists(path.resolve("settings.properties"));Files.deleteIfExists(path.resolve("timers.tsv"));Files.deleteIfExists(path);
        }
        System.out.println("Codex passed: 1,387 entries, item links, 292 Furnisher rows, uses, variants, pins.");
    }
}
