package wayfinder;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.*;
import net.minecraft.client.resources.metadata.texture.TextureMetadataSection;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import wayfinder.Atlas.Ground;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;
import java.io.*;
import java.nio.file.*;
import java.nio.ByteBuffer;

final class DetailMap {
    static final int SIDE=96,MID=SIDE*4,S=8,PX=SIDE*S;
    final Path file;
    final Map<Integer,int[]> chunks=new ConcurrentHashMap<>();
    // A pan can move a finished tile offscreen. Keep its pixels within the
    // same cache budget, but register the texture only if it becomes visible.
    record Cached(Identifier image,long readyAt,Tile pending){
        Cached(Identifier image,long readyAt){this(image,readyAt,null);}
        double fade(long now){return pending==null?Chart.smooth(0,240_000_000L,now-readyAt):0;}
        void release(){
            if(pending==null)Minecraft.getInstance().getTextureManager().release(image);
        }
    }
    private boolean uploaded;
    // Only drawing a tile should keep it resident. Projecting a long route
    // also samples tiles well beyond the edges of the current viewport.
    final LinkedHashMap<Key,Cached> cache=new LinkedHashMap<>();
    Cached visibleTile(Key k){
        var tile=cache.get(k);
        if(tile!=null)cache.putLast(k,tile);
        return tile;
    }
    final ExecutorService painter=Executors.newSingleThreadExecutor(r->{var t=new Thread(r,"Wayfinder relief");t.setDaemon(true);t.setPriority(3);return t;});
    volatile Ground base;
    byte[] rgb;
    int changes;
    volatile long revision;
    private long paintedRevision,lastDraw;
    private int tilePixels=PX;
    static final int LIGHT_PX=PX/2;
    // Called on the game thread. Release a few textures per tick after the map
    // goes idle, rather than leaving a full zoom cache resident during gameplay.
    void trim(long now){
        if(now-lastDraw<3_000_000_000L)return;
        ready=null;
        for(int i=0;i<2&&!cache.isEmpty();i++)
            cache.pollFirstEntry().getValue().release();
    }
    void refresh(boolean lightweight){
        int size=lightweight?LIGHT_PX:PX;
        if(revision==paintedRevision&&tilePixels==size)return;
        tilePixels=size;
        paintedRevision=revision;
        for(var tile:cache.values())tile.release();
        cache.clear();ready=null;
    }
    record Key(int x,int z,boolean tilted,boolean medium){
        Key(int x,int z,boolean tilted){this(x,z,tilted,false);}
    }
    // Consecutive route points usually share a chunk and both zoom tiles.
    // Reuse only their lookup keys. Data and fade state can change between frames.
    private Integer lastChunk;
    private Key lastMid,lastNear;
    private static Key projectionKey(Key last,double u,double v,boolean medium){
        int size=medium?MID:SIDE;
        int x=(int)Math.floor(u/size),z=(int)Math.floor(v/size);
        return last!=null&&last.x==x&&last.z==z?last:new Key(x,z,true,medium);
    }
    int recorded(int x,int z){
        int dx=x-Ground.X,dz=z-Ground.Z;
        if(dx<0||dz<0||dx>=Ground.W*2||dz>=Ground.H*2)return 0;
        int id=(dx>>4)+203*(dz>>4);
        if(lastChunk==null||lastChunk!=id)lastChunk=id;
        var tile=chunks.get(lastChunk);
        return tile==null?0:tile[(dx&15)+16*(dz&15)];
    }
    String resolution(Chart c){
        // Classify the displayed tile once per pan, not for every pixel.
        if(c.now()-located>200_000_000L||lastView!=c.view()){
            located=c.now();lastView=c.view();
            var p=c.terrainPin(c.left()+c.w()/2,c.top()+c.h()/2);
            resolution="Overview";
            if(p!=null){
                int x=(int)Math.floor(p.p().x()),z=(int)Math.floor(p.p().z());
                resolution=recorded(x,z)!=0?"Center  1x1 local":"Center  2x2 public";
            }
        }
        return resolution;
    }
    long located;
    Relief lastView;
    String resolution="Overview";
    record Result(Key key,int[] abgr,long revision,int size){}
    // The painter owns this array until it publishes the finished tile.
    // Convert once here so a texture reload can reuse the same native pixels.
    static int[] nativePixels(int[] argb){
        for(int i=0;i<argb.length;i++)argb[i]=net.minecraft.util.ARGB.toABGR(argb[i]);
        return argb;
    }
    volatile Result ready;
    volatile boolean busy;
    DetailMap(Path folder){file=folder.resolve("surface-v2.gz");}
    void load(Ground g){
        if(g==null||base!=null)return;
        try(var in=new GZIPInputStream(getClass().getResourceAsStream("/wf-tint.gz"))){
            rgb=new byte[Ground.N*3];
            if(in.readNBytes(rgb,0,rgb.length)!=rgb.length)return;
        }catch(IOException ex){return;}
        if(Files.isRegularFile(file))try(var raw=Files.newInputStream(file);var in=Survey.reader(raw)){
            if(in.readInt()!=0x57463231)throw new IOException();
            int size=in.readInt();if(size<0||size>36134)throw new IOException();
            var block=ByteBuffer.allocate(256*Integer.BYTES);
            var pixels=block.asIntBuffer();
            for(int i=0;i<size;i++){
                int key=in.readInt();
                in.readFully(block.array());
                int[] data=new int[256];pixels.get(0,data);
                if(key>=0&&key<36134)chunks.put(key,data);
            }
        }catch(IOException e){System.err.println("Wayfinder could not load all surface tiles");}
        base=g;
    }
    void save()throws IOException{
        if(changes==0)return;
        Path tmp=file.resolveSibling("surface-v2.tmp");
        try(var raw=Files.newOutputStream(tmp);var out=Survey.writer(raw)){
            out.writeInt(0x57463231);out.writeInt(chunks.size());
            var block=ByteBuffer.allocate(256*Integer.BYTES);
            var pixels=block.asIntBuffer();
            for(var key:chunks.keySet()){
                out.writeInt(key);
                pixels.put(0,chunks.get(key));
                out.write(block.array());
            }
        }
        Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING);changes=0;
    }
    void merge(int key,int[] tile){
        if(base==null)return;
        int start=(key%203)*8+(key/203)*8*Ground.W,matching=0;
        for(int j=0;j<256;j++){
            int i=start+(j%16)/2+(j/32)*Ground.W;
            int h=(tile[j]>>>23)-65;
            if(h>-64&&base.y(i)>-64&&Math.abs(h-base.y(i))<7)matching++;
        }
        if(matching>=92&&!Arrays.equals(chunks.get(key),tile)){chunks.put(key,tile);changes++;revision++;}
    }
    // 9 bits of height and RGB 7/8/8. Missing local samples use the registered public grid.
    static int pack(int h,int color){return h<=-64||h>446?0:((h+65)<<23)|((color&0xfe0000)>>>1)|(color&65535);}
    static int color(int v){return ((v&0x7f0000)<<1)|(v&65535);}
    static int light(int c,int n){
        return Math.min(255,(c>>16)*n/256)<<16|Math.min(255,((c>>8)&255)*n/256)<<8|Math.min(255,(c&255)*n/256);
    }
    static int blend(int c,int d,int pct){
        int a=256-pct;
        return (((c&0xff00ff)*a+(d&0xff00ff)*pct)>>>8&0xff00ff)|(((c&0xff00)*a+(d&0xff00)*pct)>>>8&0xff00);
    }
    static int hash(int x,int z){
        int t=x*1597334677^z*381201581;t^=t>>>16;t*=0x45d9f3b;t^=t>>>16;return t&255;
    }
    int source(int x,int z){
        return sample(x-Ground.X,z-Ground.Z,chunk(x,z));
    }
    private int[] chunk(int x,int z){
        x-=Ground.X;z-=Ground.Z;
        return x<0||z<0||x>=Ground.W*2||z>=Ground.H*2||chunks.isEmpty()?null:chunks.get((x>>4)+203*(z>>4));
    }
    private int sample(int x,int z,int[] tile){
        if(x<0||z<0||x>=Ground.W*2||z>=Ground.H*2)return 0;
        int i=x/2+z/2*Ground.W;
        int v=tile==null?0:tile[(x&15)+(z&15)*16];
        int h=base.y(i);
        if(v!=0&&h<=-64)return v;
        if(h<=-64)return 0;
        int tint=((rgb[i*3]&255)<<16)|((rgb[i*3+1]&255)<<8)|(rgb[i*3+2]&255);
        // Keep the atlas palette across zoom levels. Map colors on the client
        // can otherwise turn a single tree or roof into a different biome.
        if(v!=0)return pack((v>>>23)-65,color(v)==0?tint:blend(tint,color(v),125));
        return pack(h,tint);
    }
    int height(int x,int z,int packed,Relief view){
        if(packed==0)return -65;
        int y=(packed>>>23)-65;
        if(!view.tilted())return y;
        int ix=(x-Ground.X)>>1,iz=(z-Ground.Z)>>1;
        int h=base.y(ix+iz*Ground.W);
        return h<=-64?y:y+view.centerHeight(ix,iz)-h;
    }
    double project(Chart c,double x,double z,double coarse){
        if(cache.isEmpty())return coarse;
        int bx=(int)Math.floor(x),bz=(int)Math.floor(z);
        int ix=(bx-Ground.X)>>1,iz=(bz-Ground.Z)>>1;
        if(ix<0||iz<0||ix>=Ground.W||iz>=Ground.H)return coarse;
        int local=chunks.isEmpty()?0:recorded(bx,bz);
        // Public route samples sit exactly at grid centres. Without a local
        // override the interpolated and detailed heights already agree.
        if(local==0&&x==Ground.X+ix*2+1&&z==Ground.Z+iz*2+1)return coarse;
        int packed=local!=0?local:sample(bx-Ground.X,bz-Ground.Z,null);
        int h=height(bx,bz,packed,c.view());
        if(h<=-64)return coarse;
        double v=.36*x+.48*z-.52*(h-96);
        if(v==coarse)return coarse;
        double u=c.view().u(x,z);
        lastMid=projectionKey(lastMid,u,v,true);
        var mid=cache.get(lastMid);
        double weight=mid==null?0:c.detailWeight()*mid.fade(c.now());
        if(weight<1&&c.close()){
            lastNear=projectionKey(lastNear,u,v,false);
            var near=cache.get(lastNear);
            if(near!=null)weight+=(1-weight)*c.closeWeight()*near.fade(c.now());
        }
        return coarse+(v-coarse)*weight;
    }
    int[] render(Key key){return render(key,PX);}
    int[] render(Key key,int pixels){
        int PX=pixels,SIDE=key.medium?MID:DetailMap.SIDE,S=PX/SIDE;
        int[] image=new int[PX*PX];
        Arrays.fill(image,0xff101f30);
        int u=key.x*SIDE,v=key.z*SIDE;
        boolean tilt=key.tilted;
        var view=Relief.view(tilt);
        int x0=tilt?(int)(.8*u+v)-95:u-1,z0=tilt?(int)(-.6*(u+SIDE)+v*4/3.)-130:v-1;
        int nx=tilt?SIDE*2+353:SIDE+2,nz=tilt?SIDE*2+465:SIDE+2;
        // The shadow kernel reaches three rows north and one south. Keep
        // only that window, plus the two colour rows needed for lookahead.
        // Every block in this tile uses the same projected top face.
        // Compute the pixel span and visible wall of each column once.
        int left=tilt?-(int)Math.ceil(.6*S):0,right=tilt?(int)Math.ceil(.8*S):S;
        int[] starts=new int[right-left],stops=new int[right-left];
        boolean[] southFace=new boolean[right-left];
        for(int a=left;a<right;a++){
            double q=(a+.5)/S;
            int start=tilt?(int)Math.round((q<0?-.8*q:.45*q)*S):0;
            starts[a-left]=start;
            stops[a-left]=tilt?Math.max(start+1,(int)Math.round((q<.2?.75+.45*q:1-.8*q)*S)):S;
            southFace[a-left]=q<.2;
        }
        int band=Math.max(1,S/2),shift=Integer.numberOfTrailingZeros(band);
        int clusterShift=Math.max(0,shift-1);
        int[][] colors=new int[2][nx],rows=new int[5][nx];
        for(int row=0;row<nz;row++){
            int rz=z0+row;
            int[] next=colors[row%2],below=rows[row%5],tile=null;
            // The visible x range moves diagonally as z changes. Clear the
            // unused parts of recycled rows so shadows never sample stale pixels.
            int first=tilt?Math.clamp((int)Math.floor((u+.6*rz-11)/.8)-x0,0,nx):0;
            int end=tilt?Math.clamp((int)Math.ceil((u+.6*rz+SIDE+11)/.8)-x0,0,nx):nx;
            Arrays.fill(next,0,first,0);Arrays.fill(next,end,nx,0);
            Arrays.fill(below,0,first,-65);Arrays.fill(below,end,nx,-65);
            for(int i=first;i<end;i++){
                int x=x0+i;
                if(i==first||(x&15)==0)tile=chunk(x,rz);
                if(tilt&&Math.abs(.8*x-.6*rz-u-SIDE*.5)>SIDE*.5+10){
                    next[i]=0;below[i]=-65;continue;
                }
                next[i]=sample(x-Ground.X,rz-Ground.Z,tile);
                below[i]=height(x,rz,next[i],view);
            }
            if(row<2)continue;
            int j=row-1,z=z0+j;
            int[] src=colors[j%2],heights=rows[j%5],above=rows[(j-1)%5];
            // The preceding row differs by less than one projected column.
            // Exclude the empty ends of each tilted scanline.
            for(int i=Math.max(1,first-1),last=Math.min(nx-1,end+1);i<last;i++){
                int x=x0+i;
                if(src[i]==0)continue;
                int y=heights[i],south=y-below[i],east=y-heights[i+1];
                double ax=tilt?.8*x-.6*z:x,az=tilt?.36*x+.48*z-.52*(y-96):z;
                if(ax<u-1||ax>u+SIDE+1||az>v+SIDE||az+(tilt?.52*Math.max(0,Math.max(east,south)):0)<v-1)continue;
                int c=color(src[i]),r=c>>16,g=c>>8&255,b=c&255;
                int flag=base.flags((x-Ground.X)/2+(z-Ground.Z)/2*Ground.W);
                boolean wet=(flag&4)!=0,lava=(flag&32)!=0,green=g>r*.96&&g>b*1.13;
                int noise=hash(x,z);
                if(wet){
                    int shore=Math.clamp(Math.max(Math.max(heights[i-1],heights[i+1]),Math.max(above[i],below[i]))-y,0,3);
                    c=blend(0x15517d,0x54dfd1,(int)(68+24*Math.sin(z*.4+x*.34)+noise*.10)+shore*27);
                }
                else if(lava)c=blend(0xcb3c22,0xffc13d,noise*2/3);
                else {
                    int lum=(26*r+62*g+12*b)/100;
                    if(green){
                        c=blend(c,blend(0x145746,0xa6d976,Math.clamp((lum-35)*256/120,0,256)),179);
                        // Small, world-anchored patches, with cooler shadows and
                        // warm tips on exposed foliage at either tile resolution.
                        int patch=hash(x>>2,z>>2);
                        c=blend(c,patch<118?0x116062:0xb5ce65,18+Math.abs(patch-128)/7);
                    }else if(r>g*1.14&&r>b*1.32)c=blend(c,blend(0x663d32,0xffbd68,Math.min(256,lum*256/175)),123);
                    else if(Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b))<28)
                        c=blend(c,blend(0x263044,0xc9daea,Math.clamp((lum-35)*256/165,0,256)),133);
                }
                int west=heights[i-1]-y,north=above[i]-y;
                int occlusion=Math.max(0,west)+Math.max(0,north)+Math.max(0,-south)+Math.max(0,-east);
                int shade=0;
                if(i>6&&j>6)for(int t=1;t<=6;t++)shade=Math.max(shade,rows[(j-(t+1)/2)%5][i-t]-y-t);
                int shadow=Math.min(42,occlusion*7)+Math.min(52,shade*12);
                int brightness=Math.clamp(260+(noise-128)/(green?8:12)-shadow+Math.clamp(east+south,-2,3)*7,150,320);
                c=light(c,brightness);
                if(shadow>12&&!lava)c=blend(c,green?0x103548:0x283657,shadow/2);
                int dx=(int)Math.round((ax-u)*S),dy=(int)Math.round((az-v)*S);
                int southDepth=tilt&&south>0?(int)Math.round(.52*S*south):0;
                int eastDepth=tilt&&east>0?(int)Math.round(.52*S*east):0;
                boolean leaves=green&&!wet&&!lava;
                int wall=leaves?blend(c,0x133855,60):c;
                for(int a=Math.max(left,-dx);a<Math.min(right,PX-dx);a++){
                    int xx=dx+a,start=starts[a-left],stop=stops[a-left];
                    boolean facingSouth=southFace[a-left];
                    int depth=facingSouth?southDepth:eastDepth;
                    // A one-pixel overlap seals rounding gaps where an older
                    // cliff face can peek through adjoining top diamonds.
                    if(tilt&&S>=4&&dy+start>0&&dy+start<=PX)
                        image[(dy+start-1)*PX+xx]=0xff000000|c;
                    int column=x*41+a,seed=z*71;
                    for(int t=Math.max(-dy,start);t<Math.min(PX-dy,stop);t++){
                        int grain=hash(column,seed+t);
                        int tone=247+(grain>>4);
                        if(wet)tone=grain>222&&t==stop-2?336:254;
                        else{
                            if(t==start&&west<0)tone+=29;
                            if(t==stop-1&&depth>0)tone+=19;
                            if(leaves&&S>=4){
                                int cluster=hash(column>>1,(seed+t)>>1);
                                tone+=cluster>206?37:cluster<52?-24:0;
                            }
                        }
                        image[(dy+t)*PX+xx]=0xff000000|light(c,tone);
                    }
                    // Position wall bands in world height, not screen pixels.
                    // Keep the top edge bright and shade the foot of a ledge.
                    for(int gy=Math.max(-dy-stop,0),lastY=Math.min(depth,PX-dy-stop);gy<lastY;gy++){
                        int level=y-(gy>>shift);
                        int grain=hash(column,seed+gy);
                        int tone=(facingSouth?207:159)-Math.min(53,(gy*4)>>shift)+(grain>>4);
                        int seam=gy&(band-1);
                        if(leaves){
                            int cluster=hash((column+level*3)>>clusterShift,seed+level);
                            tone+=cluster>196?29:cluster<58?-22:0;
                            if(gy<band*2)tone+=12;
                        }else{
                            int rock=hash(x*31+z,level);
                            tone+=(rock>>3)-16;
                            if(band>=4&&seam==band-1)tone-=17;
                            if(band>=4&&seam==0)tone+=8;
                        }
                        if(gy>=depth-band)tone-=16;
                        image[(dy+stop+gy)*PX+xx]=0xff000000|light(wall,tone);
                    }
                }
            }
        }
        if(tilt)for(int i=PX+1;i<image.length-PX-1;i++){
            if(image[i]!=0xff101f30)continue;
            if(image[i-PX]!=0xff101f30&&image[i+PX]!=0xff101f30)image[i]=image[i-PX];
            else if(i%PX!=0&&i%PX!=PX-1&&image[i-1]!=0xff101f30&&image[i+1]!=0xff101f30)image[i]=image[i-1];
        }
        return image;
    }
    static final class Tile extends TextureProvider2d {
        final int[] abgr;
        final int size;
        Tile(int[] abgr,int size){
            if(size<=0||(long)size*size!=abgr.length)throw new IllegalArgumentException("Invalid map tile size");
            this.abgr=abgr;this.size=size;
        }
        @Override public TextureContents prepareState(ResourceManager manager,Identifier id){
            NativeImage image=new NativeImage(size,size,false);
            try{
                image.getPixelBytes().order(java.nio.ByteOrder.nativeOrder()).asIntBuffer().put(abgr);
                return new TextureContents(image,new TextureMetadataSection(true,true,MipmapStrategy.AUTO,0));
            }catch(RuntimeException|Error failure){
                image.close();
                throw failure;
            }
        }
    }
    void draw(Chart c,GuiGraphicsExtractor graphics){
        if(base==null||c.zoom()<c.detailStart())return;

        lastDraw=c.now();
        Result result=ready;
        if(result!=null)ready=null;
        uploaded=false;
        // An older worker can finish after switching presets or refreshing terrain.
        if(result!=null&&result.revision==paintedRevision&&result.size==tilePixels){
            var k=result.key;
            Identifier id=Identifier.fromNamespaceAndPath("mb_wayfinder","surface/"+(k.medium?"medium/":"near/")+k.x+"_"+k.z+"_"+(k.tilted?1:0));
            if(cache.size()>=40)cache.pollFirstEntry().getValue().release();
            cache.put(k,new Cached(id,0,new Tile(result.abgr,result.size)));
        }
        Key mid=drawLayer(c,graphics,true);
        Key near=c.close()?drawLayer(c,graphics,false):null;
        Key missing=mid!=null?mid:near;
        if(missing!=null&&!busy&&ready==null){
            var k=missing;busy=true;long rev=paintedRevision;
            int size=tilePixels;
            painter.execute(()->{
                try{ready=new Result(k,nativePixels(render(k,size)),rev,size);}
                finally{busy=false;}
            });
        }
    }
    Key drawLayer(Chart c,GuiGraphicsExtractor graphics,boolean medium){
        int SIDE=medium?MID:DetailMap.SIDE;
        double opacity=medium?c.detailWeight():c.closeWeight();
        int centerX=(int)Math.floor(c.cx()/SIDE),centerZ=(int)Math.floor(c.cz()/SIDE);
        Key missing=null;
        double best=Double.POSITIVE_INFINITY;
        // Both zoom thresholds keep visible tiles within three of centre.
        // Clip each axis once, using the same rounded edges as the blit.
        int firstX=centerX-3,lastX=centerX+3,firstZ=centerZ-3,lastZ=centerZ+3;
        while(firstX<=lastX&&c.x((firstX+1)*SIDE)<=c.left())firstX++;
        while(lastX>=firstX&&c.x(lastX*SIDE)>=c.left()+c.w())lastX--;
        while(firstZ<=lastZ&&c.y((firstZ+1)*SIDE)<=c.top())firstZ++;
        while(lastZ>=firstZ&&c.y(lastZ*SIDE)>=c.top()+c.h())lastZ--;
        for(int z=firstZ;z<=lastZ;z++)for(int x=firstX;x<=lastX;x++){
            int a=x*SIDE,b=z*SIDE;
            Key k=new Key(x,z,c.view().tilted(),medium);var id=visibleTile(k);
            if(id!=null){
                if(id.pending()!=null){
                    // Keep the one-upload-per-frame limit even on a fast return pan.
                    if(uploaded)continue;
                    Minecraft.getInstance().getTextureManager().registerProvider(id.image(),id.pending());
                    uploaded=true;
                    id=new Cached(id.image(),c.now());
                    cache.put(k,id);
                }
                c.layer(graphics,id.image(),a,b,SIDE,SIDE,opacity*id.fade(c.now()));
            }else{
                double d=Math.hypot(a+SIDE*.5-c.cx(),b+SIDE*.5-c.cz());
                if(d<best){best=d;missing=k;}
            }
        }
        return missing;
    }
}
