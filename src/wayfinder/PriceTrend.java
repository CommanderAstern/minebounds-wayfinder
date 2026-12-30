package wayfinder;

import java.util.*;

// A listing contributes once per quarter hour. Keep previous windows even when
// a later scan refreshes the listing or evicts it from the recent offers list.
final class PriceTrend {
    static final int STEP=900;
    record Sample(double sum,int count,double low,int seller,boolean tied){
        Sample plus(Sample other){
            Sample best=low<other.low||low==other.low&&seller!=0?this:other;
            boolean shared=low==other.low&&(tied||other.tied||seller!=0&&other.seller!=0&&seller!=other.seller);
            return new Sample(sum+other.sum,count+other.count,best.low,best.seller,best.tied||shared);
        }
        boolean valid(){return count>0&&low>0&&low<=sum&&Double.isFinite(sum);}
        double mean(){return sum/count;}
    }
    record Graph(long start,int stride,Sample[] points,double low,double high){}
    static long window(long second){return Math.floorDiv(second,STEP)*STEP;}
    static void add(Journal.Data data,Journal.Offer offer){
        if(offer.own()||offer.quantity()<1||offer.total()<1||!CardIdentity.identifiable(offer.name()))return;
        data.editWindow(window(offer.seen()))
            .merge(offer.name(),new Sample(offer.unit(),1,offer.unit(),offer.seller(),false),Sample::plus);
    }
    // Called only at load. Older journals stored sums and counts. A single
    // observation is exact, but a multi-ask low needs all original listings.
    static boolean migrate(Journal.Data data){
        boolean empty=data.prices.isEmpty();
        if(!empty&&data.prices.values().stream().flatMap(m->m.entrySet().stream())
                .allMatch(e->e.getValue().valid()&&CardIdentity.identifiable(e.getKey())))return false;
        var recovered=new Journal.Data();
        for(var offer:data.history)add(recovered,offer);
        if(empty){
            if(recovered.prices.isEmpty())return false;
            data.prices=recovered.prices;
        }else{
            data.prices.forEach((time,items)->{
                var exact=recovered.prices.get(time);
                items.replaceAll((item,old)->{
                    if(!CardIdentity.identifiable(item))return null;
                    if(old.valid())return old;
                    Sample seen=exact==null?null:exact.get(item);
                    if(seen!=null&&seen.count==old.count&&Math.abs(seen.sum-old.sum)<1e-9*old.sum)return seen;
                    return old.count==1?new Sample(old.sum,1,old.sum,0,false):null;
                });
                items.values().removeIf(Objects::isNull);
            });
            data.prices.values().removeIf(Map::isEmpty);
        }
        if(!data.prices.isEmpty())trim(data,data.prices.lastKey());
        return true;
    }
    static void trim(Journal.Data data,long now){
        data.prices.headMap(window(now)-604800+STEP).clear();
        while(data.prices.size()>672)data.prices.pollFirstEntry();
        // Bound total samples even if displayed item names change on every page.
        long samples=0;
        for(var it=data.prices.descendingMap().values().iterator();it.hasNext();){
            samples+=it.next().size();
            if(samples>65536)it.remove();
        }
    }
    static Graph graph(Journal.Data data,String item,long now,int range){
        int stride=switch(range){case 1->3600;case 2->21600;default->STEP;};
        int size=range==2?28:24;
        long start=window(now)+STEP-(long)size*stride;
        Sample[] points=new Sample[size];
        for(var entry:data.prices.subMap(start,now+1).entrySet()){
            var s=entry.getValue().get(item);
            if(s==null||!s.valid())continue;
            int i=(int)((entry.getKey()-start)/stride);
            points[i]=points[i]==null?s:points[i].plus(s);
        }
        double lo=Double.POSITIVE_INFINITY,hi=0;
        for(var s:points)if(s!=null){lo=Math.min(lo,s.low);hi=Math.max(hi,s.low);}
        return new Graph(start,stride,points,lo,hi);
    }

