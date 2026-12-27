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
    private StatsRows rows;
    record StatsRows(String title,String target,String balance,String remaining,String pace,String age,
                     String shards,String gems,String gain,String gemRate,String gemAge,boolean capped){}
    static StatsRows statsRows(MiningStats s,long time){
        boolean full=s.ready()||s.prestige==40;
        String title=s.prestige<0?"Mining":"P"+s.prestige+(full||s.rank.equals("?")?"":"  /  Rank "+s.rank);
        String shards="Shards/h   "+s.shards.pace(time);
        String gems="Gems   "+s.lastBalance();
        String gain=s.bal.balance<0?"":"+"+small(s.bal.gains);
        String gemRate="Gems/h   "+s.gemPace(time);
        String gemAge=s.bal.balance<0?"HUD":duration(Math.max(0,time-s.bal.last)/1000)+" ago";
        if(full){
            String costLine=s.prestige==40?"Final prestige":s.prestige<0?"XP goal reached":
                "P"+(s.prestige+1)+" cost   "+fmt(cost(s.prestige))+" gems";
            String needed=s.prestige<0||s.prestige==40||s.bal.balance<0?"XP/h   Paused":
                "Gems needed   "+fmt(Math.max(0,cost(s.prestige)-s.bal.balance));
            return new StatsRows(title,s.prestige==40?"Max prestige":READY,
                s.xp<0?"Waiting for XP":fmt(s.xp)+" XP",costLine,needed,"",shards,gems,gain,gemRate,gemAge,true);
        }
        double rate=s.rate();
        return new StatsRows(title,s.prestige<0?"Stats":"P"+(s.prestige+1)+"   "+s.eta(),
            s.xp<0?"Waiting for XP":small(s.xp)+(s.prestige<0?"":" / "+fmt(goal(s.prestige)))+" XP",
            "Next rank   "+small(s.next)+" XP","XP/h   "+(rate<0?s.hint(time):small(rate)),
            rate<0?"":s.automatic?s.hint(time):duration(Math.max(0,time-s.sampled)/1000)+" ago",
            shards,gems,gain,gemRate,gemAge,false);
    }
    void card(GuiGraphicsExtractor g,boolean preview){
        var s=wf.stats;
        long time=now();
        if(!wf.prefs.on("statsEnabled")||!preview&&(!wf.prefs.on("statsHud")||!s.visible(time)))return;
        int w=g.guiWidth(),h=g.guiHeight();
        stats.layout(w,h,177,87,w-183,Math.min(h-154,112));
        int x=stats.x,y=stats.y;
        var f=net.minecraft.client.Minecraft.getInstance().font;
        Obsidian.hud(g,x,y,177,87,back(palette.bg),palette.accent);
        if(rows==null||time>=redraw||rows.capped!=(s.ready()||s.prestige==40)){
            rows=statsRows(s,time);redraw=time+500;
        }
        int space=Math.max(0,160-f.width(rows.target));
        String title=f.width(rows.title)<=space?rows.title:f.plainSubstrByWidth(rows.title,space);
        g.text(f,title,x+7,y+5,palette.accent);
        g.text(f,rows.target,x+171-f.width(rows.target),y+5,palette.gold);
        double progress=s.progress();
        g.fill(x+7,y+16,x+171,y+18,palette.raised);
        g.fill(x+7,y+16,x+7+(int)(164*progress),y+18,palette.accent);
        g.text(f,rows.balance,x+7,y+21,palette.text);
        g.text(f,rows.remaining,x+7,y+32,palette.muted);
        g.text(f,rows.pace,x+7,y+43,palette.accent);
        if(f.width(rows.pace)+f.width(rows.age)<=160)g.text(f,rows.age,x+171-f.width(rows.age),y+43,palette.muted);
        g.text(f,rows.shards,x+7,y+54,0xff8dd6ff);
        g.text(f,rows.gems,x+7,y+65,palette.gold);
        if(f.width(rows.gems)+f.width(rows.gain)<=160)g.text(f,rows.gain,x+171-f.width(rows.gain),y+65,palette.gold);
        g.text(f,rows.gemRate,x+7,y+76,palette.gold);
        if(f.width(rows.gemRate)+f.width(rows.gemAge)<=160)g.text(f,rows.gemAge,x+171-f.width(rows.gemAge),y+76,palette.muted);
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
            if(visible(layout.craft))wf.drawCrafting(g,true);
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
