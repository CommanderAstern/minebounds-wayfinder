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
                Place m=new Place(v[0],v[1],v[2],new Point(Double.parseDouble(v[3]),Double.parseDouble(v[4]),Double.parseDouble(v[5])),v[6],v[7],v[0].startsWith("pvp:")?Deadlands.POSSIBLE:list(v[8]),list(v[9]),list(v[10]),list(v[11]));
                all.put(m.id,m);
            }
        }catch(IOException e){throw new UncheckedIOException(e);}
    }
    private static final java.util.regex.Pattern NON_KEY=java.util.regex.Pattern.compile("[^a-z0-9]");
    static String norm(String s){return NON_KEY.matcher(s.toLowerCase(Locale.ROOT)).replaceAll("");}
    static int score(Place m,String kind,String q){
        List<String> terms=switch(kind){
            case "mine" -> Deadlands.pit(m)?List.of(m.name, "Pit "+m.id.substring(4), "Low Risk PvP Mine", "High Risk PvP Mine Cobalt"):m.layer.equals("mines")?List.of(m.name,m.type,m.type.substring(5)):m.layer.equals("special")?List.of(m.name):List.of();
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
        // Scratch is confined to the map worker. Allocate pages only along explored
        // rows and clear only pages touched by the preceding search.
        private static final int SHIFT=10,MASK=(1<<SHIFT)-1;
        private static final int[] OFFSETS={1,-1,W,-W};
        private final int[][] pages=new int[(N+MASK)>>SHIFT][];
        private final BitSet used=new BitSet(pages.length);
        private final Frontier queue=new Frontier();
        private int[] page(int i){
            int index=i>>SHIFT;
            int[] p=pages[index];
            if(!used.get(index)){
                used.set(index);
                if(p==null)pages[index]=p=new int[1<<SHIFT];
                else Arrays.fill(p,0);
            }
            return p;
        }
        Ground()throws IOException{
            try(var in=new GZIPInputStream(Atlas.class.getResourceAsStream("/wf-ground.gz"))){
                data=new byte[N*3];
                if(in.readNBytes(data,0,data.length)!=data.length||in.read()!=-1)throw new IOException("Unexpected terrain size");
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
        // Keep the priority-only ordering of PriorityQueue, including its tie
        // behaviour. Avoid one object per tentative edge and retain only capacity.
        private static final class Frontier {
            // The high word is the priority, the low word the cell. Compare
            // only priorities so a tie never changes which path is chosen.
            private long[] heap=new long[256];
            private int size;
            private int priority(int at){return (int)(heap[at]>>>32);}
            void add(int cell,int f){
                if(size==heap.length)heap=Arrays.copyOf(heap,size*2);
                int at=size++;
                while(at>0){
                    int parent=(at-1)>>>1;
                    if(f>=priority(parent))break;
                    heap[at]=heap[parent];at=parent;
                }
                heap[at]=((long)f<<32)|cell;
            }
            long remove(){
                long first=heap[0],last=heap[--size];
                int at=0,f=(int)(last>>>32);
                while(at<size/2){
                    int child=at*2+1;
                    if(child+1<size&&priority(child+1)<priority(child))child++;
                    if(f<=priority(child))break;
                    heap[at]=heap[child];at=child;
                }
                heap[at]=last;
                return first;
            }
        }
        int estimate(int a,int b){return 10*(Math.abs(a%W-b%W)+Math.abs(a/W-b/W));}
        List<Point> route(Point from,Point dest){
            approximate=false;
            var path=search(from,dest,1,false);
            if(!path.isEmpty()||Thread.currentThread().isInterrupted())return path;
            approximate=true;
            path=search(from,dest,2,false);
            if(!path.isEmpty()||Thread.currentThread().isInterrupted())return path;
            // Retry failed estimates with a stronger goal bias. Settle each
            // sample once and keep impassable cells excluded. A narrow pass
            // may be easier to find from its other side on this undirected grid.
            path=search(from,dest,4,false);
            if(!path.isEmpty()||Thread.currentThread().isInterrupted())return path;
            return search(dest,from,4,true);
        }
        // A fallback corridor can cross elevation breaks in the surface model.
        // It is never drawn as a collision-checked walking path.
        private final BitSet settled=new BitSet();
        private List<Point> search(Point from,Point dest,int weight,boolean reverse){
            int start=approach(from),goal=approach(dest);if(start<0||goal<0)return List.of();
            boolean relaxed=weight>1,retry=weight==4;
            int budget=retry?64000:160000;
            if(retry)settled.clear();
            used.clear();
            var q=queue;q.size=0;
            // The two low bits encode the incoming direction. With at most
            // 160,000 expansions and heights in 0..1023 the cost fits in 30 bits.
            int best=start,nearest=estimate(start,goal);
            q.add(start,1+nearest*weight);page(start)[start&MASK]=1<<2;
            for(int loops=0;loops<budget&&q.size>0;loops++){
                if((loops&255)==0&&Thread.currentThread().isInterrupted())return List.of();
                long entry=q.remove();
                int i=(int)entry,h=estimate(i,goal);
                // Recover the queued cost before checking for a cheaper arrival.
                int cost=(int)(entry>>>32)-h*weight;
                int known=pages[i>>SHIFT][i&MASK];
                if((known>>>2)!=cost)continue;
                if(retry){
                    if(settled.get(i))continue;
                    settled.set(i);
                }
                if(h<nearest){best=i;nearest=h;}
                if(i==goal)break;
                int x=i%W,height=y(i);
                // Opposite directions are paired in OFFSETS. The parent
                // already has a cheaper path because every step costs > 0.
                int back=i==start?-1:(known&3)^1;
                for(int direction=0;direction<4;direction++){
                    if(direction==back||direction==0&&x==W-1||direction==1&&x==0)continue;
                    int j=i+OFFSETS[direction];if(!valid(j))continue;
                    if(retry&&settled.get(j))continue;
                    int slope=Math.abs(height-y(j));if(slope>3&&!relaxed)continue;
                    int g=cost+10+slope*6+(slope>3?260:0)+((flags(j)&16)!=0?18:0);
                    int[] page=page(j);
                    int old=page[j&MASK]>>>2;
                    if(old==0||g<old){
                        page[j&MASK]=(g<<2)|direction;
                        q.add(j,g+estimate(j,goal)*weight);
                    }
                }
            }
            if(reverse?best!=goal:center(best).dist(dest)>16)return List.of();
            var path=new ArrayList<Point>();
            for(int curr=best;curr!=start;){
                int parent=curr-OFFSETS[pages[curr>>SHIFT][curr&MASK]&3];
                path.add(center(reverse?parent:curr));
                curr=parent;
            }
            if(!reverse)Collections.reverse(path);
            return path;
        }
    }
}

