import java.awt.*;
import java.awt.image.*;
import java.io.File;
import javax.imageio.ImageIO;
public class Glyphs {
    static final int INK=0xff0b1825,GOLD=0xffffbf58,WHITE=0xfffff3c5,MINT=0xff67ffda;
    static final BufferedImage sprites=new BufferedImage(256,128,BufferedImage.TYPE_INT_ARGB);
    static Graphics2D g;
    static void cell(int n){
        if(g!=null)g.dispose();
        g=sprites.createGraphics();g.translate((n%8)*32,(n/8)*32);g.clipRect(0,0,32,32);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
    }
    static void tint(int c){g.setColor(new Color(c,true));}
    static void ring(int c,int r){tint(c);g.fillOval(16-r,16-r,2*r,2*r);}
    static void shape(int c,int... xy){
        var p=new Polygon();for(int i=0;i<xy.length;i+=2)p.addPoint(xy[i],xy[i+1]);
        tint(c);g.fillPolygon(p);
    }
    static void pin(int id,int hue,int glow,int dark){
        cell(id);
        tint(0x90041620);g.fillOval(6,23,20,7);tint(glow);g.fillOval(10,24,12,4);
        tint(INK);g.fillOval(12,25,8,2);
        shape(INK,16,0,27,10,27,14,16,28,5,14,5,10);
        shape(hue,16,2,26,12,16,25,6,12);
        shape(dark,6,12,16,15,26,12,16,25);
        shape(glow,16,2,16,15,6,12);
        shape(INK,16,6,22,12,16,19,10,12);
        shape(glow,16,9,19,12,16,15,13,12);
    }
    public static void main(String[] args)throws Exception{
        for(int j=0;j<16;j++){
            cell(j);ring(0x4423eab7,16);ring(0x88162633,12);
            g.rotate(j*Math.PI/8,16,16);
            shape(INK,16,0,29,29,16,24,3,29);
            shape(0xffefffff,16,3,26,26,16,21,6,26);
            shape(MINT,16,6,16,20,8,24);
            shape(0xff14c89e,16,6,24,24,16,20);
        }
        pin(16,GOLD,WHITE,0xffdd7729);pin(17,MINT,0xffdcfff1,0xff17bfa1);pin(18,0xffabb8c9,0xffedf3fe,0xff72869c);
        for(int n=0;n<2;n++){
            cell(19+n);ring(0xdd0b1724,16);ring(0xffb39057,15);ring(0xff142534,14);
            for(int i=0;i<16;i++){
                tint(i%4==0?0xffefcd85:0xff587381);g.fillRect(15,3,2,i%4==0?3:1);g.rotate(Math.PI/8,16,16);
            }
            if(n==0)g.rotate(Math.atan2(.6,.48),16,16);
            shape(0xff79e6ca,16,28,12,15,20,15);shape(0xff2d948c,16,28,16,15,20,15);
            shape(GOLD,16,3,11,17,21,17);shape(WHITE,16,3,11,17,16,16);
            ring(INK,3);ring(WHITE,1);
        }
        int[] hues={GOLD,0xffd8a3ff,0xffa8ecff,MINT,0xffff9283};
        for(int i=0;i<hues.length;i++){
            cell(21+i);ring(0x99091526,16);ring(INK,13);ring(hues[i],9);ring(WHITE,4);
        }
        cell(26);ring(0xee102233,16);ring(GOLD,14);ring(INK,11);
        tint(GOLD);g.fillRoundRect(8,8,16,14,6,6);g.fillRect(11,18,10,7);
        tint(INK);g.fillRect(10,13,5,5);g.fillRect(17,13,5,5);g.fillRect(15,19,2,3);
        cell(27);ring(INK,15);ring(MINT,11);ring(INK,6);
        cell(28);ring(INK,15);ring(0xffa2e4ff,11);shape(INK,16,7,25,20,16,17,7,20);
        cell(29);ring(INK,15);ring(0xfff3d39a,11);
        shape(INK,5,21,14,11,17,16,20,13,27,21);
        cell(30);ring(INK,15);ring(0xffe7baff,11);
        tint(INK);g.fillOval(9,14,14,9);g.fillOval(8,10,4,5);g.fillOval(14,8,4,5);g.fillOval(20,10,4,5);
        g.dispose();ImageIO.write(sprites,"png",new File("res/assets/mb_wayfinder/textures/symbols.png"));
    }
}
