package wayfinder;

import java.util.*;

// A listing contributes once per quarter hour. Keep previous windows even when
// a later scan refreshes the listing or evicts it from the recent offers list.
final class PriceTrend {
    static final int STEP=900;
    record Sample(double sum,int count){
        Sample plus(Sample other){return new Sample(sum+other.sum,count+other.count);}
        double mean(){return sum/count;}
    }
    record Graph(long start,int stride,Sample[] points,double low,double high){}
    static long window(long second){return Math.floorDiv(second,STEP)*STEP;}
    static void add(Journal.Data data,Journal.Offer offer){
        if(offer.own()||offer.quantity()<1||offer.total()<1)return;
        data.prices.computeIfAbsent(window(offer.seen()),k->new HashMap<>())
            .merge(offer.name(),new Sample(offer.unit(),1),Sample::plus);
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
            if(s==null||s.count<=0||!Double.isFinite(s.sum))continue;
            int i=(int)((entry.getKey()-start)/stride);
            points[i]=points[i]==null?s:points[i].plus(s);
        }
        double lo=Double.POSITIVE_INFINITY,hi=0;
        for(var s:points)if(s!=null){lo=Math.min(lo,s.mean());hi=Math.max(hi,s.mean());}
        return new Graph(start,stride,points,lo,hi);
    }
}
