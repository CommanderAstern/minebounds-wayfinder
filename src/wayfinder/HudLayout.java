package wayfinder;
import static wayfinder.Theme.palette;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import static wayfinder.MiningStats.*;

final class HudLayout {
    final PanelPosition stats,quests,alerts,craft;
    int opacity;
    static int savedOpacity(Prefs prefs){
        try{return Math.clamp(Integer.parseInt(prefs.values.getProperty("hudOpacity","50")),0,100);}
        catch(NumberFormatException ex){return 50;}
    }
    static int sliderValue(double x,int left,int size){
        return Math.clamp(Math.round(100*(x-left)/Math.max(1,size)),0,100);
    }
    static int tint(int rgb,int percent){return (rgb&0xffffff)|((percent*255+50)/100<<24);}
    int back(int color){return tint(color,opacity);}
    final Wayfinder wf;
    HudLayout(Wayfinder wf){
        this.wf=wf;
        opacity=savedOpacity(wf.prefs);
        craft=new PanelPosition(wf.prefs,"craft");
        stats=new PanelPosition(wf.prefs,"stats");
        quests=new PanelPosition(wf.prefs,"quests");
        alerts=new PanelPosition(wf.prefs,"alerts");
    }
    void position(int w,int h,UpgradeLayout box,int count,int alertWidth){
        int size=box.rows()*36+(count>box.rows()?15:0);
        quests.layout(w,h,box.width(),Math.max(32,size),6,box.top());
        alerts.layout(w,h,alertWidth,17,quests.x,quests.y+size);
    }
    private long redraw;
    private String balance="",remaining="",pace="",age="",shards="",target="";
    void card(GuiGraphicsExtractor g,boolean preview){
        var s=wf.stats;
        if(!wf.prefs.on("statsEnabled")||!preview&&(!wf.prefs.on("statsHud")||s.prestige<0||now()-s.seen>5000))return;
        int w=g.guiWidth(),h=g.guiHeight();
        stats.layout(w,h,177,79,w-183,Math.min(h-154,112));
        int x=stats.x,y=stats.y;
        var f=net.minecraft.client.Minecraft.getInstance().font;
        g.fill(x,y,x+177,y+79,back(palette.bg));
        g.fill(x,y,x+2,y+79,palette.accent);
        g.text(f,"P"+(s.prestige<0?"?":s.prestige)+"  /  Rank "+s.rank,x+7,y+5,palette.accent);
        long time=now();
        if(time>=redraw){
            redraw=time+500;
            target=s.prestige==40?"Max":s.prestige<0?"Stats":"P"+(s.prestige+1)+"   "+s.eta();
            balance=s.xp<0?"Waiting for XP":small(s.xp)+" / "+(s.prestige==40?"Max":fmt(goal(s.prestige)))+" XP";
            remaining="Next rank   "+small(s.next)+" XP";
            pace="XP/h   "+(s.rate()<0?s.hint(time):small(s.rate()));
            age=s.rate()<0?"":s.automatic?s.hint(time):duration(Math.max(0,time-s.sampled)/1000)+" ago";
            shards="Shards/h   "+s.shards.pace(time);
        }
        g.text(f,target,x+171-f.width(target),y+5,palette.gold);
        double progress=goal(s.prestige)>0&&s.xp>=0?Math.min(1,s.xp/goal(s.prestige)):0;
        g.fill(x+7,y+18,x+171,y+21,palette.raised);
        g.fill(x+7,y+18,x+7+(int)(164*progress),y+21,palette.accent);
        g.text(f,balance,x+7,y+25,palette.text);
        g.text(f,remaining,x+7,y+38,palette.muted);
        g.text(f,pace,x+7,y+51,palette.accent);
        if(f.width(pace)+f.width(age)<=160)g.text(f,age,x+171-f.width(age),y+51,palette.muted);
        g.text(f,shards,x+7,y+64,0xff8dd6ff);
    }

