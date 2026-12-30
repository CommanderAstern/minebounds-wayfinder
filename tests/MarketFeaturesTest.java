package wayfinder;

import java.nio.file.*;
import java.util.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.*;
import net.minecraft.world.item.component.ItemLore;
import static wayfinder.Verify.check;

final class MarketFeaturesTest {
    static final long NOW=1_800_000L;
    static final String BASE="Villager Card",COMMON=BASE+" · Common #07",RARE=BASE+" · Rare #09";
    static final String ROW="BROWSE\nMY LISTINGS\nSELL\nNEWEST\n1/1\n5,500\nVillager Card x2\nby Alex - 1m ago";
    static Journal.Offer ask(String name,long total,int seller,long time){
        return new Journal.Offer(name,1,total,seller,1,false,"seen",time,"Player"+seller);
    }
    static Set<String> found(List<Journal.Offer> rows){
        var result=new HashSet<String>();
        for(var o:rows)result.add(o.signature());
        return result;
    }
    static void cards(Wayfinder wf,MarketList menu){
        var j=wf.journal;
        var page=new Durability.Page();
        var stack=JournalTest.itemTitle("ᴠɪʟʟᴀɢᴇʀ ᴄᴀʀᴅ").item().create();
        stack.set(DataComponents.LORE,new ItemLore(List.of(Component.literal("ʀᴀʀɪᴛʏ: Common"),
            Component.literal("MB01 - 07/67\ue119ʀᴏɢᴜᴇ ʙᴀɴᴋᴇʀ: ꑛ2,000"))));
        Resale.stack(wf,stack,NOW,page);
        Resale.tooltip(j,page,"Villager Card\nRarity: Rare\nMB01 - 09/67\nRogue Banker: ꑛ25,000",NOW);
        var fields=Journal.fields(ROW+"\n5,500\nVillager Card x2\nby Alex - 2m ago");
        var rows=Journal.offers(fields,NOW,page);
        var common=rows.getFirst();
        var rare=rows.getLast();
        check(common.name().equals(COMMON)&&rare.name().equals(RARE)&&common.ordinal()==1&&rare.ordinal()==1,"same seller, price and stack, two editions");
        check(j.gross(common,NOW)==0&&j.gross(rare,NOW)==44500,"exact card payout, including quantity");
        j.recordOffers(rows,NOW);
        check(j.toast.contains("Rogue Banker")&&j.toast.contains("#09/67 MB01")&&j.toast.contains("44,500"),"exact edition and total on popup");
        j.toast="";
        var next=Journal.offers(fields,NOW+600,page);
        j.recordOffers(next,NOW+600,true);
        check(j.toast.isEmpty(),"fresh-only alerts skip previously observed vendor offers");
        j.limit(BASE,50000);
        j.data.quotes.put(BASE,new Resale.Quote("Rogue Banker",25000,NOW,"",false));
        j.observe(ROW,NOW+601);
        check(!j.bargain&&j.toast.isEmpty()&&Resale.valid(j,BASE,NOW+601)==null,"no alert from generic legacy quote or watch");
        var shortPage=new Durability.Page();
        Resale.tooltip(j,shortPage,"Villager Card\nMB01 - 09/67\nRogue Banker: ꑛ25,000",NOW+602);
        check(Journal.offers(fields,NOW+602,shortPage).stream().noneMatch(Journal.Offer::vendorEligible),"missing tooltip on second copy");
        var conflict=Journal.offers(Journal.fields(ROW.replace(BASE,"Common Villager Card")),NOW+602,shortPage).getFirst();
        check(!conflict.vendorEligible()&&conflict.name().equals(BASE),"title contradicts hover");
        var invalid=new Durability.Page();
        Resale.tooltip(j,invalid,"Villager Card\nMB01 - 09/67\nUnsellable",NOW+603);
        check(!Journal.offers(Journal.fields(ROW),NOW+603,invalid).getFirst().vendorEligible(),"unsellable override");
        for(var footer:List.of("Rogue Banker: 25,000 shards","Rogue Banker: ꑛ2,000\nRogue Banker: ꑛ25,000",
                "Rogue Banker: ꑛ2,500.5","Rogue Banker: ꑛ25,000\n"+"a".repeat(4096))){
            var page2=new Durability.Page();
            Resale.tooltip(j,page2,"Villager Card\nMB01 - 09/67\n"+footer,NOW+603);
            check(!Journal.offers(Journal.fields(ROW),NOW+603,page2).getFirst().vendorEligible(),"ambiguous footer overrides cache");
        }
        var reversed=new Durability.Page();
        reversed.add(RARE,true);reversed.add(COMMON,true);
        var mismatched=Journal.fields(ROW.replace(BASE,COMMON)+"\n5,500\nVillager Card x2\nby Alex - 2m ago");
        check(Journal.offers(mismatched,NOW+604,reversed).stream().allMatch(o->o.name().equals(BASE)&&!o.vendorEligible()),
            "disagreement on one row invalidates same-name alignment");
        check(!Journal.offers(Journal.fields(ROW.replace(BASE,"Villager Card · Rare #07")),NOW+604,shortPage).getFirst().vendorEligible(),
            "malformed title cannot be fixed by another tooltip");
        Resale.learn(j,"Candy",new Resale.Quote("Collector",7000,NOW,"",false));
        j.recordOffers(List.of(ask("Candy",5000,3,NOW+604),ask("Candy",6900,4,NOW+604)),NOW+604);
        check(j.toast.contains("+2,000 gross"),"largest gross on the page wins");
        j.recordOffers(List.of(ask("Candy",6800,5,NOW+605)),NOW+605);
        check(j.toast.contains("+2,000 gross"),"a lower profit on the next page cannot immediately hide the best offer");
        int filter=3;
        menu.refresh(j,filter,"",NOW+604);
        check(menu.options.equals(List.of(RARE,"Candy"))&&menu.groups.get("Candy").getFirst().total()==5000,"gross-ranked vendor groups and stacks");
        filter=0;menu.refresh(j,filter,"villager rare",NOW+604);
        check(menu.options.equals(List.of(RARE)),"edition search");
        menu.refresh(j,filter,"#07",NOW+604);
        check(menu.options.equals(List.of(COMMON)),"number search");
        check(PackArt.alias(PackArt.slug(CardIdentity.iconName(RARE))).equals("setone_rare_villager"),"edition artwork");
    }
    static void learning(){
        var data=new Journal.Data();
        for(int i=0;i<45;i++){
            for(int n=1;n<=6;n++){
                PriceTrend.add(data,ask("Item "+i,n==1?80:100,n,NOW-900L*n));
            }
        }
        var closed=data.prices.headMap(NOW,false).descendingMap();
        var model=AskModel.trained(data,NOW,closed);
        check(model.size()==45,"only train on complete examples");
        double[] flat={200,200,200,200,200};
        check(model.reference(flat,200,200)==160,"learn a lower reference from similar price moves");
        PriceTrend.add(data,ask("Item 0",90000,1,NOW));
        check(AskModel.trained(data,NOW,closed)==model,"candidate does not train its own model");
        PriceTrend.add(data,ask("Item 0",70,1,NOW-900));
        check(AskModel.trained(data,NOW,closed)!=model,"late price invalidates stale model");
        check(!Journal.JSON.toJson(data).contains("training"),"training cache stays out of the journal");
        var cheap=ask("Item 0",75,1,NOW);
        data.history=List.of(cheap,ask("Item 0",125,2,NOW));
        check(PriceTrend.anomaly(data,cheap,NOW,30,0)==null,"do not inflate baseline");
    }
    static void drops(Wayfinder wf,MarketList menu){
        var j=wf.journal=new Journal(null);
        check(wf.prefs.dipPercent()==30,"default dip threshold");
        j.dipAlerts=true;
        for(int i=1;i<=6;i++)for(String key:List.of("Apple","Pear")){
            PriceTrend.add(j.data,ask(key,1000,i,NOW-i*900L));
        }
        j.recordOffers(List.of(ask("Apple",660,7,NOW),ask("Pear",230,8,NOW),
            ask("Pear",1050,9,NOW),ask("Apple",1000,10,NOW)),NOW);
        check(j.toast.contains("Pear")&&j.toast.contains("77%")&&!j.toast.contains("gross"),"unusual ask alert");
        j.toast="";
        j.recordOffers(List.of(ask("Pear",230,8,NOW+610)),NOW+610);
        check(j.toast.isEmpty(),"revisiting the page avoids duplicate dips");
        int filter=4;menu.refresh(j,filter,"",NOW+611);
        check(menu.options.equals(List.of("Pear","Apple")),"rank by gap");
        j.vendorProfit=500;menu.refresh(j,filter,"",NOW+611);
        check(menu.options.equals(List.of("Pear")),"flat cutoff applies to dips");
        menu.refresh(j,filter,"",NOW+2500);
        check(menu.options.isEmpty(),"stale dips suppressed");
    }
    static void competition(Wayfinder wf,MarketList menu){
        String key="Sewer Key";
        var low=ask(key,9700,1,NOW);
        var near=ask(key,10000,2,NOW);
        var pair=new Journal.Offer(key,2,20000,2,1,false,"seen",NOW);
        var high=ask(key,16000,3,NOW);
        var j=wf.journal=new Journal(null);
        j.dipAlerts=true;
        for(int i=1;i<=6;i++)PriceTrend.add(j.data,ask(key,17117,i,NOW-i*900L));
        for(var rival:List.of(near,pair,ask(key,9700,3,NOW),ask(key,16000,1,NOW),
                ask(key,16000,0,NOW),ask(key,16000,3,NOW-1800),ask(key,16000,3,NOW+1),
                high.missed(),high.checked(false),ask("Other",16000,3,NOW),
                new Journal.Offer(key,1,16000,4,1,true,"listed",NOW))){
            j.data.history=new ArrayList<>();
            j.recordOffers(List.of(low,rival),NOW);
            menu.refresh(j,4,"@player1",NOW);
            check(j.toast.isEmpty()&&menu.options.isEmpty(),"require a recent independent gap "+rival);
        }
        j.data.history=new ArrayList<>();
        j.recordOffers(List.of(high,near,low),NOW);
        check(j.toast.isEmpty(),"use the closest rival regardless of row order");
        var gap=PriceTrend.anomaly(j.data,low,NOW,1,0);
        check(gap!=null&&gap.percent()==3&&gap.saving()==300&&gap.nextAsk()==10000&&gap.historical()==17117,
            "9,700 vs 10,000 has a three percent gap, not 43 percent");
        j.data.history=List.of(low,ask(key,10000,1,NOW),high);
        check(PriceTrend.anomaly(j.data,low,NOW,30,0)==null,"second stack from the seller also limits the gap");
        j.data.history=new ArrayList<>();
        j.recordOffers(List.of(low),NOW);
        check(j.toast.isEmpty(),"historical prices alone cannot trigger an alert");
        j.recordOffers(List.of(ask(key,10000,2,NOW+44)),NOW+44);
        menu.refresh(j,4,"",NOW+44);
        check(j.toast.isEmpty()&&menu.options.isEmpty(),"later rival rules out both offers");
        j.data.history=new ArrayList<>();
        j.recordOffers(List.of(low,high),NOW);
        check(j.toast.contains("39%")&&j.toast.contains("16,000"),"use the lower recent price");
        j.recordOffers(List.of(ask(key,10000,2,NOW+905)),NOW+905);
        menu.refresh(j,4,"@player1",NOW+905);
        check(menu.options.isEmpty(),"late undercut in a different window invalidates the old result even in seller view");
        j.toast="";
        for(boolean undercut:List.of(true,false)){
            j.data.history=new ArrayList<>();
            j.recordOffers(List.of(low,high),NOW);
            check(j.toast.contains("39%"),"visible offers trigger an immediate local comparison");
            j.recordOffers(List.of(undercut?near:ask(key,20000,4,NOW)),NOW+1);
            menu.refresh(j,4,"",NOW+1);
            check(menu.options.isEmpty()==undercut,"recheck the dip when the player views another page");
            j.toast="";
        }
    }
    static void exits(Wayfinder wf,MarketList menu,Path path){
        var j=wf.journal=new Journal(path);
        var rows=List.of(ask("Apple",10,1,NOW),ask("Apple",20,2,NOW),ask("Apple",30,3,NOW),
            ask("Pear",10,1,NOW),ask("Pear",12,1,NOW),ask("Pear",13,1,NOW));
        j.recordOffers(rows,NOW);
        j.compareBrowse(found(rows),NOW);
        check(j.data.history.getFirst().rank().place()==1,"lowest offer ranked");
        j.compareBrowse(Set.of(),NOW+10);
        check(j.data.history.stream().noneMatch(Journal.Offer::possibleSale),"one miss is insufficient");
        j.compareBrowse(Set.of(),NOW+20);
        check(j.data.history.stream().filter(Journal.Offer::possibleSale).count()==1,"only cheap multi-seller asks");
        var sale=new Sales.Receipt("",0,12000,NOW+21);
        j.receipt(sale);j.receipt(sale);
        j.flush(Runnable::run);
        j=wf.journal=new Journal(path);
        check(j.issue.isEmpty()&&j.data.history.getFirst().possibleSale(),"possible sale survives restart");
        int filter=5;menu.refresh(j,filter,"",NOW+22);
        check(menu.options.equals(List.of(MarketList.RECEIPTS,"Apple"))&&menu.receiptTotal.equals("24,000 gems"),"only real receipts count, including simultaneous ones");
        menu.refresh(j,filter,"@player1",NOW+22);
        check(menu.options.equals(List.of("Apple")),"seller filter");
        j.recordOffers(List.of(ask("Apple",10,1,NOW+30)),NOW+30);
        check(j.data.history.stream().noneMatch(Journal.Offer::possibleSale),"return clears inference");
        var remaining=List.of(ask("Apple",20,2,NOW+31),ask("Apple",30,3,NOW+31));
        j.recordOffers(remaining,NOW+31);
        j.recordOffers(List.of(ask("Apple",10,1,NOW+32)),NOW+32);
        j.data.history=MarketEvidence.rankRecent(j.data.history,NOW+32);
        check(j.data.history.getLast().rank().place()==1,"remember the price rank before fresh asks disappear");
        for(int i=0;i<3;i++){
            j.estimateBrowse(Set.of(),NOW+40+i);
            var item=j.data.history.getLast();
            check(item.possibleSale()==(i==2)&&item.state().equals("seen"),"estimates need three passes and never set sold or missing");
        }
        j.receipt(new Sales.Receipt("",0,500,NOW+31*86400));
        check(j.data.receipts.size()==1,"expire receipts separately");
    }
    static void run()throws Exception{
        var folder=Files.createTempDirectory("wf-market-features");
        var wf=new Wayfinder();
        try{
            wf.prefs=new Prefs(folder);
            wf.journal=new Journal(null);
            var menu=new MarketList();
            cards(wf,menu);learning();drops(wf,menu);competition(wf,menu);exits(wf,menu,folder.resolve("sales.json"));
            var original=folder.resolve("journal-sample.json");
            var backup=folder.resolve("journal-sample.json.pre-market.bak");
            String legacy="{\"prices\":{\"0\":{\"Coal\":{\"sum\":50,\"count\":2}}}}";
            Files.writeString(original,legacy);
            new Journal(original).flush(Runnable::run);
            check(Files.readString(backup).equals(legacy)&&new Journal(original).data.prices.isEmpty(),"legacy journal backed up on migration");
            Files.delete(backup);Files.delete(original);
            System.out.println("Card payouts, dip and vendor ranking, receipts and public-sale estimates passed.");
        }finally{
            wf.worker.shutdownNow();
            Files.deleteIfExists(folder.resolve("sales.json"));
            Files.deleteIfExists(folder.resolve("timers.tsv"));
            Files.delete(folder);
        }
    }
}
