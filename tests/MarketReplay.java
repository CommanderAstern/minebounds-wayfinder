package wayfinder;

import java.nio.file.*;
import java.util.*;

// Optional read-only walk-forward evaluation. Only prints aggregate errors.
// Never used by the client. The input must be a Wayfinder journal.
final class MarketReplay {
    static class Scores {
        int count,high;
        double error;
        void compare(double guess,double target){
            error+=Math.abs(Math.log(guess/target));
            if(guess>target*1.3)high++;
            count++;
        }
        void report(String title){
            if(count>0)System.out.printf(Locale.ROOT,"%s   N=%d   mean absolute log error %.3f   over 30%% too high %d (%.1f%%)%n",
                title,count,error/count,high,100.0*high/count);
        }
    }
    public static void main(String[] args){
        if(args.length!=1||!Files.isRegularFile(Path.of(args[0])))throw new IllegalArgumentException("Expected one journal");
        var j=new Journal(Path.of(args[0]));
        if(!j.issue.isEmpty())throw new IllegalArgumentException(j.issue);
        var data=j.data;
        var avg=new Scores();var last=new Scores();var recent=new Scores();var estimate=new Scores();
        System.out.println("Exact lows "+data.prices.values().stream().mapToInt(Map::size).sum());
        for(var window:data.prices.entrySet()){
            long end=window.getKey();
            var earlier=data.prices.subMap(end-604800+PriceTrend.STEP,true,end,false).descendingMap();
            var model=AskModel.trained(data,end,earlier);
            if(model.size()<40)continue;
            for(var item:window.getValue().entrySet()){
                var lows=new double[24];int n=0;
                for(var e:earlier.entrySet()){
                    var price=e.getValue().get(item.getKey());
                    if(price==null)continue;
                    if(n==0&&end-e.getKey()>86400)break;
                    lows[n++]=price.low();
                    if(n==lows.length)break;
                }
                if(n<5)continue;
                var sorted=Arrays.copyOf(lows,n);
                Arrays.sort(sorted,0,3);
                double med3=sorted[1],target=item.getValue().low();
                Arrays.sort(sorted);
                double typical=(sorted[(n-1)/2]+sorted[n/2])*.5;
                avg.compare(Arrays.stream(sorted).average().getAsDouble(),target);
                last.compare(lows[0],target);
                recent.compare(med3,target);
                estimate.compare(model.reference(Arrays.copyOf(lows,n),med3,typical),target);
            }
        }
        avg.report("Average");last.report("Last");recent.report("Recent median");estimate.report("Local model");
    }
}
