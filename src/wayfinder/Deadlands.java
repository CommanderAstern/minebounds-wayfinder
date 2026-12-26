package wayfinder;

import java.util.*;
import wayfinder.Atlas.Place;

// https://minebounds.com/wiki/deadlands — coordinates stay fixed. Contents
// are drawn again every half hour and cannot be inferred from the clock.
final class Deadlands {
    record Ore(String name,String rarity,int low,int high){
        String price(){return low+"–"+high;}
    }
    record Pool(String title,String tab,List<Ore> ores){}
    private static final List<Ore> SHARED=List.of(
        new Ore("Lapis Ore","Uncommon",9,13),new Ore("Redstone Ore","Uncommon",10,14),
        new Ore("Redstone Block","Rare",16,24),new Ore("Raw Gold Block","Rare",18,26),
        new Ore("Diamond Ore","Ultra rare",41,59));
    private static List<Ore> high(Ore first,Ore second,Ore last){
        var result=new ArrayList<>(List.of(first,second));
        result.addAll(SHARED);
        result.add(last);
        return List.copyOf(result);
    }
    static final List<Pool> POOLS=List.of(
        new Pool("Low Risk PvP Mine","Low ×3",List.of(
            new Ore("Cobblestone","Common",1,2),new Ore("Andesite","Common",1,3),
            new Ore("Stone","Common",1,2),new Ore("Coal Ore","Uncommon",4,6),
            new Ore("Copper Ore","Uncommon",5,7),new Ore("Iron Ore","Uncommon",6,8),
            new Ore("Coal Block","Uncommon",7,9),new Ore("Gilded Blackstone","Rare",7,11),
            new Ore("Amethyst Block","Rare",8,12),new Ore("Raw Copper Block","Ultra rare",12,18))),
        new Pool("High Risk PvP Mine","High ×3",high(
            new Ore("Calcite","Common",1,3),new Ore("Diorite","Common",1,3),new Ore("Emerald Ore","Ultra rare",49,71))),
        new Pool("High Risk PvP Mine Cobalt","Cobalt ×1",high(
            new Ore("Tuff","Common",1,3),new Ore("Andesite","Common",1,3),new Ore("Cobalt","Ultra rare",123,177))));
    static final List<String> POSSIBLE=POOLS.stream().flatMap(p->p.ores.stream()).map(Ore::name).distinct().toList();
    static final String TERMS="Low Risk PvP Mine High Risk PvP Mine Cobalt Deadlands Pit Lapis Lazuli Ore Block of Coal Block of Amethyst Block of Raw Copper Block of Raw Gold Block of Redstone";
    static boolean pit(Place p){return p!=null&&p.id().startsWith("pvp:");}
    static int variant(String query){
        String q=Atlas.norm(query);
        if(q.isEmpty())return 0;
        for(int i=0;i<POOLS.size();i++){
            var pool=POOLS.get(i);
            if(Atlas.norm(pool.title).contains(q)||pool.ores.stream().anyMatch(o->Atlas.norm(o.name).equals(q)))return i;
        }
        return 0;
    }
    // Keep the timer, switcher and paging controls visible at small GUI scales.
    record Layout(int cols,int pitch,int per,boolean hint){}
    static Layout layout(int width,int room){
        boolean hint=room>=85;
        int pitch=room<70?19:23;
        int cols=Math.clamp((width-6)/146,1,4);
        return new Layout(cols,pitch,cols*Math.max(1,(room-(hint?51:37))/pitch),hint);
    }
    static int remaining(long now){return 1800-Math.floorMod(now,1800);}
    static String rotation(long now){
        int s=remaining(now);
        return "Reroll "+s/60+":"+(s%60<10?"0":"")+s%60;
    }
}
