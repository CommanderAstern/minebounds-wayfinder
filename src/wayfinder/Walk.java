package wayfinder;
import java.util.*;
import wayfinder.Atlas.Point;

// Diagonals require clear, supported shoulders on both sides of a level step.
final class Walk {
    enum Cell {
        AIR, FLOOR, HALF, COVER, BLOCKED;
        boolean floor(){return this==FLOOR||this==HALF||this==COVER;}
        double inset(){return this==HALF?.5:this==COVER?.9375:0;}
    }
    interface World { Cell at(int x,int y,int z); }
    record Pos(int x,int y,int z){
        static Pos of(Point p){return new Pos((int)Math.floor(p.x()),(int)Math.floor(p.y()+0.01),(int)Math.floor(p.z()));}
        Point surface(World w){return new Point(x+.5,y-w.at(x,y-1,z).inset(),z+.5);}
        Point center(){return new Point(x+.5,y,z+.5);}
    }
    record Node(Pos p,int g,double f,Node parent){}
    private static final int[][] DIR={{1,0},{-1,0},{0,1},{0,-1},{1,1},{1,-1},{-1,1},{-1,-1}};
    private final Map<Pos,Integer> costs=new HashMap<>();
    private final PriorityQueue<Node> queue=new PriorityQueue<>(Comparator.comparingDouble(Node::f));
    final Pos start;
    final Point target;
    private Node best;
    private int visits;
    Walk(Point from,Point target){
        this.start=Pos.of(from);this.target=target;
        best=new Node(start,0,h(start),null);queue.add(best);costs.put(start,0);
    }
    double h(Pos p){
        double x=Math.abs(p.x+.5-target.x()),z=Math.abs(p.z+.5-target.z());
        return 10*Math.max(x,z)+4*Math.min(x,z)+Math.min(8,Math.abs(p.y-target.y()))*3;
    }
    static Pos standing(World world,Point p){
        Pos at=Pos.of(p);
        Cell low=world.at(at.x,at.y,at.z);
        if(low.floor()&&Math.abs(at.y+1-low.inset()-p.y())<.15)return new Pos(at.x,at.y+1,at.z);
        return at;
    }
    Walk(Point from,Point target,World world){this(standing(world,from).center(),target);}
    static Pos step(World w,Pos p,int dx,int dz){
        if(Math.abs(dx)>1||Math.abs(dz)>1||dx==0&&dz==0)return null;
        if(dx!=0&&dz!=0){
            Pos a=step(w,p,dx,0),b=step(w,p,0,dz);
            if(a==null||b==null||a.y!=p.y||b.y!=p.y)return null;
        }
        int x=p.x+dx,y=p.y,z=p.z+dz;
        if(w.at(x,y+1,z)!=Cell.AIR)return null;
        Cell body=w.at(x,y,z);
        if(body.floor()){
            if(dx*dz!=0||w.at(p.x,y-1,p.z).inset()-body.inset()>.2)return null;
            if(w.at(x,y+2,z)!=Cell.AIR||w.at(p.x,y+2,p.z)!=Cell.AIR)return null;
            return new Pos(x,y+1,z);
        }
        if(body!=Cell.AIR)return null;
        Cell floor=w.at(x,y-1,z);
        if(floor.floor())return new Pos(x,y,z);
        if(dx*dz!=0)return null;
        if(floor==Cell.AIR&&w.at(x,y-2,z)==Cell.FLOOR)return new Pos(x,y-1,z);
        return null;
    }
    boolean advance(World world,int budget){
        while(budget-->0&&!queue.isEmpty()&&visits<1100){
            Node n=queue.remove();Pos p=n.p;
            if(costs.get(p)<n.g)continue;
            visits++;
            if(h(p)<h(best.p))best=n;
            if(p.center().dist(target)<.75&&Math.abs(p.y-target.y())<=1.1){best=n;return true;}
            for(int[] d:DIR){
                Pos m=step(world,p,d[0],d[1]);if(m==null)continue;
                if(Math.abs(m.x-start.x)>25||Math.abs(m.z-start.z)>25||Math.abs(m.y-start.y)>12)continue;
                int g=n.g+(m.y!=p.y?16:d[0]*d[1]!=0?14:10);
                if(g>=costs.getOrDefault(m,Integer.MAX_VALUE))continue;
                costs.put(m,g);queue.add(new Node(m,g,g+h(m),n));
            }
        }
        return queue.isEmpty()||visits>=1100;
    }
    List<Pos> path(){
        LinkedList<Pos> result=new LinkedList<>();
        for(Node n=best;n!=null;n=n.parent)result.addFirst(n.p);
        return result;
    }
    static double turn(Point here,Point there,double yaw){
        double heading=Math.toDegrees(Math.atan2(here.x()-there.x(),there.z()-here.z()));
        return Math.IEEEremainder(heading-yaw,360);
    }
}


