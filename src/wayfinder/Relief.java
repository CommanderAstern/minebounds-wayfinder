package wayfinder;
import java.io.*;
import java.util.zip.GZIPInputStream;
import wayfinder.Atlas.Point;
import wayfinder.Atlas.Ground;

// Screen-plane distances in blocks. The light and extrusion are baked offline.
// Pins refer to the visible surface. Live walking samples have known foot heights.
final class Relief {
    static final int X=-1984,Y=-1344,W=3840,H=2688;
    static final int DX=-448,DY=-160,DW=704,DH=544;
    static final Relief FLAT=new Relief(null);
    private static final class Holder {static final Relief VIEW=load();}
    private final short[] roof;
    private Relief(short[] roof){this.roof=roof;}
    static Relief view(boolean enabled){return enabled?Holder.VIEW:FLAT;}
    static Relief load(){
        try(var in=new DataInputStream(new BufferedInputStream(new GZIPInputStream(
                Relief.class.getResourceAsStream("/wf-relief.gz"))))){
            short[] height=new short[Ground.N];
            for(int i=0;i<height.length;i++)height[i]=in.readShort();
            return new Relief(height);
        }catch(IOException|RuntimeException ex){return FLAT;}
    }
    boolean tilted(){return roof!=null;}
    double u(double x,double z){return tilted()?.8*x-.6*z:x;}
    double v(double x,double z){return tilted()?.36*x+.48*z-.52*(surface(x,z)-96):z;}
    double floorV(Point p){return tilted()?.36*p.x()+.48*p.z()-.52*(p.y()-1-96):p.z();}
    double u(Point p){return u(p.x(),p.z());}
    double v(Point p){return v(p.x(),p.z());}
    double surface(double x,double z){
        if(!tilted())return 96;
        double a=(x-Ground.X-1)*.5,b=(z-Ground.Z-1)*.5;
        int i=(int)Math.floor(a),j=(int)Math.floor(b);
        if(i<0||j<0||i>=Ground.W-1||j>=Ground.H-1)return 96;
        double fx=a-i,fz=b-j;
        int k=j*Ground.W+i;
        double n=sample(k)*(1-fx)+sample(k+1)*fx;
        double s=sample(k+Ground.W)*(1-fx)+sample(k+Ground.W+1)*fx;
        return n+(s-n)*fz;
    }
    // At the centre of a grid cell the interpolation weights are exactly 0.
    int centerHeight(int x,int z){
        if(!tilted()||x<0||x>=Ground.W-1||z<0||z>=Ground.H-1)return 96;
        return sample(z*Ground.W+x);
    }
    private int sample(int i){return roof[i]<=-64?96:roof[i];}
    double yaw(double radians){
        double dx=-Math.sin(radians),dz=Math.cos(radians);
        return Math.atan2(u(dx,dz),tilted()?-(.36*dx+.48*dz):-dz);
    }
    static final class Bounds {
        final Relief view;
        double l=Double.POSITIVE_INFINITY,t=l,r=-l,b=-l;
        Bounds(Relief view){this.view=view;}
        void add(Point p){
            double a=view.u(p),v=view.v(p);
            l=Math.min(l,a);t=Math.min(t,v);r=Math.max(r,a);b=Math.max(b,v);
        }
        double centerX(){return (l+r)*.5;}
        double centerY(){return (t+b)*.5;}
        double scale(int width,int height){
            return Math.clamp(Math.min(Math.max(34,width-66)/(r-l+25),Math.max(26,height-58)/(b-t+25)),.009,3.7);
        }
    }
}
