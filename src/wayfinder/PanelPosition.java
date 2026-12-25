package wayfinder;

/** Store the fraction of the available travel, so changes of GUI scale keep the handle reachable. */
final class PanelPosition {
    private final String key;
    private int rx=-1,ry=-1,spanX,spanY;
    private double grabX,grabY;
    int x,y,w,h;
    boolean dragging;
    PanelPosition(Prefs prefs,String name){
        key="panel."+name;
        String value=prefs.values.getProperty(key,"");
        if(value.matches("[0-9]{1,5},[0-9]{1,5}")){
            String[] parts=value.split(",");
            rx=Math.min(10000,Integer.parseInt(parts[0]));
            ry=Math.min(10000,Integer.parseInt(parts[1]));
        }
    }
    boolean custom(){return rx>=0;}
    void layout(int sw,int sh,int width,int height,int left,int top){
        w=width;h=height;
        spanX=Math.max(0,sw-width-6);spanY=Math.max(0,sh-height-6);
        if(!dragging){
            x=custom()?3+Math.round(spanX*rx/10000f):left;
            y=custom()?3+Math.round(spanY*ry/10000f):top;
        }
        x=Math.clamp(x,3,3+spanX);y=Math.clamp(y,3,3+spanY);
    }
    boolean contains(double a,double b){return a>=x&&b>=y&&a<x+w&&b<y+h;}
    void start(double a,double b){grabX=a-x;grabY=b-y;dragging=true;}
    void move(double a,double b){
        if(!dragging)return;
        x=Math.clamp(Math.round(a-grabX),3,3+spanX);
        y=Math.clamp(Math.round(b-grabY),3,3+spanY);
    }
    void drop(Prefs prefs,double a,double b){
        if(!dragging)return;
        move(a,b);dragging=false;
        rx=Math.round(10000f*(x-3)/Math.max(1,spanX));
        ry=Math.round(10000f*(y-3)/Math.max(1,spanY));
        prefs.set(key,rx+","+ry);
    }
    void reset(Prefs prefs){
        dragging=false;rx=ry=-1;
        prefs.set(key,null);
    }
}
