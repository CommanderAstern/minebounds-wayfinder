package wayfinder;

import java.util.*;

// Local nearest-neighbour regression. Each example asks what the next
// recorded unit low was, relative to the preceding three-window median.
// It has no sale labels and never supplies a vendor value.
final class AskModel {
    private static final int K=16,MIN_EXAMPLES=40,MAX_EXAMPLES=512;
    private record Pattern(double last,double previous,double level,double spread){
        double distance(Pattern x){
            return Math.abs(last-x.last)+.5*Math.abs(previous-x.previous)
                +Math.abs(level-x.level)+Math.abs(spread-x.spread);
        }
    }
    private record Example(Pattern pattern,double ratio){}
    private final ArrayList<Example> training=new ArrayList<>();
    int size(){return training.size();}

    // Input is most recent first. Log ratios let a cheap block and an
    // expensive item contribute similar price movements without pooling gems.
    private static Pattern pattern(double[] series,double recent,double typical){
        double[] dev=new double[series.length];
        for(int i=0;i<dev.length;i++)dev[i]=Math.abs(Math.log(series[i]/recent));
        Arrays.sort(dev);
        return new Pattern(Math.log(series[0]/recent),Math.log(series[1]/recent),Math.log(typical/recent),
            (dev[(dev.length-1)/2]+dev[dev.length/2])*.5);
    }
    private record Tick(long time,double price){}
    // Only closed windows before the candidate are available. Stop after
    // a bounded number of examples, even for a heavily scanned account.
    private AskModel(NavigableMap<Long,Map<String,PriceTrend.Sample>> prior){
        var history=new HashMap<String,List<Tick>>();
        for(var bucket:prior.entrySet())for(var e:bucket.getValue().entrySet()){
            if(e.getValue().valid()&&CardIdentity.identifiable(e.getKey()))
                history.computeIfAbsent(e.getKey(),k->new ArrayList<>()).add(new Tick(bucket.getKey(),e.getValue().low()));
        }
        // Round robin over items, taking their most recent outcomes first.
        var series=history.values().stream().filter(v->v.size()>=6).toList();
        for(int i=0;training.size()<MAX_EXAMPLES;i++){
            boolean more=false;
            for(var ticks:series){
                int n=Math.min(ticks.size()-i-1,24);
                if(n<5)continue;
                more=true;
                Tick next=ticks.get(i);
                if(next.time-ticks.get(i+1).time>86400)continue;
                double[] prices=new double[n];
                for(int j=0;j<n;j++)prices[j]=ticks.get(i+j+1).price;
                double[] sorted=prices.clone();
                Arrays.sort(sorted,0,3);
                double recent=sorted[1];
                Arrays.sort(sorted);
                double typical=(sorted[(n-1)/2]+sorted[n/2])*.5;
                training.add(new Example(pattern(prices,recent,typical),next.price/recent));
                if(training.size()==MAX_EXAMPLES)return;
            }
            if(!more)return;
        }
    }
    static AskModel trained(Journal.Data data,long end,NavigableMap<Long,Map<String,PriceTrend.Sample>> prior){
        var cache=data.models;
        var model=cache.get(end);
        if(model==null){
            if(cache.size()>=3)cache.pollFirstEntry();
            model=new AskModel(prior);
            cache.put(end,model);
        }
        return model;
    }
    double reference(double[] series,double recent,double typical){
        double cap=Math.min(series[0],recent);
        if(training.size()<MIN_EXAMPLES)return Math.min(cap,typical);
        Pattern target=pattern(series,recent,typical);
        double[] distances=new double[K],ratios=new double[K];
        Arrays.fill(distances,Double.POSITIVE_INFINITY);
        for(var e:training){
            double d=target.distance(e.pattern);
            if(d>=distances[K-1])continue;
            int i=K-1;
            while(i>0&&d<distances[i-1]){
                distances[i]=distances[i-1];ratios[i]=ratios[i-1];i--;
            }
            distances[i]=d;ratios[i]=e.ratio;
        }
        Arrays.sort(ratios);
        double factor=(ratios[K/2-1]+ratios[K/2])*.5;
        return Math.min(cap,recent*factor);
    }
}