    // Both prices are observed/estimated asks, never a guaranteed payout.
    static final int RECENT=1800;
    record Deal(double historical,double nextAsk,int percent,long saving,int windows){
        double baseline(){return Math.min(historical,nextAsk);}
    }
    static Deal anomaly(Journal.Data data,Journal.Offer offer,long now,int minPercent,long minProfit){
        return new Detector(data,now).anomaly(offer,minPercent,minProfit);
    }
    // Compare the two lowest distinct listings in the merged public journal.
    // Repeated stacks from one seller can narrow a gap but cannot establish it.
    private static final class Competition {
        Journal.Offer lowest;
        double second=Double.POSITIVE_INFINITY;
        boolean independent;
        void add(Journal.Offer o){
            if(lowest==null){lowest=o;return;}
            if(lowest.seller()!=o.seller())independent=true;
            if(o.unit()<lowest.unit()){
                second=lowest.unit();lowest=o;
            }else second=Math.min(second,o.unit());
        }
    }
    // Build once per refreshed view or pass, before any user-supplied filtering.
    static final class Detector {
        private record Floor(double baseline,double quartile,double mad,int count){}
        private static final Floor NONE=new Floor(0,0,0,0);
        private final Map<String,Floor> cache=new HashMap<>();
        private final Map<String,Competition> recent=new HashMap<>();
        private final Journal.Data data;
        private final long now;
        Detector(Journal.Data data,long now){
            this.data=data;
            this.now=now;
            for(var o:data.history){
                if(o.seen()>now||now-o.seen()>=RECENT||o.absent()||o.quantity()<1||o.total()<1||
                    !MarketEvidence.comparable(o))continue;
                recent.computeIfAbsent(o.name(),k->new Competition()).add(o);
            }
        }
        private static double median(double[] sorted,int n){
            return (sorted[(n-1)/2]+sorted[n/2])*.5;
        }
        private Floor reference(String item,long end){
            // Later sightings can invalidate a dip, but never train its history.
            var prior=data.prices.subMap(end-604800+STEP,true,end,false).descendingMap();
            Sample[] samples=new Sample[24];
            int n=0;
            for(var entry:prior.entrySet()){
                var s=entry.getValue().get(item);
                if(s==null||!s.valid())continue;
                if(n==0&&now-entry.getKey()>86400)return NONE;
                samples[n++]=s;
                if(n==samples.length)break;
            }
            if(n<5)return NONE;
            double[] lows=new double[n];
            for(int i=0;i<n;i++)lows[i]=samples[i].low;
            double[] ordered=lows.clone();
            // Don't call a market-wide price drop a bargain. The three newest
            // observations can lower the reference but never raise it.
            Arrays.sort(lows,0,3);
            double recent=lows[1];
            Arrays.sort(lows);
            double typical=median(lows,n),quartile=lows[(n-1)/4];
            double baseline=AskModel.trained(data,end,prior).reference(ordered,recent,typical);
            // Repeated scans of a lone inflated ask aren't independent evidence.
            int seller=0;
            boolean supported=false;
            for(int i=0;i<n;i++){
                var s=samples[i];
                lows[i]=Math.abs(s.low-typical);
                if(Math.abs(s.low-baseline)>.30*baseline||s.seller==0)continue;
                if(s.tied||seller!=0&&seller!=s.seller)supported=true;
                seller=s.seller;
            }
            if(!supported)return NONE;
            Arrays.sort(lows);
            return new Floor(baseline,quartile,median(lows,n),n);
        }
        Deal anomaly(Journal.Offer offer,int minPercent,long minProfit){
            var book=recent.get(offer.name());
            if(book==null||!book.independent||!offer.equals(book.lowest))return null;
            double ask=offer.unit();
            if(ask>=book.second)return null;
            Floor f=cache.computeIfAbsent(offer.name(),k->reference(k,window(offer.seen())));
            if(ask>=f.quartile||f.baseline-ask<3*f.mad)return null;
            double value=Math.min(f.baseline,book.second)*offer.quantity();
            if(value>=Long.MAX_VALUE)return null;
            long saving=(long)value-offer.total();
            int percent=Math.min(99,(int)(100*(value-offer.total())/value+1e-9));
            if(saving<Math.max(1,minProfit)||percent<Math.max(1,minPercent))return null;
            return new Deal(f.baseline,book.second,percent,saving,f.count);
        }
    }
}
