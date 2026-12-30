package wayfinder;

import java.util.*;

final class PriceTrendTest {
    static final long STEP=PriceTrend.STEP,NOW=2_000*STEP;
    static final String COMMON="Villager Card · Common #07",RARE="Villager Card · Rare #09";
    private static void check(boolean ok,String why){
        if(!ok)throw new AssertionError(why);
    }
    private static Journal.Offer ask(String name,int quantity,long total,int seller,long time){
        return new Journal.Offer(name,quantity,total,seller,1,false,"seen",time,"",true);
    }
    // Most recent first, in distinct completed windows.
    private static Journal.Data series(String name,int... prices){
        var data=new Journal.Data();
        for(int i=0;i<prices.length;i++)
            PriceTrend.add(data,ask(name,1,prices[i],i+1,NOW-(i+1)*STEP));
        return data;
    }
    static void run(){
        var data=new Journal.Data();
        PriceTrend.add(data,ask(COMMON,4,101,1,NOW));
        PriceTrend.add(data,ask(COMMON,2,500,2,NOW));
        PriceTrend.add(data,ask(COMMON,3,60,1,NOW-2*STEP));
        PriceTrend.add(data,ask(RARE,5,2000,1,NOW));
        PriceTrend.add(data,ask("Villager Card",1,1,1,NOW));
        PriceTrend.add(data,new Journal.Offer(COMMON,1,1,0,1,true,"listed",NOW,"",true));
        var graph=PriceTrend.graph(data,COMMON,NOW,0);
        check(graph.low()==20&&graph.high()==25.25&&graph.points()[22]==null,"floor range and gaps");
        check(graph.points()[23].low()==25.25&&graph.points()[23].count()==2,"fractional stack unit");
        check(PriceTrend.graph(data,COMMON,NOW,1).points()[23].low()==20,"hourly low");
        check(PriceTrend.graph(data,COMMON,NOW,2).points()[27].low()==20,"six-hour low");
        check(PriceTrend.graph(data,RARE,NOW,0).low()==400&&data.prices.get(NOW).size()==2,"exact card editions");
        var loaded=Journal.JSON.fromJson(Journal.JSON.toJson(data),Journal.Data.class);
        check(!PriceTrend.migrate(loaded)&&loaded.prices.equals(data.prices),"persisted floor");

        String old="""
            {"prices":{"0":{"Stone":{"sum":500,"count":2},"Coal":{"sum":120,"count":2},
            "Glass":{"sum":80,"count":1},"Villager Card":{"sum":12,"count":1}}}}
            """;
        var legacy=Journal.JSON.fromJson(old,Journal.Data.class);
        legacy.history.addAll(List.of(ask("Stone",2,200,1,10),ask("Stone",1,400,2,12),
            ask("Coal",1,110,3,14),ask("Villager Card",1,12,4,16)));
        check(PriceTrend.migrate(legacy),"old format recognized");
        var items=legacy.prices.get(0L);
        check(items.keySet().equals(Set.of("Stone","Glass")),"no guessed mean, partial or unknown card");
        check(items.get("Stone").low()==100&&items.get("Glass").low()==80,"reconstructed exact prices");
        check(!PriceTrend.migrate(legacy),"migration only once");
        var empty=new Journal.Data();
        empty.history.addAll(legacy.history);
        check(PriceTrend.migrate(empty)&&empty.prices.get(0L).size()==2,"history-only migration");

        var cheap=ask(COMMON,4,280,9,NOW);
        var stable=series(COMMON,100,101,99,100,100_000);
        var comparison=List.of(cheap,ask(COMMON,1,105,10,NOW));
        stable.history.addAll(comparison);
        PriceTrend.add(stable,ask(COMMON,1,10,9,NOW));
        var detector=new PriceTrend.Detector(stable,NOW);
        check(new PriceTrend.Deal(100,105,30,120,5).equals(detector.anomaly(cheap,30,120)),"stack saving and inflated outlier");
        check(detector.anomaly(cheap,31,0)==null&&detector.anomaly(cheap,30,121)==null,"thresholds");
        check(detector.anomaly(ask(RARE,4,280,9,NOW),30,0)==null,"no cross-edition alerts");
        check(detector.anomaly(cheap.checked(false),30,0)==null&&detector.anomaly(cheap.missed(),30,0)==null,
              "no damaged or disappeared offers");
        check(detector.anomaly(new Journal.Offer(COMMON,1,10,1,1,true,"listed",NOW,"",true),30,0)==null,"own listing");
        for(var insufficient:List.of(series(COMMON,100,100,100,100),series(COMMON,100,80,120,50,200),
                                      series(COMMON,80,80,100,100,100,100,100))){
            insufficient.history.addAll(comparison);
            check(PriceTrend.anomaly(insufficient,cheap,NOW,30,0)==null,"sparse, volatile or falling market");
        }
        var seller=new Journal.Data();
        seller.history.addAll(comparison);
        for(int i=1;i<=8;i++)PriceTrend.add(seller,ask(COMMON,1,100,1,NOW-i*STEP));
        check(PriceTrend.anomaly(seller,cheap,NOW,30,0)==null,"one seller repeated");
        PriceTrend.add(seller,ask(COMMON,2,200,2,NOW-STEP));
        check(PriceTrend.anomaly(seller,cheap,NOW,30,0)!=null,"two sellers tied");
        var later=ask(COMMON,4,280,9,NOW+86400);
        seller.history=List.of(later,ask(COMMON,1,105,10,NOW+86400));
        check(PriceTrend.anomaly(seller,later,NOW+86400,30,0)==null,"stale price history");
    }
}
