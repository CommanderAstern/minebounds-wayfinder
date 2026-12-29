package wayfinder;
import static wayfinder.Theme.palette;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;
import com.google.gson.Gson;
import wayfinder.Atlas.*;

/** Public, offline index. Stable display keys disambiguate card variants and mob/item names. */
final class Codex {
    static final String ENABLED="codexEnabled";
    static boolean enabled(Prefs prefs){return prefs.on(ENABLED);}
    enum Option {
        BACKGROUND("Background","60%","80%","100%","Clear","35%"),
        FRAMES("Icon frames","Hover","Always"),
        NAMES("NPC & mob names","Show","Hide"),
        PINS("Left bookmarks","Show","Hide"),
        TIPS("Tooltips","Full","Name","Off"),
        HINTS("Shortcut hint","Show","Hide"),
        SORT("Sort order","Default","A to Z","Z to A","Saved first"),
        START("Start tab","Last","Items","NPCs","Mobs"),
        QUERY("Keep search","On","Off"),
        WHEEL("Page scroll","Normal","Reverse","Off"),
        RIGHT("Right click","Save","Uses","Off"),
        KEYS("Hotkeys","On","Off");

        final String label,key;
        final String[] choices;
        Option(String label,String... choices){
            this.label=label;this.choices=choices;key="codex."+name();
        }
        int index(Prefs p){return p.num(key,1,choices.length)-1;}
        String value(Prefs p){return choices[index(p)];}
        void next(Prefs p){p.set(key,(index(p)+1)%choices.length+1);}
        static final Option[] ALL=values();
        static final int PER_GROUP=6;
    }
    static int background(Prefs p){
        return switch(Option.BACKGROUND.index(p)){
            case 1->palette.color(0xcc091420,palette.bg);case 2->palette.color(0xff091420,palette.bg);case 3->0;case 4->palette.color(0x59091420,palette.bg);default->palette.color(0x99091420,palette.bg);
        };
    }
    static int initialTab(Prefs p,int last){
        int start=Option.START.index(p);
        return start==0?last:start-1;
    }
    static List<Entry> sorted(List<Entry> items,int sort,Set<String> pins){
        if(sort==0)return items;
        Comparator<Entry> byName=Comparator.comparing(Entry::name,String.CASE_INSENSITIVE_ORDER);
        Comparator<Entry> order=switch(sort){
            case 1->byName;case 2->byName.reversed();default->Comparator.comparing(e->!pins.contains(e.name()));
        };
        return items.stream().sorted(order).toList();
    }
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
                 int icon,String vanilla,List<Row> rows,List<Spot> spots,List<String> facts,int mb01) {
        String shortTitle(){return mb01==0?name:name+" · "+sub.substring(0,sub.indexOf(" · "));}
    }
    // A bare number can be a price, effect or requirement. Only explicit card
    // references use an exact lookup, so 6/67 never returns 16/67 or 66/67.
    private static final Pattern CARD_NUMBER=Pattern.compile(
        "(?=#|mb01|[0-9]{1,2}/67)(?:mb01\\s*[-–—:]?\\s*)?#?([0-9]{1,2})(?:/67)?(?:\\s+mb01)?");
    static final String[] TABS={"Items","NPCs","Mobs"};
    static final String[][] FILTER={{"All","Recipe","Shop","Mines","Drops","Pinned"},
        {"All","Shops","Services"},{"All","Aggressive","Reactive","Passive","Wildlife"}};
    final Map<String,Entry> entries=new LinkedHashMap<>();
    final Map<String,Entry> portraits=new HashMap<>();
    final Map<String,List<Row>> uses=new HashMap<>();
    final Map<String,String> byTitle=new HashMap<>();
    final Map<Integer,String> cardTitles=new HashMap<>();
    private record SearchEntry(Entry entry,String title,String terms){
        int rank(String q){return title.equals(q)?0:title.startsWith(q)?1:title.contains(q)?2:3;}
    }
    private final List<List<SearchEntry>> tabs=List.of(new ArrayList<>(),new ArrayList<>(),new ArrayList<>());
    static String lower(String s){return s.toLowerCase(Locale.ROOT);}
    // Preserve the combat type and currency while removing resource-pack spacing and icons.
    static String loreLine(String raw){
        var fields=Journal.fields(raw.replace("Ꜹ"," Melee ").replace("ꜹ"," Magic ").replace("ꑛ"," "));
        String line=String.join(" ",fields).replaceAll(" +"," ").strip();
        if(lower(line).startsWith("owner:")||lower(line).startsWith("bound to "))return "";
        return line;
    }
    Codex(){
        try(var in=new InputStreamReader(new GZIPInputStream(Objects.requireNonNull(
            Codex.class.getResourceAsStream("/wf-codex.gz"))),StandardCharsets.UTF_8)){
            for(Entry e:new Gson().fromJson(in,Entry[].class)){
                if(entries.put(e.name,e)!=null)throw new IOException("Duplicate key");
                String title=lower(e.name);
                if(e.tab==0)byTitle.put(title,e.name);
                if(e.mb01>0)cardTitles.put(e.mb01,e.name);
                if(e.tab==2&&e.icon>=0){
                    String key=e.name.endsWith(" · Mob")?e.name.substring(0,e.name.length()-6):e.name;
                    portraits.put(key,e);
                }
                var words=new StringBuilder(e.name+" "+e.category+" "+e.sub+" "+e.tags);
                if(e.tab==0)words.append(' ').append(e.note).append(' ').append(String.join(" ",e.facts));
                for(var r:e.rows){
                    if(e.tab!=0||r.amount==0)words.append(' ').append(r.label);
                    if(r.amount>0&&!r.target.isEmpty())
                        uses.computeIfAbsent(r.target,k->new ArrayList<>()).add(new Row(e.name,e.category,"×"+r.amount,e.name,0));
                }
                for(var p:e.spots)words.append(' ').append(p.label);
                tabs.get(e.tab).add(new SearchEntry(e,title,lower(words.toString())));
            }
        }catch(IOException ex){throw new UncheckedIOException(ex);}
        // Keep frequently used examples at the start while leaving the rest in wiki order.
        var preferred=List.of("Lynx Claws","Snap Trap","Chest","Diamond Ore","Lynx Pelt","Feral Claw",
            "Card Pack","Basic Thread","Compound Bow","Diamond Sword","Sawyer","Lynx","Crystal Elk");
        for(var tab:tabs)tab.sort(Comparator.comparingInt(indexed->{
            var e=indexed.entry;
            int i=preferred.indexOf(e.name);
            return i>=0?i:e.tab==1?1000-e.rows.size():1000;
        }));
    }
    List<Entry> filter(int tab,int filter,String text,Set<String> saved){
        return filter(tab,filter,text,saved,Set.of());
    }
    List<Entry> filter(int tab,int filter,String text,Set<String> saved,Set<String> tracked){
        String q=lower(text.strip()),group=FILTER[tab][filter];
        var reference=CARD_NUMBER.matcher(q);
        int number=tab==0&&reference.matches()?Integer.parseInt(reference.group(1)):-1;
        boolean set=tab==0&&q.equals("mb01");
        var matches=tabs.get(tab).stream().filter(indexed->{
            var e=indexed.entry;
            if(saved!=null&&!saved.contains(e.name))return false;
            boolean match=set?e.mb01>0:number>=0?number>0&&e.mb01==number:indexed.terms.contains(q);
            return match&&(filter==0||group.equals(e.category)||group.equals("Pinned")&&tracked.contains(e.name));
        });
        if(set)matches=matches.sorted(Comparator.comparingInt(e->e.entry.mb01));
        else if(tab==0&&!q.isEmpty())matches=matches.sorted(Comparator.comparingInt(e->e.rank(q)));
        return matches.map(SearchEntry::entry).toList();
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
