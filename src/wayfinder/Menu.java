package wayfinder;

import java.util.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import wayfinder.Atlas.*;

final class Menu extends Screen {
    static final int BG=0xff0d1723,PANEL=0xff152432,RAISED=0xff213747,OVER=0xff305261,
        MINT=0xff71f1c5,GOLD=0xffffc57b,TEXT=0xffedfafb,FAINT=0xffa3b9c8,TEAL=0xff16473f;
    static final String[] TABS={"Skulls","Leads","Mines","Places","Alerts","Settings"};
    final Wayfinder wf;
    final Prefs prefs;
    final List<Hit> buttons=new ArrayList<>();
    record Hit(int x,int y,int w,int h,Runnable fn){
        boolean at(double u,double v){return u>=x&&u<x+w&&v>=y&&v<y+h;}
    }
    int tab,x,y,w,h,body,bottom,rail,offset,rows,row;
    double zoom,cx,cz;
    Chart chart;
    boolean drag,moved;
    String query="";
    List<Place> list=List.of();
    Place selected;
    Menu(Wayfinder wf,int tab){
        super(Component.literal("Wayfinder • MineBounds"));
        this.wf=wf;prefs=wf.prefs;this.tab=tab;
        if(tab==0&&wf.dest!=null){
            tab=switch(wf.dest.layer()){case "skull"->0;case "lead"->1;case "mines","special"->2;default->3;};
            this.tab=tab;selected=wf.dest;
        }
    }
    @Override public boolean isPauseScreen(){return false;}
    @Override protected void init(){
        w=Math.min(730,width-12);h=Math.min(425,height-8);x=(width-w)/2;y=(height-h)/2;
        body=y+43;bottom=y+h-5;rail=Math.clamp((int)(w*.39),114,237);
        row=h>=248?25:17;rows=Math.max(1,(bottom-body-39)/row);
        if(tab<4){
            EditBox field=new EditBox(font,x+11,body+5,rail-12,12,Component.literal("Filter locations"));
            field.setBordered(false);field.setHint(Component.literal(tab==2?"Mine or block…":"Search…"));
            field.setMaxLength(64);field.setTextColor(TEXT);field.setValue(query);
            field.setResponder(s->{query=s;offset=0;selected=null;filter();});
            addRenderableWidget(field);filter();
        }
    }
    void filter(){
        String q=Atlas.norm(query);boolean letter=tab==2&&q.length()==1&&Character.isLetter(q.charAt(0));
        Point here=Wayfinder.here(minecraft);
        var items=new ArrayList<Place>();
        for(Place p:wf.atlas.all.values()){
            boolean show=switch(p.layer()){
                case "skull"->tab==0;case "lead"->tab==1;case "mines","special"->tab==2;default->tab==3;};
            if(!show)continue;
            if(letter&&!p.type().equalsIgnoreCase("Mine "+q))continue;
            if(!q.isEmpty()&&!Atlas.norm(p.label()+p.type()+p.role()+p.layer()+String.join(" ",p.blocks())).contains(q)&&
                !(p.layer().equals("mines")&&p.type().substring(5).equalsIgnoreCase(q)))continue;
            items.add(p);
        }
        if(tab==0||tab==3)items.sort(Comparator.comparing((Place p)->wf.hidden(p)).thenComparingDouble(p->here.dist(p.p())));
        if(tab==2)items.sort(Comparator.comparing((Place p)->p.layer().equals("special")).thenComparing(Place::label));
        list=items;
        if(!items.contains(selected))selected=items.isEmpty()?null:items.getFirst();
        offset=Math.clamp(items.indexOf(selected),0,Math.max(0,items.size()-rows));
        fit();
    }
    void fit(){
        var p=Wayfinder.here(minecraft);
        if(selected==null){cx=p.x();cz=p.z();zoom=.5;return;}
        Point q=selected.p();cx=(p.x()+q.x())*.5;cz=(p.z()+q.z())*.5;
        zoom=Math.clamp(Math.min((w-rail-48)/(Math.abs(p.x()-q.x())+42),(bottom-body-66)/(Math.abs(p.z()-q.z())+42)),.025,3);
    }
    void select(Place p){selected=p;fit();}
    void tab(int n){tab=n;selected=null;offset=0;query="";chart=null;rebuildWidgets();}
    void text(GuiGraphicsExtractor g,String s,int a,int b,int color,int limit){
        g.text(font,font.plainSubstrByWidth(s,Math.max(1,limit)),a,b,color);
    }
    void button(GuiGraphicsExtractor g,int a,int b,int wide,int high,String title,int bg,int fg,Runnable fn){
        Hit hit=new Hit(a,b,wide,high,fn);buttons.add(hit);
        boolean over=hit.at(g.mouseX(),g.mouseY());
        g.fill(a,b,a+wide,b+high,over?(bg==MINT?0xffb6ffdc:OVER):bg);
        String s=font.plainSubstrByWidth(title,wide-4);
        g.text(font,s,a+(wide-font.width(s))/2,b+(high-8)/2,fg,false);
    }
    void switcher(GuiGraphicsExtractor g,int a,int b,int width,int height,String title,String key){
        boolean on=prefs.on(key);
        var hit=new Hit(a,b,width,height,()->{prefs.toggle(key);wf.refresh(System.currentTimeMillis()/1000);if(!prefs.on(key))wf.until=0;});
        buttons.add(hit);
        g.fill(a,b,a+width,b+height,hit.at(g.mouseX(),g.mouseY())?OVER:PANEL);
        int mid=b+height/2;
        text(g,title,a+6,mid-4,on?TEXT:FAINT,width-36);
        g.fill(a+width-25,mid-4,a+width-6,mid+4,on?TEAL:RAISED);
        int k=a+width-(on?14:24);
        g.fill(k,mid-3,k+7,mid+3,on?MINT:FAINT);
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g){
        buttons.clear();chart=null;
        if(minecraft.player==null||!wf.active)return;
        g.fill(0,0,width,height,0x8a030912);
        g.fill(x-1,y-1,x+w+1,y+h+1,0xff345160);g.fill(x,y,x+w,y+h,BG);
        g.fill(x,y,x+w,y+1,MINT);
        for(int i=-5;i<=5;i++){
            int r=5-Math.abs(i);
            g.fill(x+12-r,y+12+i,x+13+r,y+13+i,i<0?MINT:0xff369989);
        }
        g.fill(x+11,y+11,x+14,y+14,BG);
        text(g,"WAYFINDER",x+23,y+8,TEXT,70);
        long count=wf.skulls.stream().filter(wf::hidden).count();
        int center=x+w/2;
        text(g,count+" / 30 skulls",center-36,y+6,GOLD,80);
        g.fill(center-36,y+17,center+29,y+19,RAISED);g.fill(center-36,y+17,center-36+(int)(65*count/30),y+19,GOLD);
        if(wf.dest!=null)button(g,x+w-87,y+4,61,15,"Stop route",RAISED,GOLD,wf::stop);
        button(g,x+w-22,y+4,17,15,"X",PANEL,TEXT,this::onClose);
        for(int i=0;i<6;i++){
            int id=i,a=x+5+(w-8)*i/6,b=x+5+(w-8)*(i+1)/6;
            button(g,a,y+23,b-a-2,16,TABS[i],i==tab?TEAL:PANEL,i==tab?MINT:FAINT,()->tab(id));
            if(i==tab)g.fill(a,y+38,b-2,y+39,MINT);
        }
        if(tab==4)alerts(g);else if(tab==5)settings(g);else atlas(g);
        super.extractRenderState(g);
    }
    void atlas(GuiGraphicsExtractor g){
        int a=x+5,b=body;
        g.fill(a,b,a+rail,b+17,PANEL);g.fill(a,b+16,a+rail,b+17,OVER);
        b+=20;Point me=Wayfinder.here(minecraft);
        if(list.isEmpty())text(g,"No matches",a+5,b+4,FAINT,rail-8);
        for(int i=offset;i<list.size()&&i<offset+rows;i++,b+=row){
            Place p=list.get(i);
            boolean found=wf.hidden(p);
            Hit hit=new Hit(a,b,rail,row-1,()->select(p));buttons.add(hit);
            g.fill(a,b,a+rail,b+row-1,p==selected?TEAL:hit.at(g.mouseX(),g.mouseY())?OVER:PANEL);
            if(p==selected)g.fill(a,b,a+2,b+row-1,MINT);
            String label=tab==2&&rail<155&&p.layer().equals("mines")?p.type().substring(5)+"  "+p.name():p.label(),dist=found?"Found":Math.round(me.dist(p.p()))+"m";
            if(tab==0)label="Skull "+p.name();
            if(tab==1)label=p.name()+"  "+(p.type().equals("Unverified")?"?":"OK");
            int tw=font.width(dist);
            text(g,label,a+5,b+4,found?FAINT:TEXT,rail-15-tw);
            text(g,dist,a+rail-5-tw,b+4,p==selected?MINT:FAINT,tw);
            if(row>=25)text(g,tab==0?"Fossil Dragon":tab==1?p.type():tab==2&&!p.blocks().isEmpty()?p.blocks().getFirst():p.type()+"  "+p.role(),a+5,b+14,FAINT,rail-10);
        }
        int page=bottom-16;
        button(g,a,page,19,16,"<",RAISED,TEXT,()->scroll(-rows));
        button(g,a+rail-19,page,19,16,">",RAISED,TEXT,()->scroll(rows));
        if(tab==0)button(g,a+21,page,rail-42,16,"Nearest",PANEL,GOLD,()->{wf.nearest();onClose();});
        else g.centeredText(font,list.isEmpty()?"0":(offset+1)+" / "+list.size(),a+rail/2,page+4,FAINT);
        int l=x+rail+10,wide=w-rail-15,high=bottom-body-42;
        chart=Chart.draw(g,wf,l,body,wide,high,cx,cz,zoom,selected,list,false);
        button(g,l+3,body+3,15,15,"+",BG,MINT,()->zoom(1.5));
        button(g,l+3,body+20,15,15,"-",BG,MINT,()->zoom(1/1.5));
        button(g,l+wide-33,body+3,30,15,"Fit",BG,TEXT,this::fit);
        if(high>102){
            g.fill(l,body+high-15,l+wide,body+high,0xca091924);
            text(g,"North up   /   Scroll to zoom   /   Drag to pan",l+5,body+high-11,TEXT,wide-9);
        }
        if(selected==null)return;
        Place p=selected;
        boolean done=wf.hidden(p);
        String coords=p.p().coords();
        if(tab==0||tab==1)coords=(int)Math.floor(p.p().x())+"  "+(int)p.p().y()+"  "+(int)Math.floor(p.p().z());
        int tw=font.width(coords);
        text(g,p.label(),l+1,bottom-39,TEXT,wide-tw-9);
        text(g,coords,l+wide-tw-1,bottom-39,MINT,tw);
        String sub=switch(tab){
            case 0 -> "Fossil Dragon  •  Wardenfall";
            case 1 -> p.type()+"  •  "+p.role();
            case 2 -> p.blocks().isEmpty()?p.type():String.join(", ",p.blocks());
            default -> p.type()+"  "+p.role();
        };
        text(g,sub,l+1,bottom-29,tab==1?GOLD:FAINT,wide-2);
        int split=wide/2;
        if(tab<2)button(g,l,bottom-17,split-2,17,done?"Restore":"Mark found",RAISED,GOLD,()->{wf.mark(p);filter();});
        else button(g,l,bottom-17,split-2,17,"Via flight",RAISED,TEXT,()->{wf.via(p);onClose();});
        if(!done)button(g,l+split,bottom-17,wide-split,17,"Navigate",MINT,BG,()->{wf.start(p);onClose();});
    }
    void alerts(GuiGraphicsExtractor g){
        int a=x+5,half=(w-12)/2,r=Math.min(34,(bottom-body-14)/7);
        switcher(g,a,body,half,r-1,"Top timers","timers");
        switcher(g,a+half+2,body,half,r-1,"Opening alerts","warnings");
        int b=body+r;
        for(var m:prefs.mines){
            if(b+r>bottom-11)break;
            var reading=m.read(System.currentTimeMillis()/1000);
            switcher(g,a,b,w-10,r-1,m.name(),m.key());
            text(g,reading.text(),a+half,b+(r-9)/2,reading.open()?MINT:GOLD,half-82);
            button(g,x+w-87,b+1,49,r-3,"Go",TEAL,MINT,()->{wf.command("mine",m.name());onClose();});
            b+=r;
        }
        text(g,"~ Wiki estimates   •   Open counts down to closing",a+2,bottom-10,FAINT,w-14);
    }
    void settings(GuiGraphicsExtractor g){
        int a=x+5,half=(w-12)/2,r=Math.min(38,(bottom-body-15)/5);
        String[] names={"3D markers","Minimap","Nearby skulls","Hide on use","Auto next skull","Learn terrain","Map coverage","Top timers"};
        String[] keys={"markers","mini","nearby","click","advance","learn","coverage","timers"};
        for(int i=0;i<8;i++)switcher(g,a+i%2*(half+2),body+r*(i/2),half,r-2,names[i],keys[i]);
        int lead=prefs.num("minutes",5,30),cap=prefs.num("rows",2,6);
        button(g,a,body+r*4,half,r-2,"Warn "+lead+" min early",TEAL,MINT,()->prefs.set("minutes",switch(lead){case 1->5;case 5->10;case 10->15;case 15->30;default->1;}));
        button(g,a+half+2,body+r*4,half,r-2,"Timer rows  "+cap,TEAL,MINT,()->prefs.set("rows",cap%6+1));
        String note=prefs.issue+wf.survey.error;
        text(g,note.isEmpty()?wf.survey.tiles.size()+" local chunks  •  Marks stay on this device":note,a+2,bottom-10,note.isEmpty()?FAINT:GOLD,w-14);
    }
    void zoom(double z){zoom=Math.clamp(zoom*z,.02,9);}
    void scroll(int n){offset=Math.clamp(offset+n,0,Math.max(0,list.size()-rows));}
    @Override public boolean mouseScrolled(double u,double v,double dx,double dy){
        if(chart!=null&&chart.inside(u,v)){
            double prev=zoom;zoom(Math.pow(1.25,dy));
            cx+=(u-chart.left()-chart.w()/2)*(1/prev-1/zoom);cz+=(v-chart.top()-chart.h()/2)*(1/prev-1/zoom);
        }else scroll(dy>0?-2:2);
        return true;
    }
    @Override public boolean mouseClicked(MouseButtonEvent e,boolean dbl){
        if(e.button()!=0)return super.mouseClicked(e,dbl);
        drag=false;
        for(int i=buttons.size()-1;i>=0;i--){
            Hit hit=buttons.get(i);
            if(hit.at(e.x(),e.y())){setFocused(null);hit.fn.run();return true;}
        }
        if(chart!=null&&chart.inside(e.x(),e.y())){setFocused(null);drag=true;moved=false;return true;}
        return super.mouseClicked(e,dbl);
    }
    @Override public boolean mouseDragged(MouseButtonEvent e,double dx,double dy){
        if(!drag)return super.mouseDragged(e,dx,dy);
        cx-=dx/zoom;cz-=dy/zoom;moved=true;return true;
    }
    @Override public boolean mouseReleased(MouseButtonEvent e){
        if(!drag)return super.mouseReleased(e);
        drag=false;
        if(!moved&&chart!=null){
            var p=chart.hit(e.x(),e.y(),list,wf);
            if(p!=null){selected=p;offset=Math.clamp(list.indexOf(p),0,Math.max(0,list.size()-rows));}
        }
        return true;
    }
}
