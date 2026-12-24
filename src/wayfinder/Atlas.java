package wayfinder;
import java.util.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;
import java.nio.file.*;

final class Atlas {
    record Point(double x,double y,double z){
        double dist(Point p){return Math.hypot(x-p.x,z-p.z);}
        String coords(){return fmt(x)+"  "+fmt(y)+"  "+fmt(z);}
        static String fmt(double n){return n==(int)n?Integer.toString((int)n):String.format(Locale.ROOT,"%.1f",n);}
    }
    record Place(String id,String layer,String name,Point p,String type,String role,List<String> blocks,List<String> mobs,List<String> drops,List<String> flights){
        String label(){return layer.equals("mines")?type+" • "+name:layer.equals("flight")?"Flight • "+name:name;}
    }
    final Map<String,Place> all=new LinkedHashMap<>();
    static List<String> list(String s){return s.isEmpty()?List.of():List.of(s.split(";"));}
    Atlas() {
        try(var in=new BufferedReader(new InputStreamReader(Objects.requireNonNull(getClass().getResourceAsStream("/wf-places.tsv")),StandardCharsets.UTF_8))){
            for(String line;(line=in.readLine())!=null;){
                String[] v=line.split("\t",-1);
                Place m=new Place(v[0],v[1],v[2],new Point(Double.parseDouble(v[3]),Double.parseDouble(v[4]),Double.parseDouble(v[5])),v[6],v[7],list(v[8]),list(v[9]),list(v[10]),list(v[11]));
                all.put(m.id,m);
            }
        }catch(IOException e){throw new UncheckedIOException(e);}
    }
    static String norm(String s){return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]","");}
    static int score(Place m,String kind,String q){
        List<String> terms=switch(kind){
            case "mine" -> m.layer.equals("mines")?List.of(m.name,m.type,m.type.substring(5)):m.layer.equals("special")?List.of(m.name):List.of();
            case "block" -> m.blocks;
            case "mob" -> m.mobs;
            case "drop" -> m.drops;
            case "flight" -> m.layer.equals("flight")?List.of(m.name,m.id.substring(7).split("\\+")[0]):List.of();
            case "npc" -> m.layer.equals("npc")?List.of(m.name,m.role):List.of();
            case "boss" -> m.layer.equals("boss")?List.of(m.name):List.of();
            case "pin" -> m.layer.equals("pin")?List.of(m.name):List.of();
            case "find" -> List.of(m.name,m.role,m.type);
            default -> List.of();
        };
        int best=3;
        for(var term:terms){
            String t=norm(term);
            if(t.equals(q))return 0;
            if(t.startsWith(q))best=Math.min(1,best);
            else if(t.contains(q))best=Math.min(2,best);
        }
        return best;
    }
    List<Place> lookup(String kind,String query,Point here){
        String q=norm(query); if(q.isBlank())return List.of();
        int best=3; List<Place> matches=new ArrayList<>();
        for(Place m:all.values()){
            int score=score(m,kind,q);
            if(score==3||score>best)continue;
            if(score<best){matches.clear();best=score;}
            matches.add(m);
        }
        matches.sort(Comparator.comparingDouble(m->here.dist(m.p)));
        return matches;
    }
    Place nearestFlight(Point p){return all.values().stream().filter(m->m.layer.equals("flight")).min(Comparator.comparingDouble(m->m.p.dist(p))).orElseThrow();}
    List<Place> flights(Point from,Point to){
        Place a=nearestFlight(from),b=nearestFlight(to);
        Map<Place,Place> prev=new HashMap<>();ArrayDeque<Place> q=new ArrayDeque<>();prev.put(a,null);q.add(a);
        while(!q.isEmpty()){
            Place at=q.remove();
            if(at.equals(b)){
                LinkedList<Place> result=new LinkedList<>();
                while(at!=null){result.addFirst(at);at=prev.get(at);}
                return result;
            }
            for(String id:at.flights){Place next=all.get(id);if(next!=null&&!prev.containsKey(next)){prev.put(next,at);q.add(next);}}
        }
        return List.of();
    }
    // One surface sample per two blocks. All field updates run on the sole route worker.
    static final class Ground {
        static final int W=1624,H=1420,X=-1824,Z=-1136,N=W*H;
        final byte[] data;
        final int[] score=new int[N],prev=new int[N];
        Ground()throws IOException{
            try(var in=new GZIPInputStream(Atlas.class.getResourceAsStream("/wf-ground.gz"))){
                data=in.readNBytes(N*3);
                if(data.length!=N*3||in.read()!=-1)throw new IOException("Unexpected terrain size");
            }
        }
        int index(Point p){
            int x=(int)Math.floor((p.x-X)/2),z=(int)Math.floor((p.z-Z)/2);
            return x>=0&&x<W&&z>=0&&z<H?z*W+x:-1;
        }
        int y(int i){return ((data[3*i]&255)|((data[3*i+1]&3)<<8))-64;}
        int flags(int i){return data[3*i+1]&255;}
        boolean valid(int i){return i>=0&&i<N&&y(i)>-64&&(flags(i)&36)==0;}
        Point center(int i){return new Point(X+(i%W)*2+1,y(i)+1,Z+(i/W)*2+1);}
        int nearby(int i){
            if(i<0)return -1;
            for(int r=0;r<=5;r++)for(int z=-r;z<=r;z++)for(int x=-r;x<=r;x++){
                int j=i+x+z*W;if(valid(j)&&Math.abs(i%W-j%W)<=r)return j;
            }
            return -1;
        }
        // A roof may be several floors above a pin. Look for a nearby sample
        // closer to the requested level before searching the surface graph.
        int approach(Point p){
            int i=index(p),best=nearby(i);if(best<0)return best;
            double cost=Double.MAX_VALUE;
            for(int dz=-5;dz<=5;dz++)for(int dx=-5;dx<=5;dx++){
                int j=i+dz*W+dx;
                if(!valid(j)||Math.abs(j%W-i%W)>5)continue;
                double d=2*Math.hypot(dx,dz)+Math.min(18,Math.abs(y(j)+1-p.y))*.85;
                if(d<cost){cost=d;best=j;}
            }
            return best;
        }
        boolean approximate;
        record Cell(int i,int cost,int f){}
        int estimate(int a,int b){return 10*(Math.abs(a%W-b%W)+Math.abs(a/W-b/W));}
        List<Point> route(Point from,Point dest){
            approximate=false;
            var path=search(from,dest,false);
            if(!path.isEmpty()||Thread.currentThread().isInterrupted())return path;
            approximate=true;
            return search(from,dest,true);
        }
        // A fallback corridor can cross elevation breaks in the surface model.
        // It is never drawn as a collision-checked walking path.
        List<Point> search(Point from,Point dest,boolean relaxed){
            int start=approach(from),goal=approach(dest);if(start<0||goal<0)return List.of();
            Arrays.fill(score,0);int[] offsets={1,-1,W,-W};
            var q=new PriorityQueue<Cell>(Comparator.comparingInt(Cell::f));
            q.add(new Cell(start,1,0));score[start]=1;
            int best=start;
            for(int loops=0;loops<160000&&!q.isEmpty();loops++){
                if((loops&255)==0&&Thread.currentThread().isInterrupted())return List.of();
                var c=q.remove();int i=c.i;if(score[i]!=c.cost)continue;
                if(estimate(i,goal)<estimate(best,goal))best=i;
                if(i==goal)break;
                for(int d:offsets){
                    int j=i+d;if(!valid(j)||Math.abs(j%W-i%W)>1)continue;
                    int slope=Math.abs(y(i)-y(j));if(slope>3&&!relaxed)continue;
                    int g=c.cost+10+slope*6+(slope>3?260:0)+((flags(j)&16)!=0?18:0);
                    if(score[j]==0||g<score[j]){
                        score[j]=g;prev[j]=i;q.add(new Cell(j,g,g+estimate(j,goal)*(relaxed?2:1)));
                    }
                }
            }
            if(center(best).dist(dest)>16)return List.of();
            LinkedList<Point> path=new LinkedList<>();
            for(int curr=best;curr!=start;curr=prev[curr])path.addFirst(center(curr));
            return path;
        }
    }
}

