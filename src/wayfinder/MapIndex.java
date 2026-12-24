package wayfinder;
import java.util.*;
import wayfinder.Atlas.*;

// A single catalogue drives the sidebar, icons and hit tests. Filters never
// remove entries from the saved checklist or change the active walking route.
final class MapIndex {
    static final int ALL=0,SKULLS=1,MINES=2,PLACES=3;
    static final String[] names={"All","Collectibles","Mines","Places"};
    record Entry(Place p,int group,String term){}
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
    void add(Place p){
        String terms=p.label()+" "+p.type()+" "+p.role()+" "+String.join(" ",p.blocks())+" "+String.join(" ",p.mobs());
        if(skull(p))terms+=" Collectibles Skulls Wardenfall Skull "+p.name();
        if(Routes.mob(p))terms+=" Mobs";
        entries.add(new Entry(p,group(p),Atlas.norm(terms)));
    }
    List<Place> search(int layer,String query,Point origin){
        String q=Atlas.norm(query);
        boolean letter=(layer==ALL||layer==MINES)&&q.length()==1&&Character.isLetter(q.charAt(0));
        var result=new ArrayList<Place>();
        for(var e:entries){
            if(layer!=ALL&&e.group()!=layer)continue;
            if(letter?!e.p().type().equalsIgnoreCase("Mine "+q):!e.term().contains(q))continue;
            result.add(e.p());
        }
        if(layer==MINES)result.sort(Comparator.comparing((Place p)->p.layer().equals("special")).thenComparing(Place::label));
        else result.sort(Comparator.comparing((Place p)->!q.isEmpty()&&!Atlas.norm(p.name()).equals(q))
            .thenComparingDouble(p->origin.dist(p.p())).thenComparing(Place::name));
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
