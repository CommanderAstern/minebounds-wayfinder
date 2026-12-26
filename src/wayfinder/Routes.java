package wayfinder;

import java.util.*;
import wayfinder.Atlas.*;

// All target coordinates come from the bundled public atlas. One camp may host
// multiple species, and a species can have several distinct camp locations.
final class Routes {
    final Atlas atlas;
    final List<Place> mines;
    final List<Place> camps=new ArrayList<>();
    final Map<String,String> terms=new HashMap<>();
    Routes(Atlas atlas){
        this.atlas=atlas;
        mines=atlas.all.values().stream().filter(Routes::mine)
            .sorted(Comparator.comparing((Place p)->p.layer().equals("special")).thenComparing(Place::label)).toList();
        for(var mine:mines)terms.put(mine.id(),Atlas.norm(mine.label()));
        for(Place p:atlas.all.values())for(String name:p.mobs()){
            String id="mob/"+p.id()+"/"+name;
            Place target=new Place(id,"mob",name,p.p(),p.type(),p.name(),List.of(),List.of(name),p.drops(),List.of());
            camps.add(target);
            terms.put(id,Atlas.norm(name+" "+p.name()+" "+p.type()));
        }
    }
    static boolean mine(Place p){return p!=null&&(p.layer().equals("mines")||p.layer().equals("special"));}
    static boolean mob(Place p){return p!=null&&p.layer().equals("mob");}
    static String shortName(Place p){return p==null?"Here":p.layer().equals("mines")?p.type():p.name();}
    static boolean reached(Point pos,Place mine){
        return pos.dist(mine.p())<=12&&Math.abs(pos.y()-mine.p().y())<=8;
    }
    static String destination(Place p){
        if(MapIndex.skull(p))return "Skull "+p.name();
        if(p.name().equals("Map point"))return "Map point  "+p.p().coords();
        return p.label();
    }
    static double distance(Point a,Point b){return Math.hypot(a.dist(b),a.y()-b.y());}
    static boolean arrived(Point pos,Place goal){return distance(pos,goal.p())<=2.0;}
    record Trip(Place from,Place to){
        boolean needsStart(Point here){return from!=null&&!reached(here,from);}
    }
    List<Place> choices(boolean mobs,String query,Place exclude,Point origin){
        String q=Atlas.norm(query);
        var out=new ArrayList<Place>();
        for(Place p:mobs?camps:mines){
            if(p==exclude)continue;
            if(!mobs&&q.length()==1&&Character.isLetter(q.charAt(0))){
                if(!p.type().equalsIgnoreCase("Mine "+q))continue;
            }else if(!terms.get(p.id()).contains(q))continue;
            out.add(p);
        }
        if(mobs)out.sort(Comparator.comparing((Place p)->!q.isEmpty()&&!Atlas.norm(p.name()).equals(q))
            .thenComparingDouble(p->origin.dist(p.p())).thenComparing(Place::name));
        return out;
    }
    Place resolveMine(String input){
        String q=Atlas.norm(input);
        if(q.isEmpty())return null;
        for(Place p:mines)if(Atlas.norm(p.name()).equals(q)||Atlas.norm(p.label()).equals(q)||
            (Deadlands.pit(p)&&q.equals("pit"+p.id().substring(4)))||
            (p.layer().equals("mines")&&(Atlas.norm(p.type()).equals(q)||p.type().substring(5).equalsIgnoreCase(q))))return p;
        return null;
    }
    Place resolveMob(String arg,Point origin){
        String q=Atlas.norm(arg);if(q.isEmpty())return null;
        var results=choices(true,arg,null,origin);
        if(results.isEmpty())return null;
        Place first=results.getFirst();
        if(!Atlas.norm(first.name()).equals(q)&&results.stream().anyMatch(p->!p.name().equals(first.name())))return null;
        return first;
    }
    Trip parse(String input,Point here){
        var parts=input.trim().split("(?i)\\s+to\\s+",2);
        if(parts.length!=2)return null;
        Place start=resolveMine(parts[0]);
        if(start==null&&!parts[0].equalsIgnoreCase("here"))return null;
        Point pos=start==null?here:start.p();
        String end=parts[1].strip();
        boolean explicitMob=end.regionMatches(true,0,"mob ",0,4);
        Place goal=explicitMob?resolveMob(end.substring(4),pos):resolveMine(end);
        if(!explicitMob&&goal==null)goal=resolveMob(end,pos);
        if(goal==null||goal==start)return null;
        return new Trip(start,goal);
    }
    record Preview(Point from,List<Point> path,boolean rough,String caption,boolean local){
        Preview(Point from,List<Point> path,boolean rough,String caption){
            this(from,path,rough,caption,false);
        }
    }
    Preview preview(Point from,Place goal,Ground ground){
        if(from.dist(goal.p())<22)return new Preview(from,List.of(),true,"Direct estimate • local guidance available");
        var path=ground==null?List.<Point>of():ground.route(from,goal.p());
        if(path.isEmpty())return new Preview(from,List.of(),true,"Bearing only • no surface route");
        boolean rough=ground.approximate;
        return new Preview(from,new ArrayList<>(path),rough,(rough?"Approx. ":"Surface ")+path.size()*2+"m");
    }
}
