package wayfinder;
import java.util.*;
import wayfinder.Atlas.*;

// A single catalogue drives the sidebar, icons and hit tests. Filters never
// remove entries from the saved checklist or change the active walking route.
final class MapIndex {
    static final int ALL=0,SKULLS=1,MINES=2,PLACES=3;
    static final String[] names={"All","Collectibles","Mines","Places"};
    record Entry(Place p,int group,String term,String name,String label){}
    final List<Entry> entries=new ArrayList<>();
    MapIndex(Atlas atlas,Routes routes){
        for(var p:atlas.all.values()){
            if(!p.mobs().isEmpty()&&(p.layer().equals("safe")||p.layer().equals("hostile")))continue;
            add(p);
        }
        for(var p:routes.camps)add(p);
    }
    static boolean skull(Place p){return p!=null&&p.layer().equals("skull");}
    static int group(Place p){return skull(p)?SKULLS:Routes.mine(p)?MINES:PLACES;}
    enum Section {
        MINES("Mines"),SPECIAL("Special mines"),PVP("Deadlands • PvP"),SKULLS("Collectibles"),MOBS("Mobs"),BOSSES("Bosses"),
        NPC("NPCs"),TRADERS("Traders"),TRAVEL("Flight points"),PORTALS("Portals"),OTHER("Other places");
        final String title;
        Section(String title){this.title=title;}
        static Section of(Place p){
            return switch(p.layer()){
                case "mines"->MINES;case "special"->Deadlands.pit(p)?PVP:SPECIAL;case "skull"->SKULLS;
                case "mob"->MOBS;case "boss"->BOSSES;case "npc"->NPC;case "trader"->TRADERS;
                case "flight"->TRAVEL;case "portal"->PORTALS;default->OTHER;
            };
        }
    }
    record Row(Section section,Place place,int count){}
    // Headers are only sidebar rows. Map pins and hit testing always use real places.
    static final class Sidebar {
        final List<Row> lines=new ArrayList<>();
        final Map<Section,Integer> headers=new EnumMap<>(Section.class);
        final EnumSet<Section> folded=EnumSet.noneOf(Section.class);
        boolean grouped;
        void build(List<Place> list,boolean grouped){
            this.grouped=grouped;lines.clear();headers.clear();
            for(int i=0;i<list.size();){
                Section section=Section.of(list.get(i));
                int end=i+1;
                while(end<list.size()&&Section.of(list.get(end))==section)end++;
                if(grouped){
                    headers.put(section,lines.size());
                    lines.add(new Row(section,null,end-i));
                }
                if(!grouped||!folded.contains(section))
                    for(int k=i;k<end;k++)lines.add(new Row(section,list.get(k),0));
                i=end;
            }
        }
        int locate(Place p){
            for(int i=0;i<lines.size();i++)if(lines.get(i).place==p)
                return grouped&&i>0&&lines.get(i-1).place==null?i-1:i;
            return p==null?0:headers.getOrDefault(Section.of(p),0);
        }
        int limit(int slots){
            int max=Math.max(0,lines.size()-slots);
            if(max>0&&slots>1&&grouped&&lines.get(max).place!=null)max++;
            return max;
        }
        Row at(int offset,int slot,int slots){
            if(slot<0||slot>=slots||offset<0||offset>=lines.size())return null;
            Row first=lines.get(offset);
            if(grouped&&slots>1&&first.place!=null){
                if(slot==0)return lines.get(headers.get(first.section));
                slot--;
            }
            return offset+slot<lines.size()?lines.get(offset+slot):null;
        }
    }
    void add(Place p){
        String label=p.label();
        String terms=label+" "+p.type()+" "+p.role()+" "+String.join(" ",p.blocks())+" "+String.join(" ",p.mobs());
        if(Deadlands.pit(p))terms+=" "+Deadlands.TERMS;
        if(skull(p))terms+=" Collectibles Skulls Wardenfall Skull "+p.name();
        if(Routes.mob(p))terms+=" Mobs";
        entries.add(new Entry(p,group(p),Atlas.norm(terms),Atlas.norm(p.name()),label));
    }
    List<Place> search(int layer,String query,Point origin){
        String q=Atlas.norm(query);
        boolean letter=(layer==ALL||layer==MINES)&&q.length()==1&&Character.isLetter(q.charAt(0));
        String mineType=letter?"Mine "+q:null;
        var matches=new ArrayList<Entry>();
        for(var e:entries){
            if(layer!=ALL&&e.group!=layer)continue;
            if(letter?!e.p.type().equalsIgnoreCase(mineType):!e.term.contains(q))continue;
            matches.add(e);
        }
        Comparator<Entry> near=Comparator.comparing((Entry e)->!q.isEmpty()&&!e.name.equals(q))
            .thenComparingDouble(e->origin.dist(e.p.p())).thenComparing(e->e.p.name());
        Comparator<Entry> mine=Comparator.comparing((Entry e)->Section.of(e.p)).thenComparing(Entry::label);
        if(layer==ALL)matches.sort(Comparator.comparing((Entry e)->Section.of(e.p))
            .thenComparing((a,b)->(a.group==MINES?mine:near).compare(a,b)));
        else matches.sort(layer==MINES?mine:near);
        var result=new ArrayList<Place>(matches.size());
        for(var e:matches)result.add(e.p);
        return result;
    }
    static boolean found(Prefs prefs,Place p){return skull(p)&&prefs.on("done."+p.id());}
    static boolean shown(Prefs prefs,Place p){
        return !skull(p)||prefs.values.getProperty("show."+p.id(),found(prefs,p)?"false":"true").equals("true");
    }
    static void check(Prefs prefs,Place p){
        if(!skull(p))return;
        prefs.values.remove("show."+p.id());prefs.toggle("done."+p.id());
    }
    static void eye(Prefs prefs,Place p){
        if(skull(p))prefs.set("show."+p.id(),!shown(prefs,p));
    }
    static boolean visible(Prefs prefs,Place p){
        return !skull(p)||prefs.on("skullsVisible")&&shown(prefs,p);
    }
}
