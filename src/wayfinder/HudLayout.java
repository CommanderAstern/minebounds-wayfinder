package wayfinder;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import static wayfinder.Menu.*;
import static wayfinder.MiningStats.*;

final class HudLayout {
    final PanelPosition stats,quests,alerts;
    final Wayfinder wf;
    HudLayout(Wayfinder wf){
        this.wf=wf;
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
        g.fill(x,y,x+177,y+79,0xe80d1924);
        g.fill(x,y,x+2,y+79,MINT);
        g.text(f,"P"+(s.prestige<0?"?":s.prestige)+"  /  Rank "+s.rank,x+7,y+5,MINT);
        long time=now();
        if(time>=redraw){
            redraw=time+500;
            target=s.prestige==40?"Max":s.prestige<0?"Stats":"P"+(s.prestige+1)+"   "+s.eta();
            balance=s.xp<0?"Waiting for XP":small(s.xp)+" / "+(s.prestige==40?"Max":fmt(goal(s.prestige)))+" XP";
            remaining="Next rank   "+small(s.next)+" XP";
            pace="XP/h   "+(s.rate()<0?s.hint(time):small(s.rate()));
            age=s.rate()<0?"":s.automatic?s.hint(time):duration(Math.max(0,time-s.sampled)/1000)+" ago";
            shards="Shards/h   "+(s.shards.hourly(time)<0?"--":"~"+small(s.shards.hourly(time)));
        }
        g.text(f,target,x+171-f.width(target),y+5,GOLD);
        double progress=goal(s.prestige)>0&&s.xp>=0?Math.min(1,s.xp/goal(s.prestige)):0;
        g.fill(x+7,y+18,x+171,y+21,RAISED);
        g.fill(x+7,y+18,x+7+(int)(164*progress),y+21,MINT);
        g.text(f,balance,x+7,y+25,TEXT);
        g.text(f,remaining,x+7,y+38,FAINT);
        g.text(f,pace,x+7,y+51,MINT);
        if(f.width(pace)+f.width(age)<=160)g.text(f,age,x+171-f.width(age),y+51,FAINT);
        g.text(f,shards,x+7,y+64,0xff8dd6ff);
    }

    static final class Editor extends Screen {
        private final HudLayout layout;
        private final Menu parent;
        private PanelPosition held;
        Editor(Menu parent){
            super(Component.literal("Arrange HUD"));
            this.parent=parent;layout=parent.wf.layout;
        }
        @Override public boolean isPauseScreen(){return false;}
        @Override public void onClose(){minecraft.gui.setScreen(parent);}
        private boolean visible(PanelPosition panel){
            return panel!=layout.stats||layout.wf.prefs.on("statsEnabled");
        }
        @Override public void extractRenderState(GuiGraphicsExtractor g){
            var wf=layout.wf;
            if(!wf.active||minecraft.player==null)return;
            g.fill(0,0,width,height,0x55050b14);
            int count=Math.max(1,wf.journal.hudCount());
            var box=UpgradeLayout.create(width,height,count,wf.prefs.num("questOffset",3,4),wf.second);
            layout.position(width,height,box,count,Math.min(196,width-8));
            g.centeredText(font,"Drag panels  /  Right-click to reset  /  Esc to finish",width/2,7,MINT);
            PanelPosition q=layout.quests,a=layout.alerts;
            g.fill(q.x,q.y,q.x+q.w,q.y+q.h-2,BG);
            g.text(font,"Mutation progress",q.x+6,q.y+6,TEXT);
            g.fill(q.x+6,q.y+22,q.x+q.w-6,q.y+24,RAISED);
            g.fill(q.x+6,q.y+22,q.x+q.w/2,q.y+24,MINT);
            g.fill(a.x,a.y,a.x+a.w,a.y+17,TEAL);
            g.text(font,"Market & quest alerts",a.x+6,a.y+4,MINT);
            layout.card(g,true);
            for(var panel:new PanelPosition[]{q,a,layout.stats})
                if(visible(panel)&&(panel==held||held==null&&panel.contains(g.mouseX(),g.mouseY())))
                    g.fill(panel.x,panel.y,panel.x+panel.w,panel.y+2,GOLD);
        }
        @Override public boolean mouseClicked(MouseButtonEvent e,boolean dbl){
            for(var p:new PanelPosition[]{layout.stats,layout.alerts,layout.quests})if(visible(p)&&p.contains(e.x(),e.y())){
                if(e.isRightMouse())p.reset(layout.wf.prefs);
                else if(e.isLeftMouse()){held=p;p.start(e.x(),e.y());}
                return true;
            }
            return false;
        }
        @Override public boolean mouseDragged(MouseButtonEvent e,double dx,double dy){
            if(held!=null)held.move(e.x(),e.y());
            return held!=null;
        }
        @Override public boolean mouseReleased(MouseButtonEvent e){
            if(held==null||!e.isLeftMouse())return false;
            held.drop(layout.wf.prefs,e.x(),e.y());held=null;return true;
        }
        @Override public void removed(){
            if(held!=null)held.dragging=false;
            held=null;super.removed();
        }
    }
}
