import java.nio.file.*;
import java.io.*;
import java.awt.image.*;
import javax.imageio.ImageIO;
import java.util.zip.*;
import java.util.*;

// Offline orthographic voxel rasterizer. Reads the public ground grid directly.
// Run from the source tree with "java tools/Bake.java path/to/ground.bin".
public class Bake {
    static final int W=1624,H=1420,N=W*H,AA=3,WW=3840,HH=2688,L=-1984,T=-1344;
    static final int DX=-448,DY=-160,DW=704,DH=544;
    static final int width=WW*AA,height=HH*AA;
    static final int[] pixels=new int[width*height],elev=new int[N],flag=new int[N],color=new int[N],shore=new int[N];
    static final double[] roof=new double[N];
    static final File root=new File("res/assets/mb_wayfinder/textures");
    static final int[] dx={-1,0,1,-1,1,-1,0,1},dz={-1,-1,-1,0,0,1,1,1};
    static double limit(double a){return Math.min(1,Math.max(0,a));}
    static int sat(double n){return Math.clamp((int)n,0,255);}
    static int rgb(double r,double g,double b){return (sat(r)<<16)|(sat(g)<<8)|sat(b);}
    static int mix(int a,int b,double t){
        return rgb((a>>16)*(1-t)+(b>>16)*t,((a>>8)&255)*(1-t)+((b>>8)&255)*t,(a&255)*(1-t)+(b&255)*t);
    }
    static int lit(int c,double m){
        return rgb((c>>16)*m+4,((c>>8)&255)*m+7,(c&255)*m+12);
    }
    static double noise(int v){
        v^=v>>>16;v*=0x7feb352d;v^=v>>>15;v*=0x846ca68b;v^=v>>>16;return (v&65535)/65535.;
    }
    static double cloud(double x,double y){
        int a=(int)Math.floor(x),b=(int)Math.floor(y);
        double s=x-a,t=y-b;s=s*s*(3-2*s);t=t*t*(3-2*t);
        int i=a+32771*b;
        return (1-t)*((1-s)*noise(i)+s*noise(i+1))+t*((1-s)*noise(i+32771)+s*noise(i+32772));
    }
    static boolean wet(int i){return (flag[i]&4)!=0;}
    static boolean fire(int i){return (flag[i]&32)!=0;}
    static void load(String name)throws Exception{
        byte[] b;
        try(var f=new GZIPInputStream(Files.newInputStream(Path.of(name)))){b=f.readNBytes(6*N);}
        if(b.length!=6*N)throw new IOException("Incomplete grid");
        for(int i=0;i<N;i++){
            int j=i*3,k=j+N*3;
            int h=(b[j]&255)+((b[j+1]&3)<<8)-64;
            flag[i]=b[j+1]&252;elev[i]=h;
            color[i]=((b[k]&255)<<16)|((b[k+1]&255)<<8)|(b[k+2]&255);
            shore[i]=wet(i)||fire(i)?60:0;
        }
        // Compress the highest tree tops over their local base to keep trails legible.
        try(var f=new DataOutputStream(new GZIPOutputStream(Files.newOutputStream(Path.of("res/wf-relief.gz"))))){
            for(int i=0;i<N;i++){
                int y=elev[i],x=i%W,z=i/W;
                if(y>-64&&!wet(i)&&!fire(i)&&x>6&&z>6&&x<W-7&&z<H-7){
                    int sum=0,count=0;
                    for(int j=0;j<8;j++){
                        int other=elev[i+5*(dx[j]+dz[j]*W)];
                        if(other>-64){sum+=Math.min(y,other);count++;}
                    }
                    if(count>0)y-=Math.max(0,(int)((y-sum/count-4)*.54));
                }
                roof[i]=y;f.writeShort(y);
            }
        }
        for(int i=W+1;i<N;i++)shore[i]=Math.min(shore[i],Math.min(shore[i-W],shore[i-1])+1);
        for(int i=N-W-2;i>=0;i--)shore[i]=Math.min(shore[i],Math.min(shore[i+W],shore[i+1])+1);
    }
    // Upper-left afternoon light, soft directional occlusion and cool recesses.
    static boolean canopy(int i){
        int c=color[i],r=c>>16,g=(c>>8)&255,b=c&255;
        return !wet(i)&&!fire(i)&&g>=r*.92&&g>b*1.13&&g<170;
    }
    static int topColor(int i,int x,int z){
        double y=roof[i],random=noise(i);
        if(wet(i)){
            double t=limit((shore[i]-1)*.045);
            int c=mix(0x29c1b2,0x0a4777,Math.sqrt(t));
            if(shore[i]==1)c=mix(c,0xa5fff1,.62);
            double ripple=Math.cos(.72*x+1.03*z+Math.sin(x*.27)+.25*Math.sin(z)+cloud(x*.058,z*.09)*6);
            return mix(c,0x92f2eb,limit((ripple-.88)*1.8)*random);
        }
        if(fire(i)){
            double w=cloud(x*.03,z*.022)*10,d=cloud(x*.066+w,z*.061);
            double f=.32*cloud(x*.02,z*.022)+.25*d+.22*cloud(x*.17+w,z*.16+w)+.12*random;
            double crack=Math.max(0,1-24*Math.abs(d-.52));
            int base=mix(0x922330,0xff8c25,limit((f-.15)*1.42));
            return mix(base,0xffdb63,shore[i]<2?.65:crack*.49);
        }
        double ao=0,shadow=0,normal=0,rim=0;
        if(x>=16&&x<W-16&&z>=16&&z<H-16){
            for(int j=0;j<8;j++){
                int d=dx[j]+W*dz[j];
                double diff=roof[i+d]-y;
                ao+=limit(diff/6)+.62*limit((roof[i+3*d]-y)/11);
                rim+=limit(-diff/6);
                normal+=(dx[j]-.56*dz[j])*Math.clamp(diff,-3,3);
            }
            for(int t=1;t<=15;t++){
                double high=roof[i-t+W*((t*2+1)/3)]-y-1.85*t;
                shadow=Math.max(shadow,limit((high+.4)/6.)*(1-.032*t));
            }
        }
        int c=color[i];
        double r=c>>16,g=(c>>>8)&255,b=c&255;
        double luma=.26*r+.62*g+.12*b;
        if(g>r*.97&&g>b*1.12){
            double blend=limit((luma-35)/120);
            int moss=mix(0x145746,0xa6d976,blend);
            c=mix(c,moss,.70);
        }else if(r>g*1.14&&r>b*1.32)c=mix(c,mix(0x663d32,0xffbd68,limit(luma/175)),.48);
        else if(Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b))<28)
            c=mix(c,mix(0x263044,0xc9daea,limit((luma-35)/165)),.52);
        double light=1.04+normal*.018+rim*.027-.026*ao-.27*shadow+(random-.5)*.058;
        if(canopy(i)){
            double sun=cloud(.087*x,.087*z);
            light+=sun*.21-.095;
            c=mix(c,0x075055,.24*(1-sun));
        }
        c=lit(c,Math.clamp(light,.4,1.58));
        c=mix(c,0x14223c,limit(shadow*.28+ao*.012));
        if(shadow<.2&&normal>1)c=mix(c,0xffdc92,limit((normal+rim)*.013));
        return c;
    }
    static void column(int sx,int y0,int y1,int c){
        if(sx<0||sx>=width)return;
        int i=Math.max(0,y0)*width+sx,stop=Math.min(height,y1)*width+sx;
        for(;i<stop;i+=width)pixels[i]=c;
    }
    static void face(int x,int a,int b,int sun,int shade,int i,double u,double v,boolean leafy,boolean side){
        if(x<0||x>=width)return;
        int bottom=Math.min(height,b),range=Math.max(AA*3,b-a);
        for(int y=Math.max(0,a);y<bottom;y++){
            double rise=(y-a)/(double)AA,across=(x-u)/AA;
            int level=(int)Math.floor(roof[i]-rise/.52);
            int band=Math.floorDiv(level,leafy?2:4);
            double variation=noise((int)(x/3.0)+band*44117+(int)(v/6)*4011);
            double texture=noise(i*29+band*5731+(side?7:0));
            double t=limit((y-a)/(double)range*.87+(1-Math.exp(-rise*.12))*.34);
            int c=mix(sun,shade,t);
            if(leafy){
                double tuft=noise(i+(int)Math.floor(across*1.5)*379+level*117);
                c=mix(c,0x10333b,limit((rise-2)*.085)*.62);
                if(rise<6+2*texture&&tuft>.56)c=mix(c,variation>.6?0x5e995c:0x328070,.15+tuft*.26);
                if(rise>7&&variation>.88)c=mix(c,0x2f5b54,.29);
            }else{
                if(Math.floorMod(level,4)==0&&rise>1.2)c=mix(c,0x141831,.12);
                if(variation>.93&&rise<3)c=mix(c,0xffcc82,.13);
            }
            pixels[y*width+x]=lit(c,.79+variation*.16+texture*.16);
        }
    }
    static void crown(double u,double v,int i,int c){
        if(!canopy(i))return;
        int px=(int)(u+.15*AA),py=(int)(v+.8*AA);
        int base=mix(c,0x1c5241,.13);
        double variation=noise(i*499);
        for(int k=0;k<6;k++){
            int xx=px+(int)Math.round((noise(i*3+k*189)-.5)*AA*2.6);
            int yy=py+(int)Math.round((noise(i+k*139)-.5)*AA*1.8);
            if(xx<3||xx>=width-3||yy<3||yy>=height-3)continue;
            int j=yy*width+xx;
            int leaf=mix(base,0x93ce65,.16*variation);
            if(k%3==0)leaf=mix(leaf,0x194043,.22);
            pixels[j]=leaf;pixels[j-1]=leaf;
            pixels[j-width]=mix(leaf,0xffed8a,.045+variation*.12);
            if(variation>.4)pixels[j+1]=mix(leaf,0x102f30,.14);
        }
    }
    // Sweep an extruded parallelogram in screen columns. Shared edges use
    // identical rounding on all four faces, even at fractional zoom.
    static void block(double u,double v,int c,double south,double east,int i){
        int left=mix(lit(c,.75),0x2a4554,.13),right=mix(lit(c,.46),0x1d2541,.3);
        int darkL=mix(left,0x14263e,.54),darkR=mix(right,0x142039,.62);
        boolean leafy=canopy(i);
        if(leafy){
            left=mix(left,0x105249,.21);right=mix(right,0x123d44,.43);
            darkL=mix(left,0x122f3b,.55);darkR=mix(right,0x132239,.68);
        }
        double start=u-1.2*AA,stop=u+1.6*AA;
        for(int sx=(int)Math.ceil(start-.5);sx<stop-.5;sx++){
            double q=(sx+.5-u)/AA;
            double near=v+(q<0?-.8*q:.45*q)*AA;
            double far=v+(q<.4?1.5+.45*q:2-.8*q)*AA;
            int y0=(int)Math.ceil(near-.5-1e-6),y1=(int)Math.ceil(far-.5-1e-6);
            boolean southFace=q<.4;
            int extent=(int)Math.ceil(far+(southFace?south:east)-.5-1e-6);
            if(extent>y1){
                int face=southFace?left:right,dark=southFace?darkL:darkR;
                if(extent-y1>AA)face(sx,y1,extent,face,dark,i,u,v,leafy,southFace);
                else column(sx,y1,extent,face);
            }
            column(sx,y0,y1,c);
            if(!leafy&&!wet(i)&&!fire(i)&&y1-y0>2){
                double grain=noise(i*237+sx);
                if(grain>.80)column(sx,y0+1,y0+2,mix(c,0xffedb8,.14));
                else if(grain<.13)column(sx,y1-2,y1-1,mix(c,0x23334a,.15));
            }
            if(y1-y0>1&&extent-y1>2&& !wet(i)&&!fire(i)&&!leafy)
                column(sx,y1-1,y1,mix(c,0xffebac,.19));
        }
    }
    static void draw(){
        Arrays.fill(pixels,0x101f30);
        for(int z=0;z<H;z++)for(int x=0;x<W;x++){
            int i=z*W+x;if(roof[i]<=-64)continue;
            int a=x*2-1824,b=z*2-1136;
            double u=(.8*a-.6*b-L)*AA,v=(.36*a+.48*b-.52*(roof[i]-96)-T)*AA;
            double south=Math.max(0,roof[i]-(z<H-1?roof[i+W]:-64));
            double east=Math.max(0,roof[i]-(x<W-1?roof[i+1]:-64));
            int tint=topColor(i,x,z);
            block(u,v,tint,south*.52*AA,east*.52*AA,i);
            crown(u,v,i,tint);
        }
    }
    // Visible, terrain-anchored sparkle locations. No game state or player data.
    static void accents()throws Exception{
        try(var out=new DataOutputStream(new GZIPOutputStream(Files.newOutputStream(Path.of("res/wf-accents.gz"))))){
            for(int i=0;i<N;i++){
                if(roof[i]<=-64)continue;
                int x=(i%W)*2-1823,z=(i/W)*2-1135;
                double u=.8*x-.6*z,v=.36*x+.48*z-.52*(roof[i]-96);
                int px=(int)((u-L)*AA),py=(int)((v-T)*AA);
                if(px<0||px>=width||py<0||py>=height)continue;
                int c=pixels[py*width+px],r=c>>16,g=(c>>8)&255,b=c&255;
                int style=0;
                if(wet(i)&&b>r+30&&g>r+12)style=1;
                else if(fire(i)&&r>170&&r>g+27)style=2;
                else if(canopy(i)&&g>r&&g>b&&roof[i]>60)style=3;
                else if((flag[i]&128)!=0&&r>150&&r>g+10&&b<g*.91)style=4;
                if(style==0||noise(i*3059)>(style==1?.031:style==2?.012:style==3?.014:.035))continue;
                out.writeShort((int)Math.round(u));out.writeShort((int)Math.round(v));out.writeByte(style);
            }
        }
    }
    static int seaChart(double x,double y){
        double r=limit((1-Math.pow(Math.max(Math.abs(x-1920)/1920,Math.abs(y-1344)/1344),4))*1.45);
        double u=x*.8+y,v=-x*.6+y*4/3;
        double du=Math.abs(Math.IEEEremainder(u,144)),dv=Math.abs(Math.IEEEremainder(v,144));
        double grid=limit(1-Math.min(du,dv)/4)+limit(1-Math.max(du,dv)/10)*2;
        double halo=limit(1-Math.hypot((x-1700)/1900,(y-1250)/1350));
        double weight=(.035+.07*halo+.035*grid)*r;
        return mix(0x101f30,0x498798,weight);
    }
    static void save(String file,int x,int y,int w,int h,int stride)throws Exception{
        var out=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
        for(int j=0;j<h;j++)for(int i=0;i<w;i++){
            int k=(y+j*stride)*width+x+i*stride;
            int r=0,g=0,b=0;
            for(int dz=0;dz<stride;dz++,k+=width)for(int dx=0;dx<stride;dx++){
                int c=pixels[k+dx];r+=c>>16;g+=(c>>8)&255;b+=c&255;
            }
            int n=stride*stride;
            int color=rgb(r/n,g/n,b/n);
            if(color==0x101f30)color=seaChart((x+i*stride)/(double)AA,(y+j*stride)/(double)AA);
            out.setRGB(i,j,color);
        }
        ImageIO.write(out,"png",new File(root,file+".png"));
    }
    public static void main(String[] args)throws Exception{
        load(args[0]);draw();accents();
        save("ridge",0,0,WW,HH,AA);
        save("region",0,0,WW/4,HH/4,AA*4);
        save("wardenfall",(DX-L)*AA,(DY-T)*AA,DW*AA,DH*AA,1);
    }
}
