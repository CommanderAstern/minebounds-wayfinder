package wayfinder;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.GZIPInputStream;
import com.google.gson.Gson;

final class Book {
    record Stat(String name,String[] values){String at(int level){return values[values.length==1?0:level-1];}}
    record Mutation(String name,int cost,String effect){}
    record Enchant(String name,int icon,int tier,int weight,String description,int level,int unlock,boolean known,
                   int[] prices,boolean[] seen,List<Stat> stats,List<Mutation> mutations){
        int cost(int from,int to){return prices[to-1]-prices[from-1];}
    }
    static final List<Enchant> all=load();
    static List<Enchant> load(){
        try(var r=new InputStreamReader(new GZIPInputStream(Book.class.getResourceAsStream("/wf-book.gz")),StandardCharsets.UTF_8)){
            return List.of(new Gson().fromJson(r,Enchant[].class));
        }catch(IOException e){throw new UncheckedIOException(e);}
    }
    static String fmt(long n){return String.format(Locale.US,"%,d",n);}
    static String price(double d){return Math.rint(d)==d?fmt((long)d):String.format(Locale.US,"%,.2f",d);}
}
