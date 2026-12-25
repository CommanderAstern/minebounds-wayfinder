package wayfinder;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.GZIPInputStream;
import com.google.gson.Gson;
import wayfinder.Atlas.*;

/** Public, offline index. Stable display keys disambiguate card variants and mob/item names. */
final class Codex {
    record Row(String label,String info,String cost,String target,int amount) {
        boolean matches(String q){return q.isEmpty()||lower(label+" "+info+" "+cost).contains(q);}
    }
    record Spot(String label,int x,int y,int z) {
        Place place(String title){
            return new Place("codex:"+x+","+y+","+z,"pin",title+" · "+label,
                new Point(x,y,z),"Codex","",List.of(),List.of(),List.of(),List.of());
        }
    }
    record Entry(String name,int tab,String category,String sub,String note,String tags,
                 int icon,String vanilla,List<Row> rows,List<Spot> spots) {}
    static final String[] TABS={"Items","NPCs","Mobs"};
    static final String[][] FILTER={{"All","Recipe","Shop","Mines","Drops"},
        {"All","Shops","Services"},{"All","Aggressive","Reactive","Passive","Wildlife"}};
    final Map<String,Entry> entries=new LinkedHashMap<>();
    final Map<String,List<Row>> uses=new HashMap<>();
    final Map<String,String> byTitle=new HashMap<>();
    private final Map<String,String> search=new HashMap<>();
    private final List<Entry> order=new ArrayList<>();
    static String lower(String s){return s.toLowerCase(Locale.ROOT);}
    Codex(){
        try(var in=new InputStreamReader(new GZIPInputStream(Objects.requireNonNull(
            Codex.class.getResourceAsStream("/wf-codex.gz"))),StandardCharsets.UTF_8)){
            for(Entry e:new Gson().fromJson(in,Entry[].class)){
                if(entries.put(e.name,e)!=null)throw new IOException("Duplicate key");
                if(e.tab==0)byTitle.put(lower(e.name),e.name);
                var words=new StringBuilder(e.name+" "+e.category+" "+e.sub+" "+e.tags);
                for(var r:e.rows){
                    if(e.tab!=0||r.amount==0)words.append(' ').append(r.label);
                    if(r.amount>0&&!r.target.isEmpty())
                        uses.computeIfAbsent(r.target,k->new ArrayList<>()).add(new Row(e.name,e.category,"×"+r.amount,e.name,0));
                }
                for(var p:e.spots)words.append(' ').append(p.label);
                search.put(e.name,lower(words.toString()));
            }
        }catch(IOException ex){throw new UncheckedIOException(ex);}
        // Keep frequently used examples at the start while leaving the rest in wiki order.
        var preferred=List.of("Lynx Claws","Snap Trap","Chest","Diamond Ore","Lynx Pelt","Feral Claw",
            "Card Pack","Basic Thread","Compound Bow","Diamond Sword","Sawyer","Lynx","Crystal Elk");
        order.addAll(entries.values());
        order.sort(Comparator.comparingInt(e->{
            int i=preferred.indexOf(e.name);
            return i>=0?i:e.tab==1?1000-e.rows.size():1000;
        }));
    }
    List<Entry> filter(int tab,int filter,String text,Set<String> saved){
        String q=lower(text.strip()),group=FILTER[tab][filter];
        return order.stream().filter(e->e.tab==tab&&(filter==0||group.equals(e.category))&&
            (saved==null||saved.contains(e.name))&&search.get(e.name).contains(q)).toList();
    }
    List<Row> details(Entry e,boolean onlyUses,String text){
        String q=lower(text.strip());
        var linked=uses.getOrDefault(e.name,List.of());
        var result=new ArrayList<Row>();
        if(!onlyUses)for(var r:e.rows)if(r.matches(q))result.add(r);
        for(var r:linked)if(r.matches(q))result.add(new Row(r.label,"Used in · "+r.info,r.cost,r.target,0));
        return result;
    }
    Set<String> saved(Prefs prefs){
        var names=new LinkedHashSet<>(List.of(prefs.values.getProperty("codexPins","").split("\\|")));
        names.retainAll(entries.keySet());
        return names;
    }
}
