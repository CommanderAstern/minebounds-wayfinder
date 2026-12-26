package wayfinder;
import wayfinder.Atlas.Ground;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import java.io.*;
import java.nio.file.*;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;

// The render thread only copies loaded height samples. A single background executor
// merges validated samples into the route graph and serializes the local cache.
final class Survey {
    final Path file;
    final DetailMap detail;
    final ExecutorService worker;
    final Map<Integer,short[]> tiles=new ConcurrentHashMap<>();
    final BitSet seen=new BitSet();
    Ground map;
    int step,dirty;
    volatile String error="";
    static final int COLS=203,ROWS=177;
    Survey(Path dir,ExecutorService w){detail=new DetailMap(dir);file=dir.resolve("survey.gz");worker=w;}
    // Terrain compression shares the route worker with navigation requests.
    private static final class TerrainOutput extends GZIPOutputStream{
        TerrainOutput(OutputStream file)throws IOException{
            super(file,16384);
            def.setLevel(Deflater.BEST_SPEED);
        }
    }
    static DataOutputStream writer(OutputStream file)throws IOException{
        return new DataOutputStream(new BufferedOutputStream(new TerrainOutput(file)));
    }
    static DataInputStream reader(InputStream file)throws IOException{
        return new DataInputStream(new BufferedInputStream(new GZIPInputStream(file,16384)));
    }
    Ground ground(){
        if(map!=null)return map;
        try{map=new Ground();}catch(IOException e){error="Terrain unavailable";return null;}
        if(Files.isRegularFile(file))try(var raw=Files.newInputStream(file);var in=Survey.reader(raw)){
            if(in.readInt()!=0x57463131)throw new IOException();
            int size=in.readInt();if(size<0||size>COLS*ROWS)throw new IOException();
            var block=ByteBuffer.allocate(64*Short.BYTES);
            var heights=block.asShortBuffer();
            for(int k=0;k<size;k++){
                int key=in.readInt();if(key<0||key>=COLS*ROWS)throw new IOException();
                in.readFully(block.array());
                short[] a=new short[64];heights.get(0,a);
                merge(key,a);
            }
        }catch(IOException e){error="Partial survey • rebuilding";}
        detail.load(map);
        return map;
    }
    void sample(ClientLevel world,int sx,int sz){
        for(int tries=0;tries<5;tries++){
            int n=step++%81,x=sx+(n%9+4)%9-4,z=sz+(n/9+4)%9-4;
            int a=x+114,b=z+71;
            if(a<0||a>=COLS||b<0||b>=ROWS)continue;
            int key=a+b*COLS;if(seen.get(key))continue;
            var chunk=world.getChunkSource().getChunk(x,z,ChunkStatus.FULL,false);
            if(chunk==null)continue;
            short[] values=new short[64];
            var p=new net.minecraft.core.BlockPos.MutableBlockPos();
            int[] surface=new int[256];
            for(int i=0;i<256;i++){
                int bx=x*16+i%16,bz=z*16+i/16;
                int y=chunk.getHeight(Heightmap.Types.WORLD_SURFACE,bx,bz);
                // The route graph samples the odd X and Z of each 2x2 square.
                if((bx&1)!=0&&(bz&1)!=0)values[(i/32)*8+(i%16)/2]=(short)y;
                if(y<chunk.getMinY())continue;
                p.set(bx,y,bz);
                surface[i]=DetailMap.pack(y,chunk.getBlockState(p).getMapColor(world,p).col);
            }
            seen.set(key);
            worker.execute(()->{if(ground()!=null){detail.merge(key,surface);if(merge(key,values))dirty++;if(dirty>=96||detail.changes>=240)flush();}});
            break;
        }
    }
    boolean merge(int key,short[] values){
        int first=key%COLS*8+key/COLS*8*Ground.W,matched=0;
        for(int j=0;j<64;j++){
            int i=first+j%8+j/8*Ground.W;
            if(map.valid(i)&&Math.abs(map.y(i)-values[j])<=5)matched++;
        }
        if(matched<24||Arrays.equals(tiles.get(key),values))return false;
        for(int j=0;j<64;j++){
            int i=first+j%8+j/8*Ground.W;
            int h=values[j]+64;
            if(h<=0||h>1023||!map.valid(i)||Math.abs(map.y(i)-values[j])>8)continue;
            map.data[3*i]=(byte)h;
            map.data[3*i+1]=(byte)((map.flags(i)&252)|(h>>8));
        }
        tiles.put(key,values);return true;
    }
    void flush(){
        try{detail.save();}catch(IOException ex){error="Surface save failed";}
        if(dirty==0)return;
        Path tmp=file.resolveSibling("survey.tmp");
        try{
            try(var raw=Files.newOutputStream(tmp);var out=Survey.writer(raw)){
                out.writeInt(0x57463131);out.writeInt(tiles.size());
                var block=ByteBuffer.allocate(64*Short.BYTES);
                var heights=block.asShortBuffer();
                for(var key:tiles.keySet()){
                    out.writeInt(key);
                    heights.put(0,tiles.get(key));
                    out.write(block.array());
                }
            }
            Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING);dirty=0;
        }catch(IOException e){error="Could not save local map";}
    }
}
