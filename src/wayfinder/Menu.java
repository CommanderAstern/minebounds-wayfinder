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
    static final String[] TABS={"Skulls","Coming soon","Mines","Places","Timers","Settings","Routes","Levels","Progress","Market"};
    static final int[] ORDER={2,0,7,9,4,5},LAYERS={2,6,3};
    static final String[] GROUPS={"Map","Collectibles","Enchants","Market","Timers","Settings"};
    static final String[] NAV={"filled_map","dragon_head","enchanted_book","gold_ingot","bell","comparator"};
    static final String[] PLANNER={"Levels","Mutations","Build","Progress"};
    static final String[] MARKETS={"Prices","Watchlist","My listings"};
    int marketFilter;
    double targetZoom,anchorX,anchorY;
    long zoomTick;
    int group(){return switch(tab){case 2,3,6->2;case 0,1->0;case 7,8->7;default->tab;};}
    static final net.minecraft.resources.Identifier SHEET=Chart.texture("enchants");
    boolean inMap(){return tab==0||tab==2||tab==3||tab==6;}
    void sprite(GuiGraphicsExtractor g,Book.Enchant e,int a,int b,int size){
        int id=e.icon(),u=(int)Math.round(41.5+48.24*(id%11)),v=(int)Math.round(42+48.16*(id/11));
        g.fill(a-1,b-1,a+size+1,b+size+1,e.tier()==1?0xff5eafa7:e.tier()==2?0xff8a77ce:0xffdca061);
        g.blit(SHEET,a,b,a+size,b+size,u/593f,(u+40)/593f,v/368f,(v+40)/368f);
    }
    void item(GuiGraphicsExtractor g,String name,int x,int y){
        var icon=icons.computeIfAbsent(name,k->net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(
          net.minecraft.resources.Identifier.withDefaultNamespace(k)).orElse(net.minecraft.world.item.Items.AMETHYST_SHARD).getDefaultInstance());
        g.item(icon,x,y);
    }
    void navigation(GuiGraphicsExtractor g){
        for(int i=0;i<ORDER.length;i++){
            int id=ORDER[i],a=x+5+(w-8)*i/6,b=x+5+(w-8)*(i+1)/6,t=y+23;
            boolean active=id==group();
            String title=GROUPS[i];
            if(font.width(title)>b-a-6)title=switch(id){case 0->"Finds";case 7->"Gear";case 5->"Setup";default->title;};
            boolean showIcon=b-a>font.width(title)+26;
            button(g,a,t,b-a-2,19,showIcon?"":title,active?TEAL:PANEL,active?MINT:FAINT,()->{
                if(group()==id)return;
                pickFrom=false;tab(id);
            });
            if(showIcon){
                int l=a+(b-a-font.width(title)-20)/2;
                item(g,NAV[i],l,t+1);text(g,title,l+20,t+6,active?MINT:TEXT,b-l-22);
            }
            if(active)g.fill(a,t+18,b-2,t+19,MINT);
        }
        int n=switch(group()){case 0->2;case 2,9->3;case 7->4;default->0;};
        for(int i=0;i<n;i++){
            int k=i,l=x+5+(w-8)*i/n,r=x+5+(w-8)*(i+1)/n;
            int id=switch(group()){case 0->i;case 2->LAYERS[i];case 7->i==3?8:7;default->9;};
            String label=group()==7?PLANNER[i]:tab==9?MARKETS[i]:TABS[id];
            boolean active=id==tab&&(id!=7||section==i)&&(id!=9||marketFilter==i);
            button(g,l,y+45,r-l-2,15,label,active?RAISED:BG,active?GOLD:FAINT,()->{
                if(active)return;
                if(id==9){marketFilter=k;offset=detailPage=0;toolsFilter();}
                else if(id==7){if(tab!=7)tab(7);section=k;detailPage=0;}
                else{pickFrom=false;tab(id);}
            });
        }
        if(tab==9){
            var scan=wf.auctions;
            int left=x+5,t=y+63;
            button(g,left,t,72,16,scan.enabled()?"Auto  ON":"Auto  OFF",scan.enabled()?TEAL:RAISED,scan.enabled()?MINT:FAINT,()->{scan.toggle();if(scan.enabled())onClose();});
            button(g,left+74,t,66,16,scan.running||scan.manual?"Stop":"Scan all",PANEL,GOLD,()->{
                if(scan.running||scan.manual){if(scan.enabled())scan.toggle();else scan.halt("Stopped");}
                else{scan.start();onClose();}
            });
            text(g,scan.label(),left+147,t+4,scan.failed?GOLD:TEXT,w-160);
        }
    }
    void upcoming(GuiGraphicsExtractor g){
        int mid=x+w/2,t=body+Math.max(0,(bottom-body-86)/2);
        g.fill(x+5,t,x+w-5,t+83,PANEL);
        item(g,"bundle",mid-8,t+8);
        g.centeredText(font,"More collectibles coming soon",mid,t+31,GOLD);
        g.centeredText(font,"30 spawn skulls are available now.",mid,t+45,FAINT);
        button(g,mid-49,t+59,98,17,"View skulls",TEAL,MINT,()->tab(0));
    }
    final Wayfinder wf;
    final Prefs prefs;
    final List<Hit> buttons=new ArrayList<>();
    record Hit(int x,int y,int w,int h,Runnable fn){
        boolean at(double u,double v){return u>=x&&u<x+w&&v>=y&&v<y+h;}
    }
    int tab,x,y,w,h,body,bottom,rail,offset,rows,row;
    double zoom,cx,cz;
    Chart chart;
    boolean drag,moved,manualCamera;
    double startX,startY,panX,panY;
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
        wf.cancelPreview();due=0;preview=null;manualCamera=false;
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
        targetZoom=0;cx=frame.centerX();cz=frame.centerY();zoom=frame.scale(mapW(),mapH());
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
        manualCamera=true;
        targetZoom=0;boolean tilt=view().tilted();
        cx=tilt?Relief.X+Relief.W*.5:Ground.X+Ground.W;
        cz=tilt?Relief.Y+Relief.H*.5:Ground.Z+Ground.H;
        zoom=Math.min((mapW()-6.)/(tilt?Relief.W:2*Ground.W),(mapH()-6.)/(tilt?Relief.H:2*Ground.H));
    }
    void expand(){
        double oldX=cx,oldZ=cz,oldZoom=zoom;boolean keep=manualCamera;
        expanded=!expanded;chart=null;targetZoom=0;drag=false;rebuildWidgets();
        if(keep){cx=oldX;cz=oldZ;zoom=oldZoom;manualCamera=true;}
    }
    void map(GuiGraphicsExtractor g,int l,int t){
        int wide=mapW(),high=mapH(),r=l+wide,b=t+high;
        chart=new Chart(l,t,wide,high,cx,cz,zoom,view(),wf.survey.detail);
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
        if(wide>242&&selected!=null)button(g,r-92,b-20,51,16,"Inspect",0xea0b1d29,GOLD,()->{
            targetZoom=0;manualCamera=true;cx=view().u(selected.p());cz=view().v(selected.p());zoom=Math.clamp(Math.min(wide,high)/58.,3.,7.);
        });
        button(g,r-39,b-20,16,16,"-",0xea0b1d29,TEXT,()->zoom(1/1.5));
        button(g,r-21,b-20,17,16,"+",0xea0b1d29,MINT,()->zoom(1.5));
        if(high>115&&wide>200){
            String hint=tab==6&&pickFrom?"Select a starting mine":tab==6&&mobs?"Mapped camps":tab==6?"Route preview":tab==0?"Wardenfall":TABS[tab];
            if(expanded)hint+="  /  "+list.size()+" pins";
            if(chart.detailWeight()>.5&&wide>=267)hint+="   /   Detail";
            hint=font.plainSubstrByWidth(hint,wide-117);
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
        wf.survey.detail.refresh();
        if(tab==0&&wf.dest==null)this.tab=2;
        if(tab==0&&wf.dest!=null){
            tab=switch(wf.dest.layer()){case "skull"->0;case "mines","special"->2;default->3;};
            this.tab=tab;selected=wf.dest;
            if(Routes.mob(wf.dest)){this.tab=6;mobs=true;}
        }
    }
    @Override public boolean isPauseScreen(){return false;}
    @Override protected void init(){
        w=Math.min(1160,width-12);h=Math.min(670,height-12);x=(width-w)/2;y=(height-h)/2;
        body=y+(tab==4||tab==5?46:tab==9?82:64);bottom=y+h-5;rail=Math.clamp((int)(w*.39),114,237);
        row=h>=280?28:18;rows=Math.max(1,(bottom-top()-39)/row);
        if(expanded){
            if(tab==0&&query.isBlank())skullView();else fit();
            return;
        }
        if(tab==1)return;
        if(tab>=7){toolsInit();return;}
        if(inMap()){
            EditBox field=new EditBox(font,x+11,top()+5,rail-12,12,Component.literal("Filter locations"));
            field.setBordered(false);field.setHint(Component.literal(tab==6?(!pickFrom&&mobs?"Search mobs…":"Search mines…"):tab==2?"Mine or block…":"Search…"));
            field.setMaxLength(64);field.setTextColor(TEXT);field.setValue(query);
            field.setResponder(s->{query=s;offset=0;selected=null;filter();});
            addRenderableWidget(field);filter();
            if(tab==0&&query.isBlank()&&(wf.dest==null||!wf.skulls.contains(wf.dest))&&mapH()>135)skullView();
        }
    }
    void filter(){
        if(tab==6){routeFilter();return;}
        String q=Atlas.norm(query);boolean letter=tab==2&&q.length()==1&&Character.isLetter(q.charAt(0));
        Point here=Wayfinder.here(minecraft);
        var items=new ArrayList<Place>();
        for(Place p:wf.atlas.all.values()){
            boolean show=switch(p.layer()){
                case "skull"->tab==0;case "mines","special"->tab==2;default->tab==3;};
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
        manualCamera=false;
        if(tab==6&&preview!=null){frameRoute();return;}
        var frame=new Relief.Bounds(view());
        frame.add(Wayfinder.here(minecraft));
        if(selected!=null)frame.add(selected.p());
        camera(frame);
    }
    void select(Place p){selected=p;if(tab==6)plan();else fit();}
    void tab(int n){targetZoom=0;wf.cancelPreview();preview=null;due=0;tab=n;details=false;blockPage=0;section=0;detailPage=0;detailMax=0;selected=null;offset=0;query="";chart=null;rebuildWidgets();}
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
            wf.preview(preview.from(),selected,fly,result->{preview=result;if(!manualCamera&&!drag)frameRoute();});
        }
        updateZoom();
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
        if(group()==0&&wf.queued==null){
            text(g,count+" / 30 skulls",center-36,y+6,GOLD,80);
            g.fill(center-36,y+17,center+29,y+19,RAISED);g.fill(center-36,y+17,center-36+(int)(65*count/30),y+19,GOLD);
        }else if(w>390&&wf.queued==null){
            String heading=group()==2?(wf.dest!=null?"Route active":"World atlas"):tab==9?"Auction house":tab==4?"Mine timers":tab==5?"Preferences":journal().data.loadouts.size()+" / 61 mutation sets read";
            g.centeredText(font,heading,center,y+8,FAINT);
        }
        if(wf.queued!=null)button(g,center-42,y+3,84,17,"Skip start",RAISED,GOLD,()->{wf.launch(wf.queued);onClose();});
        if(wf.dest!=null)button(g,x+w-87,y+4,61,15,"Stop route",RAISED,GOLD,wf::stop);
        button(g,x+w-22,y+4,17,15,"X",PANEL,TEXT,this::onClose);
        navigation(g);
        if(tab==1)upcoming(g);else if(tab>=7)tools(g);else if(tab==4)alerts(g);else if(tab==5)settings(g);else atlas(g);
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
            int tw=font.width(dist);
            text(g,label,a+5,b+4,found?FAINT:TEXT,rail-15-tw);
            text(g,dist,a+rail-5-tw,b+4,p==selected?MINT:FAINT,tw);
            if(row>=25)text(g,tab==0?"Fossil Dragon":Routes.mob(p)?p.type()+"  /  "+(int)Math.floor(p.p().x())+"  "+(int)Math.floor(p.p().z()):tab==2&&!p.blocks().isEmpty()?p.blocks().getFirst():p.type()+"  "+p.role(),a+5,b+14,FAINT,rail-10);
        }
        int page=bottom-16;
        button(g,a,page,19,16,"<",RAISED,TEXT,()->scroll(-rows));
        button(g,a+rail-19,page,19,16,">",RAISED,TEXT,()->scroll(rows));
        if(tab==2&&selected!=null)button(g,a+21,page,rail-42,16,"From here",PANEL,MINT,()->setFrom(selected));
        else if(tab==0)button(g,a+21,page,rail-42,16,"Nearest",PANEL,GOLD,()->{wf.nearest();onClose();});
        else g.centeredText(font,list.isEmpty()?"0":(offset+1)+" / "+list.size(),a+rail/2,page+4,FAINT);
        int l=x+rail+10,wide=mapW();
        if(tab==2&&details&&selected!=null)blocks(g,l,wide);else map(g,l,top());
        if(tab==6){routeInfo(g,l,wide);return;}
        if(selected==null)return;
        Place p=selected;
        boolean done=wf.hidden(p);
        String coords=p.p().coords();
        if(tab==0)coords=(int)Math.floor(p.p().x())+"  "+(int)p.p().y()+"  "+(int)Math.floor(p.p().z());
        int tw=font.width(coords);
        text(g,p.label(),l+1,bottom-39,TEXT,wide-tw-9);
        text(g,coords,l+wide-tw-1,bottom-39,MINT,tw);
        String sub=switch(tab){
            case 0 -> "Fossil Dragon  •  Wardenfall";
            
            case 2 -> p.blocks().isEmpty()?p.type():String.join(", ",p.blocks());
            default -> p.type()+"  "+p.role();
        };
        text(g,sub,l+1,bottom-29,FAINT,wide-2);
        int split=wide/2;
        if(tab==2){
            int part=wide/3;
            button(g,l,bottom-17,part-2,17,details?"Map":"Blocks",TEAL,MINT,()->{details=!details;blockPage=0;fit();});
            button(g,l+part,bottom-17,part-2,17,"Fly",RAISED,TEXT,()->{wf.via(p);onClose();});
            button(g,l+2*part,bottom-17,wide-part*2,17,"Navigate",MINT,BG,()->{wf.start(p);onClose();});
            return;
        }
        if(tab==0)button(g,l,bottom-17,split-2,17,done?"Restore":"Mark found",RAISED,GOLD,()->{wf.mark(p);filter();});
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
        int a=x+5,half=(w-12)/2,r=Math.min(35,(bottom-body-15)/7);
        String[] names={"3D markers","Minimap","Learn terrain","Map coverage","Map motion","Nearby skulls","Top timers","Hide on use","Mutation overlay","Auto next skull"};
        String[] keys={"markers","mini","learn","coverage","motion","nearby","timers","click","mutationHud","advance"};
        text(g,"Map & overlays",a+6,body+(r-8)/2,MINT,half-10);
        text(g,"Navigation & finds",a+half+8,body+(r-8)/2,GOLD,half-10);
        for(int i=0;i<10;i++)switcher(g,a+i%2*(half+2),body+r*(i/2+1),half,r-2,names[i],keys[i]);
        int lead=prefs.num("minutes",5,30),cap=prefs.num("rows",2,6);
        button(g,a,body+r*6,half,r-2,"Warn "+lead+" min early",TEAL,MINT,()->prefs.set("minutes",switch(lead){case 1->5;case 5->10;case 10->15;case 15->30;default->1;}));
        button(g,a+half+2,body+r*6,half,r-2,"Timer rows  "+cap,TEAL,MINT,()->prefs.set("rows",cap%6+1));
        String note=prefs.issue+wf.survey.error+journal().issue;
        text(g,note.isEmpty()?wf.survey.tiles.size()+" local chunks  •  Marks stay on this device":note,a+2,bottom-10,note.isEmpty()?FAINT:GOLD,w-14);
    }
    void zoom(double z){zoom(z,0,0);}
    void zoom(double factor,double a,double b){
        manualCamera=true;anchorX=a;anchorY=b;
        targetZoom=Math.clamp((targetZoom>0?targetZoom:zoom)*factor,.008,9.);
        zoomTick=System.nanoTime();
        if(!prefs.on("motion"))applyZoom(targetZoom);
    }
    void applyZoom(double next){
        double change=1/zoom-1/next;
        cx+=anchorX*change;cz+=anchorY*change;
        zoom=next;if(next==targetZoom)targetZoom=0;
    }
    void updateZoom(){
        if(targetZoom<=0||drag)return;
        long now=System.nanoTime();
        double f=1-Math.exp(-(now-zoomTick)*1e-9*24);zoomTick=now;
        double next=zoom*Math.pow(targetZoom/zoom,f);
        applyZoom(Math.abs(next/targetZoom-1)<.002?targetZoom:next);
    }
    void scroll(int n){offset=Math.clamp(offset+n,0,Math.max(0,(tab>=7?options.size():list.size())-rows));}
    @Override public boolean mouseScrolled(double u,double v,double dx,double dy){
        if(drag)return true;
        if(tab>=7&&u>=x+rail+10){detail(dy>0?-2:2);return true;}
        if(chart!=null&&chart.inside(u,v)){
            zoom(Math.pow(1.25,dy),u-chart.left()-chart.w()/2,v-chart.top()-chart.h()/2);
        }else scroll(dy>0?-2:2);
        return true;
    }
    @Override public boolean mouseClicked(MouseButtonEvent e,boolean dbl){
        if(!e.buttonInfo().isLeftMouse())return super.mouseClicked(e,dbl);
        drag=false;
        for(int i=buttons.size()-1;i>=0;i--){
            Hit hit=buttons.get(i);
            if(hit.at(e.x(),e.y())){setFocused(null);hit.fn.run();return true;}
        }
        if(chart!=null&&chart.inside(e.x(),e.y())){
            setFocused(null);targetZoom=0;drag=true;moved=false;
            startX=e.x();startY=e.y();panX=cx;panY=cz;return true;
        }
        return super.mouseClicked(e,dbl);
    }
    void pan(double u,double v){
        double dx=u-startX,dy=v-startY;
        if(!moved&&dx*dx+dy*dy<2.25)return;
        manualCamera=moved=true;
        cx=panX-dx/zoom;cz=panY-dy/zoom;
    }
    @Override public boolean mouseDragged(MouseButtonEvent e,double dx,double dy){
        if(!drag||!e.buttonInfo().isLeftMouse())return super.mouseDragged(e,dx,dy);
        pan(e.x(),e.y());return true;
    }
    @Override public boolean mouseReleased(MouseButtonEvent e){
        if(!drag||!e.buttonInfo().isLeftMouse())return super.mouseReleased(e);
        pan(e.x(),e.y());
        drag=false;
        if(!moved&&chart!=null){
            var p=chart.hit(e.x(),e.y(),list,wf);
            if(p!=null){selected=p;if(tab==6)plan();offset=Math.clamp(list.indexOf(p),0,Math.max(0,list.size()-rows));}
        }
        return true;
    }

    EditBox limitBox;
    boolean details;
    int blockPage,section,detailPage;
    String choice="",feedback="";
    List<String> options=List.of();
    final Map<String,List<Journal.Offer>> groups=new LinkedHashMap<>();
    final Map<String,net.minecraft.world.item.ItemStack> icons=new HashMap<>();
    Journal journal(){return wf.journal;}
    void toolsInit(){
        if(tab==8)return;
        EditBox search=new EditBox(font,x+11,body+5,rail-12,12,Component.literal("Filter"));
        search.setBordered(false);search.setHint(Component.literal(tab==7?"Find enchant…":"Find item…"));
        search.setValue(query);search.setResponder(s->{query=s;offset=0;toolsFilter();});
        addRenderableWidget(search);
        if(tab==9){
            limitBox=new EditBox(font,x+rail+14,bottom-13,mapW()-104,12,Component.literal("Maximum per item"));
            limitBox.setBordered(false);limitBox.setMaxLength(16);limitBox.setHint(Component.literal("Max each…"));
            addRenderableWidget(limitBox);
        }
        toolsFilter();
    }
    void toolsFilter(){
        String term=query.toLowerCase(Locale.ROOT);
        if(tab==7)options=Book.all.stream().filter(e->(e.name()+" "+e.description()+" "+e.mutations()).toLowerCase(Locale.ROOT).contains(term)).map(Book.Enchant::name).toList();
        else{
            groups.clear();
            long cutoff=System.currentTimeMillis()/1000-604800;
            for(var o:journal().data.history.reversed()){
                if(o.seen()<cutoff||marketFilter==2&&!o.own()||marketFilter==1&&!journal().data.limits.containsKey(o.name()))continue;
                groups.computeIfAbsent(o.name(),k->new ArrayList<>()).add(o);
            }
            if(marketFilter!=2)for(var k:journal().data.limits.keySet())groups.putIfAbsent(k,List.of());
            options=groups.keySet().stream().filter(n->n.toLowerCase(Locale.ROOT).contains(term)).toList();
        }
        choose(options.contains(choice)?choice:options.isEmpty()?"":options.getFirst());
    }
    void choose(String name){
        choice=name;detailPage=0;feedback="";
        if(tab==9&&limitBox!=null){
            var cap=journal().data.limits.get(name);
            limitBox.setValue(cap==null?"":String.valueOf(cap));
        }
    }
    void tools(GuiGraphicsExtractor g){
        if(tab==8){tracker(g);return;}
        int a=x+5,l=x+rail+10,W=mapW();
        g.fill(a,body,a+rail,body+17,PANEL);g.fill(a,body+16,a+rail,body+17,OVER);
        for(int i=offset;i<Math.min(options.size(),offset+rows);i++){
            String name=options.get(i);int t=body+20+(i-offset)*row;
            boolean selected=name.equals(choice),marked=tab==7?inBuild(name):journal().data.limits.containsKey(name);
            Hit hit=new Hit(a,t,rail,row-1,()->choose(name));buttons.add(hit);
            g.fill(a,t,a+rail,t+row-1,selected?TEAL:hit.at(g.mouseX(),g.mouseY())?OVER:PANEL);
            if(selected)g.fill(a,t,a+2,t+row-1,MINT);
            int pad=6;
            if(tab==7){
                int side=row>=25?20:14;
                sprite(g,book(name),a+5,t+(row-side)/2,side);pad=side+11;
            }
            text(g,(marked?"* ":"")+name,a+pad,t+4,marked?GOLD:TEXT,rail-pad-4);
            if(row>=25){
                String sub;
                if(tab==7){var e=book(name);sub="Tier "+e.tier()+"   /   "+e.weight()+" weight";}
                else sub=groups.get(name).size()+" sightings"+(marked?"   /   Watching":"");
                if(tab==7&&journal().data.loadouts.containsKey(name)&&rail>=193)sub+="   /   "+journal().data.loadouts.get(name).used()+" slots";
                text(g,sub,a+pad,t+16,FAINT,rail-pad-5);
            }
        }
        button(g,a,bottom-16,22,16,"<",RAISED,TEXT,()->scroll(-rows));
        button(g,a+rail-22,bottom-16,22,16,">",RAISED,TEXT,()->scroll(rows));
        g.centeredText(font,options.isEmpty()?"0":(offset+1)+" / "+options.size(),a+rail/2,bottom-12,FAINT);
        if(choice.isEmpty()){
            String msg="No matches";
            if(tab==9&&groups.isEmpty())msg=switch(marketFilter){
                case 1->"Choose an item in Prices and set a watch limit.";
                case 2->"Open My Listings in /ah to sync your listings.";
                default->"Use Scan all or browse /ah to collect prices.";
            };
            wrapped(g,msg,l+5,body+6,W-10,GOLD);
            if(tab==9)limitBox.setVisible(false);
            return;
        }
        if(tab==7)calculator(g,l,W);
        else{limitBox.setVisible(true);market(g,l,W);}
    }
    Book.Enchant book(String name){return Book.all.stream().filter(e->e.name().equals(name)).findFirst().orElseThrow();}
    boolean inBuild(String key){return prefs.values.containsKey("plan."+key);}
    Journal.Quest known(String name){var q=journal().data.quest;return q!=null&&q.name().equals(name)?q:null;}
    int from(Book.Enchant e){var q=known(e.name());return prefs.num("start."+e.name(),q==null?e.level():q.level(),100);}
    int plannedCost(Book.Enchant e){
        var q=known(e.name());int a=from(e),b=target(e);
        if(q!=null&&a==q.level()&&b==a+1&&q.cost()>0)return q.cost();
        return e.cost(a,b);
    }
    int target(Book.Enchant e){return Math.max(from(e),prefs.num("end."+e.name(),Math.min(100,from(e)+1),100));}
    void setLevel(Book.Enchant e,boolean start,int delta){
        int n=Math.clamp((start?from(e):target(e))+delta,start?1:from(e),100);
        prefs.set((start?"start.":"end.")+e.name(),n);
    }
    int wrapped(GuiGraphicsExtractor g,String s,int l,int b,int W,int color){
        while(!s.isEmpty()){
            String line=font.plainSubstrByWidth(s,W);
            if(line.length()<s.length()&&line.lastIndexOf(' ')>0)line=line.substring(0,line.lastIndexOf(' '));
            if(line.isEmpty())break;
            text(g,line,l,b,color,W);b+=12;s=s.substring(line.length()).stripLeading();
        }
        return b;
    }
    int levelBar(GuiGraphicsExtractor g,int a,int t,int W,boolean start,Book.Enchant e){
        g.fill(a,t,a+W,t+18,PANEL);
        int r=Math.min(42,(W-60)/5);
        text(g,(start?"From  ":"To  ")+(start?from(e):target(e)),a+5,t+5,TEXT,W-r*5-5);
        int[] changes={-10,-1,1,10,100};
        for(int j=0;j<5;j++){
            int d=changes[j];
            button(g,a+W-r*(5-j),t,r-1,18,d==100?"Max":d>0?"+"+d:""+d,RAISED,d>0?MINT:FAINT,()->setLevel(e,start,d));
        }
        return t+20;
    }
    void calculator(GuiGraphicsExtractor g,int a,int W){
        var e=book(choice);int b=body,start=from(e),end=target(e);
        boolean added=inBuild(choice);var q=known(choice);
        int cost=e.cost(start,end);
        boolean exact=start==e.level()&&e.seen()[end-1];
        if(q!=null&&q.level()==start&&end==start+1&&q.cost()>0){cost=q.cost();exact=true;}
        int budget=prefs.num("budget",130,150),weight=0;long sum=0;
        for(var entry:Book.all)if(inBuild(entry.name())){
            weight+=entry.weight();sum+=plannedCost(entry);
        }
        if(bottom-b>186){
            g.fill(a,b,a+W,b+40,PANEL);
            sprite(g,e,a+5,b+4,32);
            text(g,e.name()+"    /    Tier "+e.tier(),a+44,b+5,TEXT,W-49);
            text(g,e.weight()+" weight    •    "+e.mutations().size()+" mutations",a+44,b+17,FAINT,W-49);
            var set=journal().data.loadouts.get(choice);
            String extra=q!=null?"Quest  "+q.count()+" blocks":set!=null?"Last seen  "+set.used()+" / "+set.level()+" slots":"Reference levels";
            text(g,extra,a+44,b+28,q==null?GOLD:MINT,W-49);b+=43;
        }
        int l=a+6;
        if(section==0){
            b=levelBar(g,a,b,W,true,e);b=levelBar(g,a,b,W,false,e);
            text(g,(exact||cost==0?"":"~")+Book.fmt(cost)+" shards    /    "+(end-start)+(end-start==1?" level":" levels"),l,b+2,GOLD,W-8);
            b+=16;
            if(bottom-b>38){
                int t=b;
                g.enableScissor(a,b,a+W,bottom-20);b-=detailPage*12;
                if(bottom-body<=186){text(g,e.name()+"   /   Tier "+e.tier()+"   /   "+e.weight()+" weight",l,b,MINT,W-12);b+=14;}
                b=wrapped(g,e.description(),l,b,W-12,FAINT)+5;
                for(var stat:e.stats()){
                    String s=stat.name()+"     "+stat.at(start)+(stat.values().length>1?"  >  "+stat.at(end):"");
                    if(stat.name().equalsIgnoreCase("Mutation target")){
                        if(q==null||q.level()!=start)continue;
                        s="Block quest    "+q.count()+"    /    Track";
                    }else if(q!=null&&q.level()==start&&end==start+1&&journal().data.stats.containsKey(stat.name())){
                        s=stat.name()+"     "+journal().data.stats.get(stat.name())+"     /    Synced";
                    }
                    b=wrapped(g,s,l,b,W-12,TEXT)+3;
                }
                b+=3;
                item(g,"amethyst_shard",l,b);
                text(g,"Unlock  "+(e.known()?"":"~")+Book.fmt(e.unlock())+" shards",l+20,b+4,GOLD,W-34);b+=21;
                text(g,"To level 100    ~"+Book.fmt(e.cost(start,100))+" shards",l,b,FAINT,W-12);b+=15;
                if(q!=null&&b>=t&&b+18<=bottom-20)button(g,a,b,W,17,"View block quest",TEAL,MINT,()->tab(8));if(q!=null)b+=20;
                g.disableScissor();detailMax=Math.max(0,(b+detailPage*12-bottom+31)/12);
            }
        }else if(section==1){
            int used=0;
            var set=journal().data.loadouts.get(choice);
            int available=set==null?5:set.level();
            for(var m:e.mutations())if(prefs.values.containsKey("mut."+choice+"."+m.name()))used+=trait(m).cost();
            for(int i=0;i<5;i++){
                int u=l+i*10;g.fill(u,b+3,u+8,b+11,i<used?(i>=available?0xfff08d70:MINT):i<available?OVER:0xff293142);
                if(i>=available&&i>=used)g.fill(u+2,b+6,u+6,b+8,FAINT);
            }
            text(g,"Plan  "+used+"/5"+(set==null?"":"     Equipped  "+set.used()+"/"+available),l+55,b+3,used>available?GOLD:MINT,W-65);
            b+=16;
            if(bottom-b>118){
                String hint=set==null?"Visit the mutation menu to sync your slots.":"Last read "+Journal.age(set.seen())+"   •   Gold marks equipped mutations";
                text(g,hint,l,b,FAINT,W-12);b+=14;
            }
            g.enableScissor(a,b,a+W,bottom-19);int startY=b;b-=detailPage*12;
            int j=0;
            for(var m:e.mutations()){
                var trait=trait(m);
                String k="mut."+choice+"."+m.name();boolean checked=prefs.values.containsKey(k);
                int t=b;
                String title=m.name();
                int height=Math.max(0,Math.min(22,bottom-19-t));
                if(t>=startY&&height>=12){
                    var hit=new Hit(a,t,W,height,()->prefs.set(k,checked?null:"1"));buttons.add(hit);
                    g.fill(a,t,a+W,t+height,hit.at(g.mouseX(),g.mouseY())?OVER:checked?TEAL:RAISED);
                }
                if(trait.equipped())g.fill(a,t,a+2,t+22,GOLD);
                var icon=wf.mutations.artwork.get(choice+"/"+title);
                if(icon!=null)g.item(icon,a+5,t+3);
                else item(g,mutationIcon(m,j),a+5,t+3);
                int right=a+W-7;
                for(int i=0;i<trait.cost();i++){
                    int u=right-i*9;
                    g.fill(u-7,t+7,u,t+14,checked?MINT:0xffbd9df6);g.fill(u-6,t+8,u-3,t+10,TEXT);
                }
                String suffix=(checked?"  +":"")+(trait.equipped()&&W>=204?"   Equipped":"");
                text(g,title+suffix,a+26,t+7,trait.equipped()?GOLD:checked?MINT:TEXT,W-37-trait.cost()*9);
                b=wrapped(g,trait.cost()+(trait.cost()==1?" slot   ":" slots   ")+trait.effect(),a+7,b+26,W-14,FAINT)+6;j++;
            }
            g.disableScissor();detailMax=Math.max(0,(b+detailPage*12-bottom+30)/12);
        }else{
            text(g,weight+" / "+budget+" weight",l,b+4,weight>budget?GOLD:MINT,W-76);
            button(g,a+W-68,b,68,16,"Cap "+budget,RAISED,GOLD,()->prefs.set("budget",budget==130?140:budget==140?150:130));b+=21;
            text(g,"~"+Book.fmt(sum)+" shards • upgrades",l,b,GOLD,W-10);b+=15;
            g.enableScissor(a,b,a+W,bottom-20);b-=detailPage*12;
            for(var z:Book.all)if(inBuild(z.name())){
                sprite(g,z,l,b+1,16);b=wrapped(g,z.name()+"    "+from(z)+" > "+target(z)+"    /    "+Book.fmt(plannedCost(z)),l+23,b+5,W-36,TEXT)+6;
            }
            if(weight==0)wrapped(g,"Select an enchant and add it to your plan.",l,b,W-12,FAINT);
            g.disableScissor();detailMax=Math.max(0,(b+detailPage*12-bottom+31)/12);
        }
        if(section==0&&bottom-body<=94)detailMax=0;
        pageBar(g,a,W,added?"Remove from build":"Add to build",()->prefs.set("plan."+choice,added?null:"1"));
    }
    MutationReader.Trait trait(Book.Mutation m){
        var set=journal().data.loadouts.get(choice);
        if(set!=null&&set.traits().containsKey(m.name()))return set.traits().get(m.name());
        return new MutationReader.Trait(m.cost(),m.effect(),false);
    }
    String mutationIcon(Book.Mutation m,int index){
        String name=m.name().toLowerCase(Locale.ROOT);
        if(name.contains("enrich"))return "amethyst_shard";
        if(name.contains("fortun"))return "emerald";
        if(name.contains("echo"))return "echo_shard";
        if(name.contains("crystal"))return "end_crystal";
        if(name.contains("charm"))return "totem_of_undying";
        return switch(index){case 0->"gold_nugget";case 1->"prismarine_crystals";case 2->"blaze_powder";case 3->"ender_eye";default->"nether_star";};
    }
    int detailMax;
    void pageBar(GuiGraphicsExtractor g,int a,int W,String label,Runnable run){
        button(g,a,bottom-16,W-48,16,label,TEAL,MINT,run);
        button(g,a+W-46,bottom-16,22,16,"^",RAISED,FAINT,()->detail(-3));
        button(g,a+W-22,bottom-16,22,16,"v",RAISED,FAINT,()->detail(3));
    }
    void detail(int delta){detailPage=Math.clamp(detailPage+delta,0,detailMax);}
    void tracker(GuiGraphicsExtractor g){
        var q=journal().data.quest;
        int a=x+5,W=w-10,t=body;
        switcher(g,a,t,W,18,"Mutation progress overlay","mutationHud");t+=22;
        if(q!=null){
            g.fill(a,t,a+W,t+42,PANEL);
            sprite(g,book(q.name()),a+6,t+5,21);
            text(g,q.name()+"   /   Level "+q.level()+" > "+(q.level()+1)+(q.cost()>0?"   /   "+Book.fmt(q.cost())+" shards":""),a+33,t+5,MINT,W-38);
            text(g,q.count()+" blocks    •    "+(q.ready()?(q.local()==0?"Block goal met":"Check goal in Upgrades"):(q.goal()-q.total())+" left"),a+33,t+18,TEXT,W-38);
            g.fill(a+7,t+32,a+W-7,t+35,RAISED);g.fill(a+7,t+32,a+7+(int)((W-14)*(double)q.total()/q.goal()),t+35,GOLD);
            t+=47;
            text(g,"Server "+Book.fmt(q.progress())+"   /   "+Journal.age(q.synced())+"    +    "+q.local()+" local breaks",a+5,t,FAINT,W-12);t+=14;
            button(g,a,bottom-16,W/2-1,16,"View in calculator",TEAL,MINT,()->{tab(7);choose(q.name());offset=Math.clamp(options.indexOf(q.name()),0,Math.max(0,options.size()-rows));});
            button(g,a+W/2+1,bottom-16,W/2-1,16,"Stop tracking",PANEL,GOLD,()->{journal().data.quest=null;journal().dirty=true;journal().until=0;});
        }else{
            text(g,"No block quest recorded",a+4,t+3,GOLD,W-12);t+=19;
        }
        if(t+14<bottom-17){
            g.enableScissor(a,t,a+W,bottom-17);
            t=wrapped(g,"Sync with /enchants  >  select your enchant  >  Modify  >  Upgrades.",a+5,t,W-12,TEXT)+6;
            wrapped(g,"Tracks the last block quest viewed. ~ counts local pickaxe breaks. Reopen Upgrades to confirm server credit, especially after area effects or an upgrade.",a+5,t,W-12,FAINT);
            g.disableScissor();
        }
    }
    void market(GuiGraphicsExtractor g,int a,int W){
        var d=journal().data;var offers=groups.get(choice);
        var stats=offers.stream().filter(o->!o.own()).mapToDouble(Journal.Offer::unit).summaryStatistics();
        int b=body;
        String summary=marketFilter==2?offers.size()+" personal listings":stats.getCount()==0?"No public asks":"Avg "+Book.price(stats.getAverage())+"   /   Low "+Book.price(stats.getMin())+"   /   "+stats.getCount()+" asks";
        g.fill(a,b,a+W,b+30,PANEL);text(g,choice+"    •    7 days",a+5,b+4,MINT,W-10);
        text(g,summary,a+5,b+17,GOLD,W-10);b+=34;
        if(bottom-b>154&&stats.getCount()>1){
            var recent=offers.stream().filter(o->!o.own()).limit(60).toList();
            double max=stats.getMax(),min=stats.getMin();
            g.fill(a,b,a+W,b+41,PANEL);
            for(int i=0;i<recent.size();i++){
                var r=recent.get(recent.size()-i-1);int width=W-12;
                int u=a+6+i*width/recent.size(),v=a+6+(i+1)*width/recent.size();
                int ht=max==min?15:(int)Math.round(25*(r.unit()-min)/(max-min))+5;
                g.fill(u,b+36-ht,Math.max(u+1,v-1),b+36,r.unit()<=stats.getAverage()?MINT:GOLD);
            }
            b+=45;
            text(g,"Recent asks   •   Latest on right   /   High "+Book.price(max),a+5,b,FAINT,W-10);b+=14;
        }
        if(bottom-b>96){
            text(g,marketFilter==2?"Last status shown by the server": "Per item   /   Public asks only   /   Full scans clear your AH search",a+5,b,FAINT,W-10);b+=15;
        }
        int end=bottom-35;
        g.enableScissor(a,b,a+W,end);
        int first=Math.min(detailPage,Math.max(0,offers.size()-1));
        for(int i=first;i<offers.size()&&b<end;i++,b+=19){
            var o=offers.get(i);
            g.fill(a,b,a+W,b+17,(i-first)%2==0?PANEL:BG);
            String title=Book.price(o.unit())+" each   x"+o.quantity();
            if(W>320)title+="    /    "+Book.fmt(o.total())+" total";
            String tail=(o.own()?"Yours • "+o.state():"Seen")+"  "+Journal.age(o.seen());
            int tw=font.width(tail);
            text(g,title,a+5,b+5,o.unit()<=d.limits.getOrDefault(choice,-1d)?MINT:TEXT,W-tw-15);
            text(g,tail,a+W-tw-6,b+5,o.own()?GOLD:FAINT,tw);
        }
        detailMax=Math.max(0,offers.size()-1);g.disableScissor();
        String alert=d.limits.containsKey(choice)?"Watching <= "+Book.price(d.limits.get(choice))+" each":"Set max price per item";
        text(g,feedback.isEmpty()?alert:feedback,a+4,bottom-30,GOLD,W-50);
        button(g,a+W-46,bottom-33,22,14,"^",RAISED,FAINT,()->detail(-1));
        button(g,a+W-22,bottom-33,22,14,"v",RAISED,FAINT,()->detail(1));
        g.fill(a,bottom-17,a+W-99,bottom,RAISED);
        button(g,a+W-97,bottom-17,54,17,"Watch",MINT,BG,()->{
            try{
                double value=Double.parseDouble(limitBox.getValue().replace(",",""));
                if(value<=0||!Double.isFinite(value)||value>1e16)throw new NumberFormatException();
                journal().limit(choice,value);feedback="";
                if(stats.getCount()>0&&stats.getMin()<=value)journal().notify("AH • "+choice+" seen at "+Book.price(stats.getMin())+" each");
            }catch(NumberFormatException ex){feedback="Enter a positive price";}
        });
        button(g,a+W-41,bottom-17,41,17,"Off",PANEL,GOLD,()->{journal().limit(choice,0);limitBox.setValue("");feedback="";});
    }
    void blocks(GuiGraphicsExtractor g,int a,int W){
        var p=selected;int b=top(),end=bottom-43;
        g.fill(a,b,a+W,end,PANEL);
        int cols=Math.clamp(W/160,1,4),cw=(W-8)/cols;
        int gap=end-b>108?44:20;
        int per=cols*Math.max(1,(end-b-gap-3)/23);
        int pages=Math.max(1,(p.blocks().size()+per-1)/per);
        blockPage=Math.min(blockPage,pages-1);
        text(g,p.blocks().size()+" block types",a+6,b+5,MINT,W-60);
        if(pages>1)button(g,a+W-56,b+2,54,15,(blockPage+1)+"/"+pages+"  >",TEAL,MINT,()->blockPage=(blockPage+1)%pages);
        if(gap>20){
            String timer="";
            for(var m:prefs.mines)if(p.name().equalsIgnoreCase(m.name()))timer="   /   ~ "+prefs.reading(m,System.currentTimeMillis()/1000).text();
            text(g,p.type()+timer+"   /   Closest flight • "+wf.atlas.nearestFlight(p.p()).name(),a+6,b+18,TEXT,W-12);
            text(g,"Click a block to find other mines",a+6,b+30,FAINT,W-12);
        }
        b+=gap;
        if(p.blocks().isEmpty())text(g,"No published block list",a+6,b+5,GOLD,W-12);
        for(int i=0;i<per&&i+blockPage*per<p.blocks().size();i++){
            String block=p.blocks().get(i+blockPage*per);int u=a+4+cw*(i%cols),v=b+23*(i/cols);
            var item=icons.computeIfAbsent(block,k->{
                var id=net.minecraft.resources.Identifier.withDefaultNamespace(k.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+","_"));
                return net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(id).orElse(net.minecraft.world.item.Items.AMETHYST_SHARD).getDefaultInstance();
            });
            Hit hit=new Hit(u,v,cw-2,21,()->{query=block;offset=0;selected=null;blockPage=0;rebuildWidgets();});buttons.add(hit);
            g.fill(u,v,u+cw-2,v+21,hit.at(g.mouseX(),g.mouseY())?OVER:RAISED);
            g.item(item,u+3,v+2);text(g,block,u+24,v+6,TEXT,cw-28);
        }
        int mapTop=b+Math.max(1,(p.blocks().size()+cols-1)/cols)*23+5;
        if(end-mapTop>=100){
            if(!manualCamera){
                cx=view().u(p.p());cz=view().v(p.p());
                zoom=Math.clamp(Math.min(W,end-mapTop)/180.,.4,3.0);
            }
            chart=new Chart(a,mapTop,W,end-mapTop,cx,cz,zoom,view(),wf.survey.detail);
            chart.paint(g,wf,p,list,false,null);
            button(g,a+W-56,mapTop+5,50,16,"Center",BG,MINT,()->manualCamera=false);
        }
    }

}