    static final class Editor extends Screen {
        private final HudLayout layout;
        private final Menu parent;
        private PanelPosition held;
        private boolean sliding;
        private int track(){return Math.clamp(width-130,50,138);}
        private int left(){return (width-track()+48)/2;}
        private void update(double x){layout.opacity=sliderValue(x,left(),track());}
        private void save(){
            layout.wf.prefs.set("hudOpacity",layout.opacity);
            sliding=false;
        }
        Editor(Menu parent){
            super(Component.literal("Arrange HUD"));
            this.parent=parent;layout=parent.wf.layout;
        }
        @Override public boolean isPauseScreen(){return false;}
        @Override public void onClose(){minecraft.gui.setScreen(parent);}
        private boolean visible(PanelPosition panel){
            if(panel==layout.craft)return Codex.enabled(layout.wf.prefs);
            return panel!=layout.stats||layout.wf.prefs.on("statsEnabled");
        }
        @Override public void extractRenderState(GuiGraphicsExtractor g){
            var wf=layout.wf;
            if(!wf.active||minecraft.player==null)return;
            g.fill(width/2-144,3,width/2+144,18,palette.color(0xe60d1723,palette.bg));
            int count=Math.max(1,wf.journal.hudCount());
            var box=UpgradeLayout.create(width,height,count,wf.prefs.num("questOffset",3,4),wf.second);
            layout.position(width,height,box,count,Math.min(196,width-8));
            g.centeredText(font,"Drag panels  /  Right-click to reset  /  Esc to finish",width/2,7,palette.accent);
            PanelPosition q=layout.quests,a=layout.alerts;
            g.fill(q.x,q.y,q.x+q.w,q.y+q.h-2,layout.back(palette.bg));
            g.text(font,"Mutation progress",q.x+6,q.y+6,palette.text);
            g.fill(q.x+6,q.y+22,q.x+q.w-6,q.y+24,palette.raised);
            g.fill(q.x+6,q.y+22,q.x+q.w/2,q.y+24,palette.accent);
            g.fill(a.x,a.y,a.x+a.w,a.y+17,layout.back(palette.selected));
            g.text(font,"Market & quest alerts",a.x+6,a.y+4,palette.accent);
            layout.card(g,true);
            if(visible(layout.craft))wf.crafting().draw(g,wf,true);
            for(var panel:new PanelPosition[]{q,a,layout.stats,layout.craft})
                if(visible(panel)&&(panel==held||held==null&&panel.contains(g.mouseX(),g.mouseY())))
                    g.fill(panel.x,panel.y,panel.x+panel.w,panel.y+2,palette.gold);
            int l=left(),r=l+track(),y=height-18,thumb=l+Math.round(track()*layout.opacity/100f);
            g.fill(l-86,y-10,r+38,y+11,palette.color(0xf00d1723,palette.bg));
            g.text(font,"HUD opacity",l-79,y-4,palette.text);
            g.fill(l,y-2,r,y+2,palette.color(0xff465c6c,0x555555));
            g.fill(l,y-2,thumb,y+2,palette.accent);
            g.fill(thumb-2,y-5,thumb+3,y+5,sliding?palette.gold:palette.text);
            g.text(font,layout.opacity+"%",r+8,y-4,palette.accent);
        }
        @Override public boolean mouseClicked(MouseButtonEvent e,boolean dbl){
            if(Math.abs(e.y()-(height-18))<=10&&e.x()>=left()-86&&e.x()<=left()+track()+38){
                if(e.isRightMouse()){layout.opacity=50;save();}
                else if(e.isLeftMouse()&&e.x()>=left()-4&&e.x()<=left()+track()+4){sliding=true;update(e.x());}
                return true;
            }
            for(var p:new PanelPosition[]{layout.craft,layout.stats,layout.alerts,layout.quests})if(visible(p)&&p.contains(e.x(),e.y())){
                if(e.isRightMouse())p.reset(layout.wf.prefs);
                else if(e.isLeftMouse()){held=p;p.start(e.x(),e.y());}
                return true;
            }
            return false;
        }
        @Override public boolean mouseDragged(MouseButtonEvent e,double dx,double dy){
            if(sliding){update(e.x());return true;}
            if(held!=null)held.move(e.x(),e.y());
            return held!=null;
        }
        @Override public boolean mouseReleased(MouseButtonEvent e){
            if(sliding&&e.isLeftMouse()){update(e.x());save();return true;}
            if(held==null||!e.isLeftMouse())return false;
            held.drop(layout.wf.prefs,e.x(),e.y());held=null;return true;
        }
        @Override public void removed(){
            if(sliding)save();
            if(held!=null)held.dragging=false;
            held=null;super.removed();
        }
    }
}
