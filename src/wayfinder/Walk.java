package wayfinder;
import java.util.*;
import wayfinder.Atlas.Point;

// Diagonals require clear, supported shoulders on both sides of a level step.
final class Walk {
    enum Cell {
        AIR, FLOOR, HALF, COVER, LADDER, WATER, BLOCKED;
        boolean clear(){return this==AIR||this==LADDER;}
        boolean floor(){return this==FLOOR||this==HALF||this==COVER;}
        double inset(){return this==HALF?.5:this==COVER?.9375:0;}
    }
    interface World { Cell at(int x,int y,int z); }
    // Checking both shoulders, drawing heights and giving hints often touch
    // the same blocks. Never carry these live observations into the next tick.
    static final class LiveCells implements World {
        private static final int SIZE=256;
        private final Cell[] values=new Cell[SIZE];
        private final int[] xs=new int[SIZE],ys=new int[SIZE],zs=new int[SIZE];
        private World source;
        World begin(World world){
            source=world;
            Arrays.fill(values,null);
            return this;
        }
        public Cell at(int x,int y,int z){
            int i=(x+31*y+73*z)&(SIZE-1);
            if(values[i]!=null&&xs[i]==x&&ys[i]==y&&zs[i]==z)return values[i];
            xs[i]=x;ys[i]=y;zs[i]=z;
            return values[i]=source.at(x,y,z);
        }
    }
    record Pos(int x,int y,int z){
        static Pos of(Point p){return new Pos((int)Math.floor(p.x()),(int)Math.floor(p.y()+0.01),(int)Math.floor(p.z()));}
        Point surface(World w){return surface(w,null);}
        Point surface(World w,Point previous){
            double height=y-w.at(x,y-1,z).inset();
            if(previous!=null&&previous.x()==x+.5&&previous.z()==z+.5&&previous.y()==height)return previous;
            return new Point(x+.5,height,z+.5);
        }
        Point center(){return new Point(x+.5,y,z+.5);}
    }
    record Node(Pos p,int g,double f,Node parent){}
    private static final int[][] DIR={{1,0},{-1,0},{0,1},{0,-1},{1,1},{1,-1},{-1,1},{-1,-1}};
    private static final int RANGE=40, WIDTH=RANGE*2+1, PAGES=(WIDTH+7)/8;
    // Most searches visit one or two levels. Store g+1 in sparse 8x8 pages
    // on those levels so an undiscovered cell needs no key or boxed cost.
    private final int[][][] costs=new int[WIDTH][][];
    private int[] costPage(int x,int y,int z){
        int level=y-start.y+RANGE;
        int[][] row=costs[level];
        if(row==null)costs[level]=row=new int[PAGES*PAGES][];
        int page=((x-start.x+RANGE)>>3)+PAGES*((z-start.z+RANGE)>>3);
        int[] cells=row[page];
        if(cells==null)row[page]=cells=new int[64];
        return cells;
    }
    private int index(int x,int z){
        return ((x-start.x+RANGE)&7)|(((z-start.z+RANGE)&7)<<3);
    }
    private final PriorityQueue<Node> queue=new PriorityQueue<>(Comparator.comparingDouble(Node::f));
    final Pos start;
    final Point target;
    private Node best;
    private int visits;
    final boolean layered;
    // An intermediate point represents a direction through loaded terrain.
    // Accept a nearby standable cell instead of hunting for an exact roof Y.
    final boolean intermediate;
    static final int DIRECT=32;
    static Point waypoint(Point from,Point goal,List<Point> surface,int cursor){
        return waypoint(from,goal,surface,cursor,false);
    }
    static Point waypoint(Point from,Point goal,List<Point> surface,int cursor,boolean detour){
        boolean close=from.dist(goal)<=DIRECT;
        if(close&&!detour)return goal;
        Point point=goal;
        if(cursor<surface.size()&&from.dist(surface.get(cursor))<=13){
            int ahead=cursor;
            while(ahead<surface.size()-1&&from.dist(surface.get(ahead))<26)ahead++;
            if(!close||ahead<surface.size()-1)point=surface.get(ahead);
        }
        if(close&&point.equals(goal))return goal;
        double d=from.dist(point);
        double scale=d>28?28/d:1;
        double y=point.equals(goal)||Math.abs(point.y()-from.y())>6?from.y():point.y();
        return new Point(from.x()+(point.x()-from.x())*scale,y,from.z()+(point.z()-from.z())*scale);
    }
    static Walk leg(Point from,Point to,Point goal,World w){
        return new Walk(standing(w,from).center(),to,!to.equals(goal));
    }
    boolean reached;
    // Reuse collision samples only for this incremental search. Validate the
    // next edge against the live world before drawing it.
    // A search stays within 40 blocks of its origin, plus headroom and
    // jump checks. Allocate only occupied 8x8x8 sections. Zero means unknown.
    private static final Cell[] CELLS=Cell.values();
    private final byte[][] samples=new byte[12*12*12][];
    World cache(World world){
        return (x,y,z)->{
            int a=x-start.x+48,b=y-start.y+48,c=z-start.z+48;
            if((a|b|c)<0||a>=96||b>=96||c>=96)return world.at(x,y,z);
            int section=(a>>3)+12*((c>>3)+12*(b>>3));
            byte[] cells=samples[section];
            if(cells==null)samples[section]=cells=new byte[512];
            int i=(a&7)|((c&7)<<3)|((b&7)<<6);
            int value=cells[i];
            if(value!=0)return CELLS[value-1];
            Cell cell=world.at(x,y,z);
            cells[i]=(byte)(cell.ordinal()+1);
            return cell;
        };
    }
    Walk(Point from,Point target){this(from,target,false);}
    private Walk(Point from,Point target,boolean intermediate){
        this.intermediate=intermediate;
        this.start=Pos.of(from);this.target=target;
        layered=Math.abs(start.y-target.y())>=3;
        best=new Node(start,0,h(start),null);queue.add(best);costPage(start.x,start.y,start.z)[index(start.x,start.z)]=1;
    }
    double h(Pos p){
        double x=Math.abs(p.x+.5-target.x()),z=Math.abs(p.z+.5-target.z());
        return 10*Math.max(x,z)+4*Math.min(x,z)+Math.abs(p.y-target.y())*(intermediate?3:layered?18:5);
    }
    static Pos standing(World world,Point p){
        Pos at=Pos.of(p);
        Cell low=world.at(at.x,at.y,at.z);
        if(low==Cell.WATER&&world.at(at.x,at.y-1,at.z)==Cell.FLOOR)return new Pos(at.x,at.y+1,at.z);
        if(low.floor()&&Math.abs(at.y+1-low.inset()-p.y())<.15)return new Pos(at.x,at.y+1,at.z);
        return at;
    }
    Walk(Point from,Point target,World world){this(standing(world,from).center(),target);}
    static boolean ladder(World w,Pos p){
        return w.at(p.x,p.y,p.z)==Cell.LADDER||w.at(p.x,p.y-1,p.z)==Cell.LADDER;
    }
    static Pos climb(World w,Pos p,int dy){
        if(Math.abs(dy)!=1)return null;
        int y=p.y+dy;
        // The top exit can be one cell of air above the last rung.
        if(w.at(p.x,Math.min(p.y,y),p.z)!=Cell.LADDER)return null;
        if(!w.at(p.x,y,p.z).clear()||!w.at(p.x,y+1,p.z).clear())return null;
        return new Pos(p.x,y,p.z);
    }
    static Pos step(World w,Pos p,int dx,int dz){
        int dy=stepHeight(w,p,dx,dz);
        return dy==NO_STEP?null:new Pos(p.x+dx,p.y+dy,p.z+dz);
    }
    private static boolean shoulder(World w,Pos p,int dx,int dz){
        return landing(w,p,dx,dz)==0&&w.at(p.x+dx,p.y,p.z+dz)!=Cell.LADDER
            &&w.at(p.x+dx,p.y-1,p.z+dz)!=Cell.LADDER;
    }
    private static int stepHeight(World w,Pos p,int dx,int dz){
        if(Math.abs(dx)>1||Math.abs(dz)>1||dx==0&&dz==0)return NO_STEP;
        if(dx!=0&&dz!=0&&(!shoulder(w,p,dx,0)||!shoulder(w,p,0,dz)))return NO_STEP;
        return landing(w,p,dx,dz);
    }
    // A legal step changes height by -1, 0 or 1. Callers check shoulders
    // separately so the search can reuse its four cardinal results.
    private static final int NO_STEP=2;
    private static int landing(World w,Pos p,int dx,int dz){
        boolean diagonal=dx!=0&&dz!=0;
        int x=p.x+dx,y=p.y,z=p.z+dz;
        if(!w.at(x,y+1,z).clear())return NO_STEP;
        Cell body=w.at(x,y,z);
        if(body.floor()){
            if(diagonal||w.at(p.x,y-1,p.z).inset()-body.inset()>.2)return NO_STEP;
            if(!w.at(x,y+2,z).clear()||!w.at(p.x,y+2,p.z).clear())return NO_STEP;
            return 1;
        }
        Cell floor=w.at(x,y-1,z);
        if(body==Cell.LADDER||body==Cell.AIR&&floor==Cell.LADDER)
            return diagonal?NO_STEP:0;
        // Route at the waterline only in one-deep pools over a known full floor.
        if(body!=Cell.AIR)return NO_STEP;
        if(floor.floor())return 0;
        Cell below=w.at(x,y-2,z);
        if(floor==Cell.WATER&&below==Cell.FLOOR)return 0;
        if(diagonal)return NO_STEP;
        if(floor==Cell.AIR&&below==Cell.WATER&&w.at(x,y-3,z)==Cell.FLOOR)
            return -1;
        if(floor==Cell.AIR&&below.floor()&&below.inset()-w.at(p.x,y-1,p.z).inset()<=.2)
            return -1;
        return NO_STEP;
    }
    static Pos jump(World w,Pos p,int dx,int dz){
        if(Math.abs(dx)+Math.abs(dz)!=1)return null;
        int x=p.x+dx,z=p.z+dz,y=p.y;
        if(w.at(p.x,y-1,p.z)!=Cell.FLOOR||w.at(x+dx,y-1,z+dz)!=Cell.FLOOR||
           w.at(x,y-1,z)!=Cell.AIR||w.at(p.x,y,p.z)!=Cell.AIR)return null;
        // A single shallow gap only. No parkour over lava, hazards or unknown drops.
        Cell low=w.at(x,y-2,z);
        if(!low.floor()&&!(low==Cell.AIR&&w.at(x,y-3,z).floor()))return null;
        for(int i=0;i<=2;i++)for(int dy=0;dy<=3;dy++)
            if(w.at(p.x+i*dx,y+dy,p.z+i*dz)!=Cell.AIR)return null;
        return new Pos(x+dx,y,z+dz);
    }
    static boolean valid(World w,Pos a,Pos b){
        int dx=b.x-a.x,dz=b.z-a.z;
        if(dx==0&&dz==0)return b.equals(climb(w,a,b.y-a.y));
        if((Math.abs(dx)==2&&dz==0)||(Math.abs(dz)==2&&dx==0))return b.equals(jump(w,a,dx/2,dz/2));
        int dy=stepHeight(w,a,dx,dz);
        return dy!=NO_STEP&&a.y+dy==b.y;
    }
    // A player can sidestep farther than a single edge between search slices.
    // Try a short connector before dropping the rest of a valid route. Keep
    // this shortcut level so a nearby ladder on another floor cannot steal it.
    private static List<Pos> reconnect(World w,List<Pos> route,Pos at){
        for(int j=Math.min(14,route.size()-1);j>=1;j--){
            Pos goal=route.get(j);
            int dx=goal.x-at.x,dz=goal.z-at.z;
            if(goal.y!=at.y||Math.max(Math.abs(dx),Math.abs(dz))!=2)continue;
            for(int[] dir:DIR){
                if(Math.abs(dx-dir[0])>1||Math.abs(dz-dir[1])>1)continue;
                Pos via=step(w,at,dir[0],dir[1]);
                if(via==null||via.y!=at.y||!valid(w,via,goal))continue;
                var joined=new ArrayList<Pos>(route.size()-j+2);
                joined.add(at);joined.add(via);joined.addAll(route.subList(j,route.size()));
                return joined;
            }
        }
        return List.of();
    }
    // Salvage the tail of a route after a wider sidestep or a blocked next
    // edge. Prefer a level anchor, but a sidestep can land on a curb or
    // one step below the trail. Require an exact walkable connection in 3D.
    private static List<Pos> bridge(World w,List<Pos> route,Pos at,int first){
        return bridge(w,route,at,first,first+20);
    }
    private static List<Pos> bridge(World w,List<Pos> route,Pos at,int first,int last){
        int join=-1;
        for(int j=Math.min(last,route.size()-1);j>=first;j--){
            Pos anchor=route.get(j);
            if(Math.abs(anchor.y-at.y)>1||Math.max(Math.abs(anchor.x-at.x),Math.abs(anchor.z-at.z))>6)continue;
            if(join>=0&&anchor.y!=at.y)continue;
            if(j+1<route.size()&&!valid(w,anchor,route.get(j+1)))continue;
            join=j;
            if(anchor.y==at.y)break;
        }
        if(join<0)return List.of();
        Pos anchor=route.get(join);
        var repair=new Walk(at.center(),anchor.center());
        if(!repair.advance(w,48,anchor)||!repair.reached)return List.of();
        var joined=repair.path();
        // A shortcut around a bend can cross the retained trail before
        // reaching its chosen anchor. Splice there to avoid a loop.
        for(int i=0;i<joined.size()-1;i++){
            int cross=route.lastIndexOf(joined.get(i));
            if(cross<=join)continue;
            joined.subList(i+1,joined.size()).clear();
            join=cross;
            break;
        }
        joined.addAll(route.subList(join+1,route.size()));
        return joined;
    }
    // Never rely on a search's cached collisions when adopting a path. A
    // shortened prefix signals that we need to start planning again immediately.
    static List<Pos> checkedPrefix(World w,List<Pos> route,int edges){
        for(int j=1;j<route.size()&&j<=edges;j++){
            if(!valid(w,route.get(j-1),route.get(j)))
                return j==1?List.of():route.subList(0,j);
        }
        return route;
    }
    // A newly blocked edge ahead need not erase a much longer solved
    // detour. Try one short bypass from just before the blockage. Keep
    // the verified prefix if the bypass doubles back or hits another wall.
    static List<Pos> maintain(World w,List<Pos> route,int edges){
        var safe=checkedPrefix(w,route,edges);
        if(safe==route||safe.size()<2)return safe;
        // Allow room to turn before an obstructed corner, still within
        // the six-block anchor radius and 48-node connector budget.
        int start=Math.max(0,safe.size()-4);
        // Across a hairpin, a visually close anchor can be many steps
        // away on the other side of a wall. Rejoin just past the change.
        var bypass=bridge(w,route,safe.get(start),safe.size()+1,start+8);
        if(bypass.isEmpty()||checkedPrefix(w,bypass,edges)!=bypass)return safe;
        if(start==0)return bypass;
        var joined=new ArrayList<Pos>(start+bypass.size());
        for(int j=0;j<start;j++){
            Pos p=safe.get(j);
            if(bypass.contains(p))return safe;
            joined.add(p);
        }
        joined.addAll(bypass);
        return joined;
    }
    static List<Pos> follow(World w,List<Pos> route,Pos at){
        if(route.size()<2)return List.of();
        // Rejoin a nearby segment if the player cut a corner while planning.
        // Always use Y as well as X/Z, especially when retracing a ladder.
        int exact=route.indexOf(at);
        int from=exact>=0?exact+1:1;
        if(exact<0){
            from=-1;
            for(int j=Math.min(14,route.size()-1);j>=1;j--){
                Pos b=route.get(j);
                if(Math.abs(b.x-at.x)+Math.abs(b.z-at.z)<=2&&Math.abs(b.y-at.y)<=1&&valid(w,at,b)){
                    from=j;break;
                }
            }
        }
        if(from<0){
            var shortJoin=reconnect(w,route,at);
            return shortJoin.isEmpty()?bridge(w,route,at,1):shortJoin;
        }
        if(from>=route.size())return List.of();
        if(!valid(w,at,route.get(from)))return bridge(w,route,at,from+1);
        if(exact==0)return route;
        if(exact>0)return route.subList(exact,route.size());
        var joined=new ArrayList<Pos>();joined.add(at);joined.addAll(route.subList(from,route.size()));
        return joined;
    }
    static String instruction(World w,List<Pos> route){
        for(int i=1;i<route.size()&&i<=24;i++){
            Pos a=route.get(i-1),b=route.get(i);
            if(a.x==b.x&&a.z==b.z)
                return (b.y<a.y?"Ladder down":"Ladder up")+(i==1?"":" in "+(i-1)+" steps")+"  •  "+a.x+", "+a.z;
            if(i>3)continue;
            if(Math.abs(a.x-b.x)+Math.abs(a.z-b.z)>1&&(a.x==b.x||a.z==b.z))return "Jump the gap";
            if(w.at(b.x,b.y-1,b.z)==Cell.WATER)return "Shallow water";
            if(b.y>a.y&&w.at(a.x,a.y-1,a.z)==Cell.WATER)return "Swim up and jump out";
            if(i==1&&b.surface(w).y()-a.surface(w).y()>.61)return "Jump up";
        }
        return "";
    }
    private void offer(Node n,Pos m,int cost){
        if(m!=null)offer(n,m.x,m.y,m.z,cost);
    }
    private void offer(Node n,int x,int y,int z,int cost){
        if(Math.abs(x-start.x)>RANGE||Math.abs(z-start.z)>RANGE||Math.abs(y-start.y)>RANGE)return;
        int g=n.g+cost;
        int[] page=costPage(x,y,z);
        int i=index(x,z);
        if(page[i]!=0&&page[i]<=g+1)return;
        page[i]=g+1;
        Pos m=new Pos(x,y,z);
        queue.add(new Node(m,g,g+h(m),n));
    }
    private boolean atGoal(World w,Pos p){
        double dx=p.x+.5-target.x(),dz=p.z+.5-target.z(),dy=p.y-target.y();
        double horizontal=dx*dx+dz*dz;
        if(intermediate)return horizontal<=2.25&&Math.abs(dy)<=6;
        if(horizontal<.75*.75&&Math.abs(dy)<=1.1)return true;
        // A pin can be embedded in a solid block or decoration. In that
        // case aim for a reachable neighbour inside the 3D arrival radius.
        if(p.equals(start)||horizontal>3.0625||Math.abs(dy)>1.5)return false;
        Pos pin=Pos.of(target);
        if(w.at(pin.x,pin.y,pin.z).clear()&&w.at(pin.x,pin.y+1,pin.z).clear())return false;
        return Routes.distance(p.surface(w),target)<=1.75;
    }
    boolean advance(World world,int budget){return advance(world,budget,null);}
    private boolean advance(World world,int budget,Pos exact){
        World w=cache(world);
        int cap=layered&&!intermediate?12000:2600;
        while(budget-->0&&!queue.isEmpty()&&visits<cap){
            Node n=queue.remove();Pos p=n.p;
            if(costPage(p.x,p.y,p.z)[index(p.x,p.z)]<n.g+1)continue;
            visits++;
            if(h(p)<h(best.p))best=n;
            if(exact==null?atGoal(w,p):exact.equals(p)){
                best=n;reached=true;return true;
            }
            if(ladder(w,p)){
                offer(n,climb(w,p,1),14);
                offer(n,climb(w,p,-1),14);
            }
            // DIR lists the four cardinal steps first. Only level, non-ladder
            // landings can support the diagonal moves that follow them.
            int clear=0;
            for(int i=0;i<DIR.length;i++){
                int dx=DIR[i][0],dz=DIR[i][1];
                boolean diagonal=i>=4;
                if(diagonal){
                    int needed=(dx>0?1:2)|(dz>0?4:8);
                    if((clear&needed)!=needed)continue;
                }
                int dy=landing(w,p,dx,dz);
                if(dy!=NO_STEP){
                    int x=p.x+dx,y=p.y+dy,z=p.z+dz;
                    Cell floor=w.at(x,y-1,z);
                    if(!diagonal&&dy==0&&floor!=Cell.LADDER&&w.at(x,y,z)!=Cell.LADDER)clear|=1<<i;
                    offer(n,x,y,z,(dy!=0?16:diagonal?14:10)+(floor==Cell.WATER?10:0));
                }
                if(!diagonal&&(dy==NO_STEP||dy<0))offer(n,jump(w,p,dx,dz),28);
            }
        }
        return queue.isEmpty()||visits>=cap;
    }
    List<Pos> path(){
        var result=new ArrayList<Pos>();
        for(Node n=best;n!=null;n=n.parent)result.add(n.p);
        Collections.reverse(result);
        return result;
    }
    static double turn(Point here,Point there,double yaw){
        double heading=Math.toDegrees(Math.atan2(here.x()-there.x(),there.z()-here.z()));
        return Math.IEEEremainder(heading-yaw,360);
    }
}


