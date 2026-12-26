package wayfinder;

import java.util.Arrays;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.joml.Matrix3x2f;
import org.joml.Vector4f;

// Camera and map share the same subpixel, outlined stroke. Clip before submitting
// vertices so a segment through the viewport is visible even with both ends outside.
final class Stroke {
    static final ThreadLocal<Stroke> BUFFER=ThreadLocal.withInitial(Stroke::new);
    float[] data=new float[512];
    int n;
    float left,top,right,bottom;
    static Stroke begin(int x,int y,int w,int h){
        var s=BUFFER.get();s.n=0;
        s.left=x;s.top=y;s.right=x+w;s.bottom=y+h;return s;
    }
    void camera(Vector4f p,Vector4f q,int width,int height){
        float a=p.x,b=p.y,w=p.w,c=q.x,d=q.y,v=q.w;
        final float near=.08f;
        if(w<near&&v<near)return;
        if(w<near){
            float f=(near-w)/(v-w);a+=(c-a)*f;b+=(d-b)*f;w=near;
        }else if(v<near){
            float f=(near-v)/(w-v);c+=(a-c)*f;d+=(b-d)*f;v=near;
        }
        line((1+a/w)*width*.5f,(1-b/w)*height*.5f,(1+c/v)*width*.5f,(1-d/v)*height*.5f);
    }
    void line(float x,float y,float u,float v){
        if(!Float.isFinite(x+y+u+v))return;
        float dx=u-x,dy=v-y,lo=0,hi=1;
        if(dx==0){if(x<left||x>right)return;}
        else{
            float f=(left-x)/dx,g=(right-x)/dx;
            lo=Math.max(lo,Math.min(f,g));hi=Math.min(hi,Math.max(f,g));
        }
        if(dy==0){if(y<top||y>bottom)return;}
        else{
            float f=(top-y)/dy,g=(bottom-y)/dy;
            lo=Math.max(lo,Math.min(f,g));hi=Math.min(hi,Math.max(f,g));
        }
        if(hi<=lo)return;
        if(hi<1){u=x+dx*hi;v=y+dy*hi;}
        if(lo>0){x+=dx*lo;y+=dy*lo;}
        if(Math.abs(x-u)+Math.abs(y-v)<.002f)return;
        if(n>=4&&Math.abs(data[n-2]-x)+Math.abs(data[n-1]-y)<.01f){
            float ax=x-data[n-4],ay=y-data[n-3];
            if(ax*dx+ay*dy>0&&Math.abs(ax*dy-ay*dx)<.0002f){
                data[n-2]=u;data[n-1]=v;return;
            }
        }
        if(n+4>data.length)data=Arrays.copyOf(data,data.length*2);
        data[n++]=x;data[n++]=y;data[n++]=u;data[n++]=v;
    }
    private final Matrix3x2f quad=new Matrix3x2f();
    // line() rejects zero length segments. Extend each end by half the width
    // so the 64 by 8 rectangle overlaps its neighbours at turns.
    void transform(Matrix3x2f pose,int i,float width){
        float x=data[i],y=data[i+1],dx=data[i+2]-x,dy=data[i+3]-y;
        float scale=width*.5f/(float)Math.sqrt(dx*dx+dy*dy);
        float px=dx*scale,py=dy*scale;
        pose.mul(quad.set((dx+2*px)/64,(dy+2*py)/64,-py/4,px/4,x-px,y-py));
    }
    void draw(GuiGraphicsExtractor g,float size,int color){
        if(n==0)return;
        var m=g.pose();
        boolean violet=Obsidian.active()&&color==Theme.OBSIDIAN.localRoute();
        for(int pass=0;pass<2;pass++){
            float width=pass==0?size+1.65f:size;
            if(violet)width=pass==0?size+1.9f:size*.7f;
            int tint=pass==0?(violet?0xff8420b9:0xff102032):color;
            for(int i=0;i<n;i+=4){
                m.pushMatrix();
                transform(m,i,width);
                g.fill(0,-4,64,4,tint);
                m.popMatrix();
            }
        }
    }
}
