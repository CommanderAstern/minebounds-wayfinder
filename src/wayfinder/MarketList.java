package wayfinder;

import java.util.*;

// One filtered view of the local journal, rebuilt on changes and expiry.
// Keep sorting and scoring out of the render loop.
final class MarketList {
    static final String RECEIPTS="Your receipts";
    List<String> options=List.of();
    List<Journal.Offer> marketHistory;
    List<Sales.Receipt> marketReceipts;
    List<Sales.Receipt> receipts=List.of();
    String receiptTotal="";
    long marketRefresh;
    final Map<String,List<Journal.Offer>> groups=new LinkedHashMap<>();
    final Map<Journal.Offer,PriceTrend.Deal> dips=new IdentityHashMap<>();
    void refresh(Journal j,int marketFilter,String term,long now){
        groups.clear();dips.clear();marketHistory=j.data.history;marketReceipts=j.data.receipts;
        marketRefresh=now+30;
        boolean bySeller=term.startsWith("@");
        String seller=bySeller?term.substring(1).strip():"";
        if(marketFilter==5&&!bySeller){
            receipts=marketReceipts.reversed().stream().filter(r->r.seen()<=now&&now-r.seen()<30L*86400&&
                (term.isEmpty()||CardIdentity.matches(r.name(),term))).toList();
            var sum=java.math.BigInteger.ZERO;
            for(var r:receipts)sum=sum.add(java.math.BigInteger.valueOf(r.total()));
            receiptTotal=String.format(Locale.US,"%,d gems",sum);
            if(term.isEmpty()||!receipts.isEmpty())groups.put(RECEIPTS,List.of());
        }
        var detector=marketFilter==4?new PriceTrend.Detector(j.data,now):null;
        var scores=new IdentityHashMap<Journal.Offer,Long>();
        for(var o:marketHistory.reversed()){
            if(o.seen()>now||now-o.seen()>=604800||marketFilter==2&&!o.own()||marketFilter==1&&!j.data.limits.containsKey(o.name()))continue;
            if(bySeller&&(o.listedBy().isBlank()||!o.listedBy().toLowerCase(Locale.ROOT).contains(seller)))continue;
            if(marketFilter==5&&(!o.possibleSale()||RECEIPTS.equals(o.name())))continue;
            if(marketFilter==3||marketFilter==4){
                if(o.own()||o.absent()||now-o.seen()>=PriceTrend.RECENT)continue;
                if(marketFilter==3){
                    long profit=j.gross(o,now);
                    if(profit<=0)continue;
                    scores.put(o,profit);
                }else{
                    var dip=detector.anomaly(o,j.dipPercent,j.vendorProfit);
                    if(dip==null)continue;
                    dips.put(o,dip);scores.put(o,dip.saving());
                }
                marketRefresh=Math.min(marketRefresh,o.seen()+PriceTrend.RECENT);
            }
            groups.computeIfAbsent(o.name(),k->new ArrayList<>()).add(o);
        }
        if(!bySeller&&marketFilter<2)for(var k:j.data.limits.keySet())groups.putIfAbsent(k,List.of());
        var filtered=groups.keySet().stream().filter(n->bySeller||marketFilter==5&&RECEIPTS.equals(n)||CardIdentity.matches(n,term));
        if(!scores.isEmpty()){
            var order=Comparator.<Journal.Offer>comparingLong(scores::get).reversed();
            for(var rows:groups.values())rows.sort(order);
            filtered=filtered.sorted((l,r)->order.compare(groups.get(l).getFirst(),groups.get(r).getFirst()));
        }
        options=filtered.toList();
    }
}
