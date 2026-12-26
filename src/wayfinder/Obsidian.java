package wayfinder;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import static wayfinder.Theme.palette;

/** Small scalable pixel bevels. The center is painted once so translucent HUDs keep their opacity. */
final class Obsidian {
    private Obsidian(){}
    static boolean active(){return palette==Theme.OBSIDIAN;}
    static boolean wide(int w,int h){return active()&&w>=480&&h>=256;}
    static final int RAIL_LEFT=7, RAIL_SIZE=25, RAIL_STEP=28;
    static int railTop(int h){return (h-4*RAIL_STEP-RAIL_SIZE)/2;}
    static int panelLeft(){return RAIL_LEFT+RAIL_SIZE+9;}
    static int dockWidth(int screenWidth){return Math.min(500,screenWidth-96);}
    // Dock coordinates are relative to its left edge. Title, distance, and controls
    // have non-overlapping gutters even for four-digit distances and long names.
    record Dock(int width,boolean hasSecondary){
        int primary(){return width-96;}
        int actions(){return primary()-(hasSecondary?64:0);}
        int textLeft(){return 48;}
        int textRight(){return actions()-12;}
        int titleLimit(int distanceWidth){return textRight()-textLeft()-distanceWidth-14;}
        int distanceX(int titleWidth){return textLeft()+titleWidth+14;}
    }
    static int alpha(int rgb,int a){return (rgb&0xffffff)|(a<<24);}
    private static int shade(int c,int n){
        return c&0xff000000|Math.clamp(((c>>16)&255)+n,0,255)<<16|
            Math.clamp(((c>>8)&255)+n,0,255)<<8|Math.clamp((c&255)+n,0,255);
    }
    static void panel(GuiGraphicsExtractor g,int x,int y,int w,int h,int face,int edge){
        if(w<8||h<8||!active()){g.fill(x,y,x+w,y+h,face);return;}
        int a=face>>>24;
        if(a==0)return;
        int r=x+w,b=y+h,d=w>45&&h>23?4:2;
        int top=shade(face,face==palette.primary?28:7),bottom=shade(face,-6);
        int rim=alpha(edge,Math.min(255,a*3/2)),light=shade(rim,25);
        g.fillGradient(x+1,y+d,r-1,b-d,top,bottom);
        g.fill(x+d,y,r-d,y+1,light);
        g.fill(x+d,b-1,r-d,b,rim);
        g.fill(x,y+d,x+1,b-d,rim);
        g.fill(r-1,y+d,r,b-d,rim);
        for(int i=1;i<d;i++){
            int l=x+d-i,e=r-d+i;
            g.fill(l,y+i,e,y+i+1,i==1?shade(top,10):top);
            g.fill(l,b-i-1,e,b-i,bottom);
            g.fill(l-1,y+i,l,y+i+1,light);
            g.fill(e,y+i,e+1,y+i+1,rim);
            g.fill(l-1,b-i-1,l,b-i,rim);
            g.fill(e,b-i-1,e+1,b-i,rim);
        }
    }
    static void frame(GuiGraphicsExtractor g,int x,int y,int w,int h,int face){
        if(active()){
            if((face>>>24)==255)panel(g,x-1,y-1,w+2,h+3,0xff090711,0xff070610);
            panel(g,x,y,w,h,face,0xff726684);
        }else g.fill(x,y,x+w,y+h,face);
    }
    static void button(GuiGraphicsExtractor g,int x,int y,int w,int h,int face,boolean hot){
        int bg=hot?(face==palette.primary?palette.primaryHover:palette.hover):face;
        boolean on=face==palette.selected||face==palette.primary;
        if(active()&&hot&&on)bg=shade(face,16);
        panel(g,x,y,w,h,bg,hot?0xfff0d6ff:on?0xffcb74fa:0xff534b64);
        if(active()&&face==palette.primary&&h>10&&w>10)g.fill(x+3,y+h-2,x+w-3,y+h-1,0xff66149d);
    }
    static void row(GuiGraphicsExtractor g,int x,int y,int w,int h,boolean selected,boolean hot){
        int c=selected?palette.selected:hot?palette.hover:palette.panel;
        if(active())button(g,x,y,w,h,c,hot);
        else{
            g.fill(x,y,x+w,y+h,c);
            if(selected)g.fill(x,y,x+2,y+h,palette.accent);
        }
    }
    static void hud(GuiGraphicsExtractor g,int x,int y,int w,int h,int face,int stripe){
        if(active())panel(g,x,y,w,h,face,0xff827493);
        else{
            g.fill(x,y,x+w,y+h,face);
            if(stripe!=0)g.fill(x,y,x+2,y+h,stripe);
        }
    }
    static void socket(GuiGraphicsExtractor g,int x,int y,boolean used,boolean locked){
        int bright=locked?palette.gold:palette.accent;
        int c=used?(locked?0xffbf7028:0xffa239ee):0xff211a2d;
        int edge=used?bright:0xff625874;
        g.fill(x,y+2,x+8,y+8,edge);
        g.fill(x+2,y+1,x+6,y+9,edge);
        g.fill(x+1,y+2,x+7,y+8,c);
        if(used){
            g.fill(x+1,y+2,x+4,y+5,bright);
            g.fill(x+3,y+1,x+5,y+3,palette.text);
            g.fill(x+4,y+5,x+7,y+8,shade(c,-30));
        }else if(locked)g.fill(x+2,y+4,x+6,y+5,palette.muted);
    }
    private static final class Icons {
        static final net.minecraft.world.item.ItemStack mine=net.minecraft.world.item.Items.IRON_PICKAXE.getDefaultInstance(),
            flight=net.minecraft.world.item.Items.FEATHER.getDefaultInstance();
    }
    static void mapIcon(GuiGraphicsExtractor g,int glyph,int x,int y){
        g.item(glyph==29?Icons.mine:Icons.flight,x-8,y-8);
    }
    private static final int[] GEAR={0x038,0x1bb,0x1ff,0x0e6,0x1c7,0x0e6,0x1ff,0x1bb,0x038};
    static void gear(GuiGraphicsExtractor g,int x,int y){
        for(int i=0;i<9;i++)for(int j=0;j<9;j++)
            if((GEAR[i]&(1<<j))!=0)g.fill(x+j,y+i,x+j+1,y+i+1,i<4?palette.text:palette.muted);
    }
}
