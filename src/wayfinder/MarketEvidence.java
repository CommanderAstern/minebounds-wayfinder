package wayfinder;

import java.util.*;

// Rank against the offers visible BEFORE a listing disappears. Re-ranking
// against today's remaining asks would make removed listings look cheaper.
final class MarketEvidence {
    record Rank(int place,int size,int misses){
        boolean valid(){return size>=3&&size<=3000&&place>0&&place<=(size+3)/4&&misses>=0&&misses<=3;}
        Rank missed(){return misses==3?this:new Rank(place,size,misses+1);}
    }

    static boolean comparable(Journal.Offer o){
        return !o.own()&&o.vendorEligible()&&o.seller()!=0&&CardIdentity.identifiable(o.name());
    }

    private static Map<String,Rank> ranks(List<Journal.Offer> history,Set<String> found,long started){
        // A seller listing many identical stacks gets a single vote. Keep the
        // cheapest unit ask for each seller and require actual price variation.
        var items=new HashMap<String,Map<Integer,Journal.Offer>>();
        for(var o:history){
            if(o.seen()<started||o.absent()||!comparable(o)||found!=null&&!found.contains(o.signature()))continue;
            items.computeIfAbsent(o.name(),k->new HashMap<>()).merge(o.seller(),o,
                (a,b)->a.unit()<=b.unit()?a:b);
        }
        var result=new HashMap<String,Rank>();
        for(var book:items.values()){
            if(book.size()<3)continue;
            var sorted=new ArrayList<>(book.values());
            sorted.sort(Comparator.comparingDouble(Journal.Offer::unit));
            int n=sorted.size(),place=1;
            for(int i=0;i<(n+3)/4;i++){
                var o=sorted.get(i);
                if(o.unit()==sorted.getLast().unit())break;
                if(i>0&&o.unit()!=sorted.get(i-1).unit())place=i+1;
                result.put(o.signature(),new Rank(place,n,0));
            }
        }
        return result;
    }

    // A cheap new listing may disappear before the next full pass. Capture
    // its position against recently observed asks without counting any misses.
    static List<Journal.Offer> rankRecent(List<Journal.Offer> history,long started){
        var ranks=ranks(history,null,started-1800);
        var updated=new ArrayList<Journal.Offer>(history.size());
        for(var o:history){
            var rank=o.seen()>=started&&!o.own()&&!o.absent()?ranks.get(o.signature()):null;
            updated.add(rank==null?o:o.ranked(rank));
        }
        return updated;
    }
    static List<Journal.Offer> compare(List<Journal.Offer> history,Set<String> found,long started,boolean exact){
        var ranks=ranks(history,found,started);
        var next=new ArrayList<Journal.Offer>(history.size());
        for(var o:history){
            if(o.own()){next.add(o);continue;}
            String signature=o.signature();
            if(found.contains(signature)){
                next.add(o.ranked(o.seen()<started?null:ranks.get(signature)));
                continue;
            }
            // A lost card tooltip must not make its identified version "sell".
            if(o.seen()>=started||!CardIdentity.identifiable(o.name())||
                CardIdentity.resolved(o.name())&&found.contains(CardIdentity.base(o.name())+signature.substring(o.name().length()))){
                next.add(o);
                continue;
            }
            var row=exact?o.missed():o;
            next.add(o.rank()==null?row:row.ranked(o.rank().missed()));
        }
        return next;
    }
}
