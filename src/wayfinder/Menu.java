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
    static final String[] TABS={"Skulls","Leads","Mines","Places","Alerts","Settings","Routes"};
    static final int[] ORDER={0,1,2,6,3,4,5};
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
    Place from;
    boolean pickFrom,mobs,fly,sync;
    Routes.Preview preview;
    long due;
    int top(){return body+(tab==6?20:0);}
    void routePage(boolean choosing,boolean mob){
        pickFrom=choosing;mobs=mob;tab(6);
    }
    void setFrom(Place mine){from=mine;routePage(false,mobs);}
    void routeFilter(){
        Point base=from==null?Wayfinder.here(minecraft):from.p();
        list=wf.routes.choices(!pickFrom&&mobs,query,pickFrom?null:from,base);
        if(!list.contains(selected))selected=list.isEmpty()?null:list.getFirst();
        offset=Math.clamp(list.indexOf(selected),0,Math.max(0,list.size()-rows));
        plan();
    }
    void plan(){
        wf.cancelPreview();due=0;preview=null;
        if(selected!=null){
            Point origin=from==null?Wayfinder.here(minecraft):from.p();
            preview=new Routes.Preview(origin,List.of(),List.of(),false,pickFrom?"Choose a mine":"Planning…");
            if(!pickFrom)due=System.nanoTime()+100_000_000L;
        }
        fit();
    }
    boolean expanded;
    Relief view(){return Relief.view(prefs.on("relief"));}
    int mapW(){return expanded?width-12:w-rail-15;}
    int mapH(){return expanded?height-40:bottom-top()-42;}
    void camera(Relief.Bounds frame){
        cx=frame.centerX();cz=frame.centerY();zoom=frame.scale(mapW(),mapH());
        if(mapH()<100)cz-=4/zoom;
    }
    void frameRoute(){
        var frame=new Relief.Bounds(view());
        frame.add(preview.from());frame.add(selected.p());
        for(Point v:preview.path())frame.add(v);
        for(Place v:preview.stops())frame.add(v.p());
        camera(frame);
    }
    void worldView(){
        boolean tilt=view().tilted();
        cx=tilt?Relief.X+Relief.W*.5:Ground.X+Ground.W;
        cz=tilt?Relief.Y+Relief.H*.5:Ground.Z+Ground.H;
        zoom=Math.min((mapW()-6.)/(tilt?Relief.W:2*Ground.W),(mapH()-6.)/(tilt?Relief.H:2*Ground.H));
    }
    void expand(){
        expanded=!expanded;chart=null;drag=false;rebuildWidgets();
    }
    void map(GuiGraphicsExtractor g,int l,int t){
        int wide=mapW(),high=mapH(),r=l+wide,b=t+high;
        chart=new Chart(l,t,wide,high,cx,cz,zoom,view());
        chart.paint(g,wf,selected,list,false,tab==6?preview:null);
        int size=wide>=220?49:31;
        int end=r-4;
        button(g,end-size,t+4,size,15,expanded?"Back":size>34?"Expand":"Full",0xef0b1d29,MINT,this::expand);
        end-=size+2;
        button(g,end-25,t+4,25,15,"Fit",0xe80b1d29,TEXT,this::fit);
        end-=27;
        button(g,end-39,t+4,39,15,"World",0xe80b1d29,TEXT,this::worldView);
        end-=41;
        button(g,end-31,t+4,31,15,view().tilted()?"2.5D":"Flat",0xe80b1d29,GOLD,()->{prefs.toggle("relief");fit();});
        button(g,r-39,b-20,16,16,"-",0xea0b1d29,TEXT,()->zoom(1/1.5));
        button(g,r-21,b-20,17,16,"+",0xea0b1d29,MINT,()->zoom(1.5));
        if(high>115&&wide>200){
            String hint=tab==6&&pickFrom?"Select a starting mine":tab==6&&mobs?"Mapped camps":tab==6?"Route preview":tab==0?"Wardenfall":TABS[tab];
            if(expanded)hint+="  /  "+list.size()+" pins";
            int tw=font.width(hint);
            g.fill(l+5,b-19,l+tw+17,b-5,0xdb0b1c2b);
            g.fill(l+5,b-19,l+7,b-5,GOLD);
            text(g,hint,l+11,b-16,TEXT,tw);
        }
        if(!drag&&chart.inside(g.mouseX(),g.mouseY())&&g.mouseY()>t+24&&g.mouseY()<b-22){
            var hover=chart.hit(g.mouseX(),g.mouseY(),list,wf);
            if(hover!=null&&hover!=selected){
                String s=font.plainSubstrByWidth(hover.label(),wide-20);
                int tw=font.width(s),a=Math.clamp(g.mouseX()-tw/2,l+6,r-tw-6),v=g.mouseY()-17;
                g.fill(a-4,v-3,a+tw+4,v+11,0xfa0b1924);text(g,s,a,v,GOLD,tw);
            }
        }
    }
    void bigMap(GuiGraphicsExtractor g){
        g.fill(0,0,width,height,BG);
        map(g,6,6);
        int b=height-23;
        if(selected==null){text(g,"No matches",12,b,FAINT,width-80);return;}
        int cap=width-126;
        text(g,selected.label(),12,b-4,TEXT,cap);
        text(g,selected.p().coords()+(tab==6&&preview!=null?"    /    "+preview.caption():""),12,b+7,MINT,cap);
        boolean done=wf.hidden(selected);
        if(done)button(g,width-105,b-3,98,18,"Restore",RAISED,GOLD,()->{wf.mark(selected);filter();});
        else button(g,width-105,b-3,98,18,tab==6?(pickFrom?"Set start":fly?"Start via flight":"Start route"):"Navigate",MINT,BG,()->{
            if(tab==6&&pickFrom){expanded=false;setFrom(selected);return;}
            if(tab==6)wf.begin(new Routes.Trip(from,selected,fly));else wf.start(selected);
            onClose();
        });
    }

    @Override public void removed(){wf.cancelPreview();super.removed();}
    void routeBar(GuiGraphicsExtractor g){
        int a=x+5,b=a+rail+5,wide=w-rail-15;
        button(g,a,body,rail,17,"From  "+Routes.shortName(from),pickFrom?TEAL:PANEL,MINT,()->routePage(true,mobs));
        if(pickFrom){
            button(g,b,body,wide/2-1,17,"Use here",TEAL,MINT,()->setFrom(null));
            button(g,b+wide/2+1,body,wide-wide/2-1,17,"Back",PANEL,TEXT,()->routePage(false,mobs));
        }else{
            button(g,b,body,wide/2-1,17,"To mines",mobs?PANEL:TEAL,mobs?FAINT:MINT,()->routePage(false,false));
            button(g,b+wide/2+1,body,wide-wide/2-1,17,"To mobs",mobs?TEAL:PANEL,mobs?MINT:FAINT,()->routePage(false,true));
        }
    }
    void routeInfo(GuiGraphicsExtractor g,int left,int wide){
        if(selected==null){text(g,"Change your search",left,bottom-28,FAINT,wide);return;}
        Place p=selected;
        String detail=Routes.mob(p)?p.type()+"  /  "+(p.name().equals(p.role())?p.name():p.name()+"  •  "+p.role()):p.label();
        if(pickFrom)detail="Select starting mine";
        text(g,detail,left,bottom-39,Routes.mob(p)&&p.type().startsWith("Hostile")?GOLD:TEXT,wide);
        String info=pickFrom?p.label():preview.caption();
        if(!pickFrom&&wide>244)info+="   /   "+p.p().coords();
        text(g,info,left,bottom-29,preview.rough()?0xffeeb2ff:MINT,wide);
        if(pickFrom){
            button(g,left,bottom-17,wide,17,"Set start",MINT,BG,()->setFrom(p));return;
        }
        int split=wide/2;
        button(g,left,bottom-17,split-2,17,fly?"Via flight":"On foot",RAISED,TEXT,()->{fly=!fly;plan();});
        button(g,left+split,bottom-17,wide-split,17,"Start",MINT,BG,()->{wf.begin(new Routes.Trip(from,p,fly));onClose();});
    }


    Menu(Wayfinder wf,int tab){
        super(Component.literal("Wayfinder • MineBounds"));
        this.wf=wf;prefs=wf.prefs;this.tab=tab;
        if(tab==0&&wf.dest!=null){
            tab=switch(wf.dest.layer()){case "skull"->0;case "lead"->1;case "mines","special"->2;default->3;};
            this.tab=tab;selected=wf.dest;
            if(Routes.mob(wf.dest)){this.tab=6;mobs=true;}
        }
    }
    @Override public boolean isPauseScreen(){return false;}
    @Override protected void init(){
        w=Math.min(730,width-12);h=Math.min(425,height-8);x=(width-w)/2;y=(height-h)/2;
        body=y+43;bottom=y+h-5;rail=Math.clamp((int)(w*.39),114,237);
        row=h>=248?25:17;rows=Math.max(1,(bottom-top()-39)/row);
        if(expanded){
            if(tab==0&&query.isBlank())skullView();else fit();
            return;
        }
        if(tab<4||tab==6){
            EditBox field=new EditBox(font,x+11,top()+5,rail-12,12,Component.literal("Filter locations"));
            field.setBordered(false);field.setHint(Component.literal(tab==6?(!pickFrom&&mobs?"Search mobs…":"Search mines…"):tab==2?"Mine or block…":"Search…"));
            field.setMaxLength(64);field.setTextColor(TEXT);field.setValue(query);
            field.setResponder(s->{query=s;offset=0;selected=null;filter();});
            addRenderableWidget(field);filter();
            if(tab==0&&query.isBlank()&&wf.dest==null&&mapH()>135)skullView();
        }
    }
    void filter(){
        if(tab==6){routeFilter();return;}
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
    void skullView(){
        var frame=new Relief.Bounds(view());
        for(Place p:wf.skulls)frame.add(p.p());
        camera(frame);
        if(expanded)zoom*=.84;
    }
    void fit(){
        if(tab==6&&preview!=null){frameRoute();return;}
        var frame=new Relief.Bounds(view());
        frame.add(Wayfinder.here(minecraft));
        if(selected!=null)frame.add(selected.p());
        camera(frame);
    }
    void select(Place p){selected=p;if(tab==6)plan();else fit();}
    void tab(int n){wf.cancelPreview();preview=null;due=0;tab=n;selected=null;offset=0;query="";chart=null;rebuildWidgets();}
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
        if(due!=0&&System.nanoTime()>=due&&preview!=null){
            due=0;
            wf.preview(preview.from(),selected,fly,result->{preview=result;frameRoute();});
        }
        if(expanded){bigMap(g);return;}
        g.fill(0,0,width,height,0x9e030912);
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
        if(wf.queued!=null)button(g,center-42,y+3,84,17,"Skip start",RAISED,GOLD,()->{wf.launch(wf.queued);onClose();});
        if(wf.dest!=null)button(g,x+w-87,y+4,61,15,"Stop route",RAISED,GOLD,wf::stop);
        button(g,x+w-22,y+4,17,15,"X",PANEL,TEXT,this::onClose);
        for(int i=0;i<ORDER.length;i++){
            int id=ORDER[i],a=x+5+(w-8)*i/ORDER.length,b=x+5+(w-8)*(i+1)/ORDER.length;
            button(g,a,y+23,b-a-2,16,id==5&&w<365?"Setup":TABS[id],id==tab?TEAL:PANEL,id==tab?MINT:FAINT,()->{pickFrom=false;tab(id);});
            if(id==tab)g.fill(a,y+38,b-2,y+39,MINT);
        }
        if(tab==4)alerts(g);else if(tab==5)settings(g);else atlas(g);
        super.extractRenderState(g);
    }
    void atlas(GuiGraphicsExtractor g){
        if(tab==6)routeBar(g);
        int a=x+5,b=top();
        g.fill(a,b,a+rail,b+17,PANEL);g.fill(a,b+16,a+rail,b+17,OVER);
        b+=20;Point me=tab==6&&from!=null?from.p():Wayfinder.here(minecraft);
        if(list.isEmpty())text(g,"No matches",a+5,b+4,FAINT,rail-8);
        for(int i=offset;i<list.size()&&i<offset+rows;i++,b+=row){
            Place p=list.get(i);
            boolean found=wf.hidden(p);
            Hit hit=new Hit(a,b,rail,row-1,()->select(p));buttons.add(hit);
            g.fill(a,b,a+rail,b+row-1,p==selected?TEAL:hit.at(g.mouseX(),g.mouseY())?OVER:PANEL);
            if(p==selected)g.fill(a,b,a+2,b+row-1,MINT);
            String label=(tab==2||tab==6)&&rail<155&&p.layer().equals("mines")?p.type().substring(5)+"  "+p.name():p.label(),dist=found?"Found":Math.round(me.dist(p.p()))+"m";
            if(tab==0)label="Skull "+p.name();
            if(tab==1)label=p.name()+"  "+(p.type().equals("Unverified")?"?":"OK");
            int tw=font.width(dist);
            text(g,label,a+5,b+4,found?FAINT:TEXT,rail-15-tw);
            text(g,dist,a+rail-5-tw,b+4,p==selected?MINT:FAINT,tw);
            if(row>=25)text(g,tab==0?"Fossil Dragon":tab==1?p.type():Routes.mob(p)?p.type()+"  /  "+(int)Math.floor(p.p().x())+"  "+(int)Math.floor(p.p().z()):tab==2&&!p.blocks().isEmpty()?p.blocks().getFirst():p.type()+"  "+p.role(),a+5,b+14,FAINT,rail-10);
        }
        int page=bottom-16;
        button(g,a,page,19,16,"<",RAISED,TEXT,()->scroll(-rows));
        button(g,a+rail-19,page,19,16,">",RAISED,TEXT,()->scroll(rows));
        if(tab==2&&selected!=null)button(g,a+21,page,rail-42,16,"From here",PANEL,MINT,()->setFrom(selected));
        else if(tab==0)button(g,a+21,page,rail-42,16,"Nearest",PANEL,GOLD,()->{wf.nearest();onClose();});
        else g.centeredText(font,list.isEmpty()?"0":(offset+1)+" / "+list.size(),a+rail/2,page+4,FAINT);
        int l=x+rail+10,wide=mapW();
        map(g,l,top());
        if(tab==6){routeInfo(g,l,wide);return;}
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
        int a=x+5,half=(w-12)/2,r=Math.min(34,(bottom-body-16)/7);
        switcher(g,a,body,half,r-1,"Top timers","timers");
        switcher(g,a+half+2,body,half,r-1,"Opening alerts","warnings");
        int b=body+r;
        for(var m:prefs.mines){
            if(b+r>bottom-11)break;
            var reading=prefs.reading(m,System.currentTimeMillis()/1000);
            if(sync){
                g.fill(a,b,a+half,b+r-1,PANEL);
                text(g,m.name(),a+5,b+(r-9)/2,prefs.custom(m)?MINT:TEXT,half-9);
                button(g,a+half+1,b,half-55,r-1,"Opened now",TEAL,MINT,()->{
                    long now=System.currentTimeMillis()/1000;prefs.align(m,now);wf.refresh(now);wf.until=0;
                });
                button(g,a+half*2-52,b,54,r-1,"Reset",RAISED,prefs.custom(m)?GOLD:FAINT,()->{
                    prefs.restore(m);wf.refresh(System.currentTimeMillis()/1000);wf.until=0;
                });
                b+=r;continue;
            }
            switcher(g,a,b,w-10,r-1,m.name(),m.key());
            text(g,reading.text(),a+half,b+(r-9)/2,reading.open()?MINT:GOLD,half-82);
            button(g,x+w-87,b+1,49,r-3,"Go",TEAL,MINT,()->{wf.command("mine",m.name());onClose();});
            b+=r;
        }
        text(g,sync?"Mint = adjusted   /   Reset to wiki":"~ Estimates   /   Open counts down to close",a+2,bottom-10,FAINT,w-78);
        button(g,x+w-65,bottom-14,60,14,sync?"Done":"Sync",TEAL,MINT,()->sync=!sync);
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
    void zoom(double z){zoom=Math.clamp(zoom*z,.008,9);}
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
            if(p!=null){selected=p;if(tab==6)plan();offset=Math.clamp(list.indexOf(p),0,Math.max(0,list.size()-rows));}
        }
        return true;
    }
}
