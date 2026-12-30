package wayfinder;
import static wayfinder.Theme.palette;

import java.util.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import wayfinder.Atlas.*;

final class Menu extends Screen {
    static final int[] ORDER={2,7,9,4,5};
    static final String[] GROUPS={"Map","Enchants","Market","Timers","Settings"};
    static final String[] NAV={"filled_map","enchanted_book","gold_ingot","bell","comparator"};
    static final String[] PLANNER={"Levels","Mutations","Build","Progress"};
    static final String[] MARKETS={"Prices","Watchlist","My listings","Below vendor","Price dips","Sales"};
    static final String[] SHORT_MARKETS={"Prices","Watch","Mine","Vendor","Dips","Sales"};
    int marketFilter,trendRange;
    enum SettingPage {
        MAP("Map & HUD","map","Style, layout, terrain and collectibles"),
        CODEX("Codex","bookshelf","Inventory browser, width and shortcuts"),
        STATS("Stats","experience_bottle","XP, shards, gems and prediction window"),
        MUTATIONS("Mutations","enchanted_book","Upgrade progress and confirmation"),
        ECHO("Echo","echo_shard","Echo Mine direction and countdown"),
        MARKET("Market","gold_ingot","Auction history, alerts and profit limits"),
        FUN("Fun","firework_rocket","Local chat filters"),
        DEV("Dev","redstone","Preview watchlist and vendor alerts");
        static final SettingPage[] ALL=values();
        final String label,icon,hint;
        SettingPage(String label,String icon,String hint){this.label=label;this.icon=icon;this.hint=hint;}
    }
    // The selector and content share a layout with the editable profit field.
    // Compact tabs keep their positions when switching sections.
    record SettingsGrid(int left,int top,int span,int room){
        int side(){return span>=444&&room>=176?Math.clamp(span/4,114,166):0;}
        int contentX(){return left+(side()==0?0:side()+8);}
        int contentY(){return top+(side()==0?24:0);}
        int half(){return (span-(contentX()-left)-2)/2;}
        int row(int count){return Math.min(35,(room-(contentY()-top)-15)/count);}
        int heading(){return room>=216?15:4;}
        int pitch(){return Math.min(36,(room-3*heading())/SettingPage.ALL.length);}
        int navY(int i){return side()==0?top:top+pitch()*i+heading()*(i<2?1:i<6?2:3);}
        int navX(int i){return side()>0?left:left+78+(span-78)*i/SettingPage.ALL.length;}
        int navWidth(int i){return side()>0?side():navX(i+1)-navX(i)-2;}
        int navHeight(){return side()>0?pitch()-2:20;}
        int profitX(){return contentX()+half()+8;}
        int profitY(){return contentY()+4*row(8)+(row(8)-10)/2;}
    }
    SettingPage settingsPage=SettingPage.MAP;
    SettingsGrid grid;
    EditBox profitBox;
    boolean invalidProfit;
    double targetZoom,anchorX,anchorY;
    long zoomTick;
    int group(){return switch(tab){case 7,8->7;default->tab;};}
    static final net.minecraft.resources.Identifier SHEET=Chart.texture("enchants");
    boolean inMap(){return tab==2;}
    static void sprite(GuiGraphicsExtractor g,Book.Enchant e,int a,int b,int size){
        int id=e.icon(),u=(int)Math.round(41.5+48.24*(id%11)),v=(int)Math.round(42+48.16*(id/11));
        g.fill(a-1,b-1,a+size+1,b+size+1,e.tier()==1?0xff5eafa7:e.tier()==2?0xff8a77ce:0xffdca061);
        g.blit(SHEET,a,b,a+size,b+size,u/593f,(u+40)/593f,v/368f,(v+40)/368f);
    }
    void item(GuiGraphicsExtractor g,String name,int x,int y){
        var icon=icons.computeIfAbsent(name,k->net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(
          net.minecraft.resources.Identifier.withDefaultNamespace(k)).orElse(net.minecraft.world.item.Items.AMETHYST_SHARD).getDefaultInstance());
        g.item(icon,x,y);
    }
    boolean wideStyle(){return Obsidian.wide(width,height);}
    boolean floatingMap(){return inMap()&&wideStyle()&&!expanded;}
    boolean drawer;
    EditBox mapSearch;
    int dockWidth(){return Obsidian.dockWidth(width);}
    boolean covered(double u,double v){
        if(u>=x&&u<x+rail+10&&v>=5&&v<(drawer?bottom+4:49))return true;
        if(selected!=null&&Math.abs(u-width/2.)<dockWidth()/2.+2&&v>=height-51)return true;
        if(details&&u>=x&&u<width-63&&v>=49&&v<bottom)return true;
        for(var hit:buttons)if(hit.at(u,v))return true;
        return false;
    }
    void toolRail(GuiGraphicsExtractor g){
        int l=Obsidian.RAIL_LEFT,t=Obsidian.railTop(height);
        Obsidian.frame(g,l-3,t-3,31,144,palette.bg);
        buttons.add(new Hit(l-3,t-3,31,144,()->{}));
        for(int i=0;i<ORDER.length;i++){
            int id=ORDER[i],b=t+Obsidian.RAIL_STEP*i;
            boolean active=group()==id;
            button(g,l,b,Obsidian.RAIL_SIZE,Obsidian.RAIL_SIZE,"",active?palette.selected:palette.panel,palette.text,()->{
                if(!active)tab(id);
                else if(inMap()){drawer=!drawer;details=false;}
            });
            if(i==4)Obsidian.gear(g,l+8,b+8);
            else item(g,NAV[i],l+5,b+5);
            if(g.mouseX()>=l&&g.mouseX()<l+Obsidian.RAIL_SIZE&&g.mouseY()>=b&&g.mouseY()<b+Obsidian.RAIL_SIZE)tip=GROUPS[i];
        }
    }
    void openAtlas(GuiGraphicsExtractor g){
        chart=new Chart(0,0,width,height,cx,cz,zoom,view(),wf.survey.detail);
        chart.paint(g,wf,selected,list,false,preview);
        g.nextStratum();
        toolRail(g);
        int a=x+5;
        if(drawer)Obsidian.frame(g,x,5,rail+10,bottom-1,palette.bg);
        Obsidian.panel(g,a,8,rail-22,20,palette.bg,0xff8c7ca4);
        button(g,a+rail-20,8,20,20,drawer?"-":"+",palette.panel,palette.text,()->{drawer=!drawer;details=false;});
        String[] labels={"All","Mines","Skulls "+wf.skulls.stream().filter(wf::found).count()+"/30","Places"};
        int[] order={0,2,1,3},edges={0,15,37,69,90};
        for(int i=0;i<4;i++){
            int k=order[i],u=a+edges[i]*rail/100,v=a+edges[i+1]*rail/100;
            String label=i==2&&font.width(labels[i])>v-u-6?"Skulls":labels[i];
            button(g,u,30,v-u-2,17,label,layer==k?palette.selected:palette.panel,layer==k?palette.accent:palette.text,()->{
                if(layer==k){drawer=!drawer;details=false;setFocused(null);return;}
                layer=k;drawer=true;cancelPlan();query="";offset=0;selected=null;details=false;rebuildWidgets();
            });
        }
        button(g,a+rail*9/10,30,rail-rail*9/10,17,"",palette.panel,palette.text,()->{
            prefs.toggle("skullsVisible");wf.checkTarget();if(wf.hidden(selected))cancelPlan();
        });
        eyeIcon(g,a+rail*95/100,38,prefs.on("skullsVisible"));
        if(drawer)directory(g);
        int end=width-9;
        button(g,end-19,8,19,18,"X",palette.panel,palette.text,this::onClose);
        if(wf.dest!=null)button(g,end-121,8,63,18,"Stop route",palette.raised,palette.gold,wf::stop);
        if(wf.queued!=null)button(g,end-201,8,78,18,"Skip start",palette.raised,palette.gold,()->{wf.launch(wf.queued);onClose();});
        if(from!=null)originChip(g,end-144,32,144,17);
        int v=height/2-60;
        button(g,end-26,v,26,22,"+",palette.panel,palette.text,()->zoom(1.5));
        button(g,end-26,v+24,26,22,"-",palette.panel,palette.text,()->zoom(1/1.5));
        button(g,end-37,v+50,37,18,view().tilted()?"2.5D":"Flat",palette.panel,palette.accent,()->{prefs.toggle("relief");fit();});
        button(g,end-37,v+71,37,18,"World",palette.panel,palette.text,this::worldView);
        button(g,end-37,v+92,37,18,"Fit",palette.panel,palette.text,this::fit);
        if(selected!=null){
            button(g,end-46,v+113,46,18,"Inspect",palette.panel,palette.text,()->{
                targetZoom=0;manualCamera=true;drawer=details=false;
                cx=view().u(selected.p());cz=view().v(selected.p());zoom=Math.clamp(height/58.,3.,7.);
            });
            if(details&&Routes.mine(selected)){
                Obsidian.frame(g,x,49,width-x-63,bottom-49,palette.bg);
                blocks(g,x+4,width-x-71);
            }
            destinationDock(g);
        }
        if(!drag&&!covered(g.mouseX(),g.mouseY())){
            var hover=chart.hit(g.mouseX(),g.mouseY(),list,wf,selected);
            if(hover!=null)tip=hover.label()+"   /   Right-click for route";
        }
    }
    net.minecraft.world.item.ItemStack blockIcon(String block){
        return icons.computeIfAbsent(block,k->{
            var id=net.minecraft.resources.Identifier.withDefaultNamespace(k.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+","_"));
            return net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(id).orElse(net.minecraft.world.item.Items.AMETHYST_SHARD).getDefaultInstance();
        });
    }
    net.minecraft.world.item.ItemStack mineIcon(Place p){
        var cached=mineIcons.get(p.id());
        if(cached!=null)return cached;
        if(Deadlands.pit(p))return blockIcon("Iron Sword");
        String block=p.blocks().getLast();
        String name=p.name().toLowerCase(Locale.ROOT);
        for(String material:p.blocks()){
            String key=material.toLowerCase(Locale.ROOT).split(" ",2)[0];
            if(key.length()>=4&&name.contains(key)){block=material;break;}
        }
        var icon=blockIcon(block);
        mineIcons.put(p.id(),icon);
        return icon;
    }
    void destinationDock(GuiGraphicsExtractor g){
        Place p=selected;
        int d=dockWidth(),a=(width-d)/2,b=height-49;
        Obsidian.frame(g,a,b,d,42,palette.bg);
        Obsidian.panel(g,a+5,b+5,32,32,palette.selected,0xffa471bf);
        boolean mine=Routes.mine(p);
        if(!wf.mobArt(g,p,a+8,b+8,26)){
            if(mine&&!p.blocks().isEmpty()){
                g.pose().pushMatrix();g.pose().translate(a+9,b+9);g.pose().scale(1.5f,1.5f);
                g.item(mineIcon(p),0,0);g.pose().popMatrix();
            }else Chart.icon(g,chart.symbol(p),a+21,b+21,22);
        }
        var layout=new Obsidian.Dock(d,preview!=null||mine);
        int left=a+layout.textLeft(),end=a+layout.textRight();
        String dist=Math.round((from==null?Wayfinder.here(minecraft):from.p()).dist(p.p()))+" m";
        String label=MapIndex.skull(p)?"Skull "+p.name():p.name();
        int max=layout.titleLimit(font.width(dist));
        if(font.width(label)>max)label=font.plainSubstrByWidth(label,max-font.width("…"))+"…";
        text(g,label,left,b+8,palette.text,max);
        int dx=a+layout.distanceX(font.width(label));
        g.fill(dx-8,b+8,dx-7,b+16,palette.hover);
        text(g,dist,dx,b+8,palette.accent,end-dx);
        if(preview!=null)text(g,preview.caption()+"  /  From "+Routes.shortName(from),left,b+24,palette.accent,end-left);
        else if(Deadlands.pit(p))text(g,Deadlands.rotation(wf.second)+"  /  PvP • P5",left,b+24,palette.gold,end-left);
        else if(mine&&!p.blocks().isEmpty()){
            int n=Math.min(p.blocks().size(),Math.min(6,(end-left-22)/18));
            for(int i=0;i<n;i++){
                String name=p.blocks().get(i);int u=left+i*18;
                g.item(blockIcon(name),u,b+20);
                if(g.mouseX()>=u&&g.mouseX()<u+18&&g.mouseY()>=b+19&&g.mouseY()<b+38)tip=name;
            }
            if(n<p.blocks().size())text(g,"+"+(p.blocks().size()-n),left+n*18+3,b+24,palette.muted,end-left-n*18-3);
        }else text(g,p.p().coords()+"  /  "+p.type(),left,b+24,palette.muted,end-left);
        if(g.mouseY()>=b&&g.mouseY()<b+42&&g.mouseX()>=a&&g.mouseX()<end&&tip.isEmpty())tip=p.label()+"   "+p.p().coords();
        int secondary=a+layout.actions(),primary=a+layout.primary();
        if(preview!=null)button(g,secondary,b+9,58,24,"Clear",palette.panel,palette.muted,()->{cancelPlan();fit();});
        else if(mine)button(g,secondary,b+9,58,24,details?"Map":"Blocks",palette.panel,palette.accent,()->{details=!details;drawer=false;blockPage=0;});
        if(wf.hidden(p))button(g,primary,b+9,88,24,"Show pin",palette.selected,palette.text,()->{
            if(!prefs.on("skullsVisible"))prefs.set("skullsVisible",true);
            if(wf.hidden(p))wf.eye(p);
        });
        else button(g,primary,b+9,88,24,"Navigate",palette.primary,palette.text,this::beginRoute);
    }
    void navigation(GuiGraphicsExtractor g){
        if(wideStyle())toolRail(g);
        else for(int i=0;i<ORDER.length;i++){
            int id=ORDER[i],a=x+5+(w-8)*i/ORDER.length,b=x+5+(w-8)*(i+1)/ORDER.length,t=y+23;
            boolean active=id==group();
            String title=GROUPS[i];
            if(font.width(title)>b-a-6)title=switch(id){case 7->"Gear";case 5->"Setup";default->title;};
            boolean showIcon=b-a>font.width(title)+26;
            button(g,a,t,b-a-2,19,showIcon?"":title,active?palette.selected:palette.panel,active?palette.accent:palette.muted,()->{
                if(group()==id)return;
                tab(id);
            });
            if(showIcon){
                int l=a+(b-a-font.width(title)-20)/2;
                item(g,NAV[i],l,t+1);text(g,title,l+20,t+6,active?palette.accent:palette.text,b-l-22);
            }
            if(active)g.fill(a,t+(palette==Theme.CLASSIC?18:17),b-2,t+19,palette.primary);
        }
        if(inMap()){layers(g);return;}
        int n=switch(group()){case 9->MARKETS.length;case 7->PLANNER.length;default->0;};
        for(int i=0;i<n;i++){
            int k=i,l=x+5+(w-8)*i/n,r=x+5+(w-8)*(i+1)/n;
            int id=switch(group()){case 7->i==3?8:7;default->9;};
            String label=group()==7?PLANNER[i]:MARKETS[i];
            if(id==9&&font.width(label)>r-l-8)label=SHORT_MARKETS[i];
            boolean active=id==tab&&(id!=7||section==i)&&(id!=9||marketFilter==i);
            button(g,l,y+(wideStyle()?33:45),r-l-2,wideStyle()?20:15,label,active?(wideStyle()?palette.selected:palette.raised):palette.bg,active?(wideStyle()?palette.text:palette.gold):palette.muted,()->{
                if(active)return;
                if(id==9){marketFilter=k;offset=detailPage=0;toolsFilter();}
                else if(id==7){if(tab!=7)tab(7);section=k;detailPage=0;}
                else{tab(id);}
            });
        }
        if(tab==9){
            int left=x+5,t=y+(wideStyle()?57:63),cap=w>480?98:66;
            action(g,left,t,86,16,"gold_ingot","Open AH",palette.selected,palette.accent,()->openServerMenu("ah"));
            info(g,left+97,t+8,AH_HELP);
            text(g,w>=450?"Prices from pages you visit":"Manual browsing",left+112,t+4,palette.muted,w-128-cap);
            button(g,x+w-cap-5,t,cap,16,cap>70?"Market settings":"Settings",palette.raised,palette.text,()->{tab(5);settingsPage=SettingPage.MARKET;});
        }
    }
    int layer;
    String tip="";
    void eyeIcon(GuiGraphicsExtractor g,int x,int y,boolean show){
        int c=show?palette.accent:palette.muted;
        for(int i=-5;i<=5;i++){
            int h=3-Math.abs(i)*3/5;
            g.fill(x+i,y-h,x+i+1,y-h+1,c);g.fill(x+i,y+h,x+i+1,y+h+1,c);
        }
        if(show)g.fill(x-1,y-1,x+2,y+2,c);
        else for(int i=-5;i<=5;i++)g.fill(x+i,y+i-1,x+i+1,y+i+1,palette.gold);
    }
    void layers(GuiGraphicsExtractor g){
        int a=x+5,b=y+45,available=w-10,side=from==null?0:Math.min(146,available/4);
        int right=a+available-side-20;
        int units=right-a;
        int[] edges={0,16,52,75,100};
        for(int i=0;i<4;i++){
            int k=i,l=a+units*edges[i]/100,r=a+units*edges[i+1]/100;
            String name=MapIndex.names[i];
            if(i==1&&r-l<font.width(name)+6)name="Skulls";
            if(i==1&&r-l>132)name+="   "+wf.skulls.stream().filter(wf::found).count()+"/30";
            button(g,l,b,r-l-2,15,name,layer==i?palette.selected:palette.panel,layer==i?palette.accent:palette.muted,()->{
                layer=k;cancelPlan();query="";offset=0;selected=null;details=false;chart=null;rebuildWidgets();
            });
        }
        button(g,right,b,17,15,"",palette.raised,palette.text,()->{prefs.toggle("skullsVisible");wf.checkTarget();if(wf.hidden(selected))cancelPlan();});
        eyeIcon(g,right+8,b+7,prefs.on("skullsVisible"));
        if(g.mouseX()>=right&&g.mouseX()<right+17&&g.mouseY()>=b&&g.mouseY()<b+15)tip=prefs.on("skullsVisible")?"Hide all collectible pins":"Show collectible pins";
        if(from!=null)originChip(g,right+20,b,side,15);
    }
    void originChip(GuiGraphicsExtractor g,int l,int t,int width,int height){
        String title="From "+Routes.shortName(from);
        button(g,l,t,width,height,"",palette.panel,palette.gold,()->{
            from=null;
            if(preview!=null)plan();else fit();
        });
        text(g,title,l+6,t+(height-8)/2,palette.gold,width-24);
        text(g,"x",l+width-12,t+(height-8)/2,palette.text,9);
        if(g.mouseX()>=l&&g.mouseX()<l+width&&g.mouseY()>=t&&g.mouseY()<t+height)
            tip="Clear start at "+from.name()+" and route from your position";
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
    final MapIndex.Sidebar sidebar=new MapIndex.Sidebar();
    void reveal(Place p){
        if(p!=null&&sidebar.grouped&&sidebar.folded.remove(MapIndex.Section.of(p)))sidebar.build(list,true);
        offset=Math.min(sidebar.locate(p),sidebar.limit(rows));
    }
    void heading(GuiGraphicsExtractor g,int a,int b,MapIndex.Row line){
        var category=line.section();
        boolean folded=sidebar.folded.contains(category);
        var h=new Hit(a,b,rail,row-1,()->{
            if(!sidebar.folded.add(category))sidebar.folded.remove(category);
            sidebar.build(list,true);
            offset=Math.min(sidebar.headers.get(category),sidebar.limit(rows));
        });
        buttons.add(h);
        boolean over=h.at(g.mouseX(),g.mouseY());
        if(over)tip=(folded?"Expand ":"Collapse ")+category.title;
        Obsidian.button(g,a,b,rail,row-1,palette.raised,over);
        int mid=b+row/2;
        for(int i=0;i<4;i++){
            int dy=Math.abs(3-i*2);
            if(folded)g.fill(a+8+i,mid-3+i,a+9+i,mid+4-i,palette.accent);
            else g.fill(a+6+2*i,mid-dy/2,a+8+2*i,mid-dy/2+2,palette.accent);
        }
        String n=""+line.count();int r=a+rail-6-font.width(n);
        text(g,category.title,a+19,mid-4,palette.accent,r-a-24);
        text(g,n,r,mid-4,palette.muted,rail);
    }
    Place selected;
    Place from;
    boolean sync;
    Routes.Preview preview;
    Walk walkPreview;
    final MarketList marketList=new MarketList();
    @Override public void tick(){
        super.tick();
        if(tab==9&&wf.journal!=null&&(marketList.marketHistory!=wf.journal.data.history||marketList.marketReceipts!=wf.journal.data.receipts||
                System.currentTimeMillis()/1000>=marketList.marketRefresh)){
            String before=choice,typed=limitBox==null?null:limitBox.getValue();
            int page=detailPage,oldIndex=options.indexOf(before);
            toolsFilter();series=null;
            if(Objects.equals(before,choice)){
                if(typed!=null)limitBox.setValue(typed);
                int count=receiptsSelected()?marketList.receipts.size():groups.getOrDefault(choice,List.of()).size();
                detailPage=Math.min(page,Math.max(0,count-1));
                scroll(oldIndex<0?0:options.indexOf(choice)-oldIndex);
            }else offset=0;
        }
        if(walkPreview==null||preview==null||selected==null||!wf.active||minecraft.player==null||minecraft.level!=wf.world)return;
        long limit=System.nanoTime()+650000;
        do{
            if(!walkPreview.advance(wf::cell,8))continue;
            var steps=walkPreview.path();
            boolean complete=walkPreview.reached;walkPreview=null;
            Point end=steps.getLast().surface(wf::cell);
            if(complete&&steps.size()>1&&Routes.arrived(end,selected)&&
                    Walk.checkedPrefix(wf::cell,steps,steps.size())==steps){
                var path=steps.stream().map(step->step.surface(wf::cell)).toList();
                preview=new Routes.Preview(preview.from(),path,false,"Local walk  /  "+(path.size()-1)+" steps",true);
                if(!manualCamera&&!drag)frameRoute();
            }else due=System.nanoTime();
            return;
        }while(System.nanoTime()<limit);
    }
    long due;
    int top(){return body;}
    void cancelPlan(){walkPreview=null;wf.cancelPreview();due=0;preview=null;}
    void setFrom(Place p){cancelPlan();from=p;details=false;fit();}
    void route(Place p){
        if(p==null||wf.hidden(p))return;
        if(p==from)from=null;
        drawer=false;selected=p;details=false;blockPage=0;
        if(list.contains(p))reveal(p);
        plan();
    }
    void plan(){
        walkPreview=null;wf.cancelPreview();due=0;preview=null;manualCamera=false;
        if(selected!=null){
            Point origin=from==null?Wayfinder.here(minecraft):from.p();
            preview=new Routes.Preview(origin,List.of(),false,"Planning…");
            if(from==null&&origin.dist(selected.p())<=Walk.DIRECT&&wf.world!=null)
                walkPreview=new Walk(origin,selected.p(),wf::cell);
            else due=System.nanoTime()+60_000_000L;
        }
        fit();
    }
    void beginRoute(){
        if(selected==null||wf.hidden(selected))return;
        wf.begin(new Routes.Trip(from==selected?null:from,selected));onClose();
    }
    boolean expanded;
    Relief view(){return Relief.view(prefs.on("relief"));}
    int mapW(){return floatingMap()?width:expanded?width-12:w-rail-15;}
    int mapH(){return floatingMap()?height:expanded?height-40:bottom-top()-42;}
    void camera(Relief.Bounds frame){
        targetZoom=0;cx=frame.centerX();cz=frame.centerY();zoom=frame.scale(mapW(),mapH());
        if(floatingMap()){
            zoom=frame.scale(width-108,height-114);
            cz+=5/zoom;
        }else if(mapH()<100)cz-=4/zoom;
    }
    void frameRoute(){
        var frame=new Relief.Bounds(view());
        frame.add(preview.from());frame.add(selected.p());
        for(Point v:preview.path())frame.add(v);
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
        chart.paint(g,wf,selected,list,false,preview);
        int size=wide>=220?49:31;
        int end=r-4;
        button(g,end-size,t+4,size,15,expanded?"Back":size>34?"Expand":"Full",palette.color(0xef0b1d29,palette.panel),palette.accent,this::expand);
        end-=size+2;
        button(g,end-25,t+4,25,15,"Fit",palette.color(0xe80b1d29,palette.panel),palette.text,this::fit);
        end-=27;
        button(g,end-39,t+4,39,15,"World",palette.color(0xe80b1d29,palette.panel),palette.text,this::worldView);
        end-=41;
        button(g,end-31,t+4,31,15,view().tilted()?"2.5D":"Flat",palette.color(0xe80b1d29,palette.panel),palette.gold,()->{prefs.toggle("relief");fit();});
        if(wide>242&&selected!=null)button(g,r-92,b-20,51,16,"Inspect",palette.color(0xea0b1d29,palette.panel),palette.gold,()->{
            targetZoom=0;manualCamera=true;cx=view().u(selected.p());cz=view().v(selected.p());zoom=Math.clamp(Math.min(wide,high)/58.,3.,7.);
        });
        button(g,r-39,b-20,16,16,"-",palette.color(0xea0b1d29,palette.panel),palette.text,()->zoom(1/1.5));
        button(g,r-21,b-20,17,16,"+",palette.color(0xea0b1d29,palette.panel),palette.accent,()->zoom(1.5));
        if(high>115&&wide>200){
            String hint=preview==null?"Right-click for route":preview.caption();
            if(wide>410)hint+="   /   "+chart.resolution();
            hint=font.plainSubstrByWidth(hint,wide-117);
            int tw=font.width(hint);
            g.fill(l+5,b-19,l+tw+17,b-5,palette.color(0xdb0b1c2b,palette.panel));
            g.fill(l+5,b-19,l+7,b-5,palette.gold);
            text(g,hint,l+11,b-16,palette.text,tw);
        }
        if(!drag&&chart.inside(g.mouseX(),g.mouseY())&&g.mouseY()>t+24&&g.mouseY()<b-22){
            var hover=chart.hit(g.mouseX(),g.mouseY(),list,wf,selected);
            if(hover!=null&&hover!=selected){
                String s=font.plainSubstrByWidth(hover.label(),wide-20);
                int tw=font.width(s),a=Math.clamp(g.mouseX()-tw/2,l+6,r-tw-6),v=g.mouseY()-17;
                g.fill(a-4,v-3,a+tw+4,v+11,palette.color(0xfa0b1924,palette.panel));text(g,s,a,v,palette.gold,tw);
            }
        }
    }
    void bigMap(GuiGraphicsExtractor g){
        g.fill(0,0,width,height,palette.bg);
        map(g,6,6);
        int b=height-23;
        if(selected==null){text(g,"No matches",12,b,palette.muted,width-80);return;}
        int cap=width-126;
        text(g,selected.label(),12,b-4,palette.text,cap);
        text(g,selected.p().coords()+(preview!=null?"    /    "+preview.caption():""),12,b+7,palette.accent,cap);
        if(!wf.hidden(selected))button(g,width-105,b-3,98,18,"Navigate",palette.primary,palette.onPrimary(),this::beginRoute);
    }
    @Override public void removed(){wf.cancelPreview();super.removed();}
    Menu(Wayfinder wf,int tab){
        super(Component.literal("Wayfinder • MineBounds"));
        this.wf=wf;prefs=wf.prefs;this.tab=tab;
        wf.survey.detail.refresh(prefs.on("lowPower"));
        if(tab==0){this.tab=2;selected=wf.dest;}
        if(tab==11){this.tab=5;settingsPage=SettingPage.STATS;}
    }
    @Override public boolean isPauseScreen(){return false;}
    @Override protected void init(){
        drag=false;
        w=Math.min(1160,width-12);h=Math.min(670,height-12);x=(width-w)/2;y=(height-h)/2;
        body=y+(tab==4||tab==5?46:tab==9?82:64);bottom=y+h-5;rail=Math.clamp((int)(w*.39),114,237);
        if(wideStyle()){
            x=Obsidian.panelLeft();y=13;
            w=width-x-15;h=height-26;
            body=y+(tab==4||tab==5?34:tab==9?78:57);bottom=y+h-7;
            rail=Math.clamp(w*29/100,135,260);
            if(inMap()){
                x=Obsidian.panelLeft()-5;y=5;body=30;w=width-x-6;bottom=height-57;rail=Math.clamp(width/4,196,246);
            }
        }
        row=h>=280?28:18;rows=Math.max(1,(bottom-top()-39)/row);
        if(expanded){
            if(layer==1&&query.isBlank()&&preview==null&&!manualCamera)skullView();else fit();
            return;
        }

        if(tab>=7){toolsInit();return;}
        if(tab==5){
            grid=new SettingsGrid(x+5,body,w-10,bottom-body);
            profitBox=new EditBox(font,grid.profitX(),grid.profitY(),grid.half()-90,11,
                Component.literal("Minimum profit per listing in gems"));
            profitBox.setBordered(false);profitBox.setMaxLength(16);
            profitBox.setHint(Component.literal("Gems"));
            profitBox.setValue(Long.toString(prefs.vendorProfit()));
            profitBox.setVisible(settingsPage==SettingPage.MARKET);
            invalidProfit=false;
            profitBox.setResponder(value->invalidProfit=false);
            addRenderableWidget(profitBox);
        }
        if(inMap()){
            EditBox field=new EditBox(font,x+11,wideStyle()?14:top()+5,rail-(wideStyle()?32:layer==0?32:12),12,Component.literal("Filter locations"));
            field.setBordered(false);field.setHint(Component.literal(rail<155?"Find...":"Mine, block, mob or skull..."));
            field.setMaxLength(64);field.setTextColor(palette.text);field.setValue(query);
            field.setResponder(s->{if(wideStyle())drawer=true;cancelPlan();query=s;offset=0;selected=null;details=false;filter();});
            mapSearch=addRenderableWidget(field);filter();
            if(layer==1&&query.isBlank()&&preview==null&&mapH()>135)skullView();
            else if(layer==0&&from==null&&preview==null&&query.isBlank()&&wf.dest==null){
                var hero=Wayfinder.here(minecraft);
                cx=view().u(hero);cz=view().floorV(hero);zoom=Math.clamp(mapH()/160.,.9,2.6);
            }
        }
    }
    void filter(){
        var here=from==null?Wayfinder.here(minecraft):from.p();
        list=wf.index.search(layer,query,here);
        pitVariant=Deadlands.variant(query);
        if(selected==null||!list.contains(selected)&&!selected.layer().equals("pin")&&selected!=wf.dest){
            selected=list.stream().filter(p->!wf.hidden(p)).findFirst().orElse(list.isEmpty()?null:list.getFirst());
        }
        if(!query.isBlank())sidebar.folded.clear();
        sidebar.build(list,layer==MapIndex.ALL);
        offset=Math.min(sidebar.locate(selected),sidebar.limit(rows));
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
        if(preview!=null&&selected!=null){frameRoute();return;}
        var frame=new Relief.Bounds(view());
        if(from==null&&list.size()==7&&list.stream().allMatch(Deadlands::pit)){
            for(var pit:list)frame.add(pit.p());
            camera(frame);
            if(floatingMap()&&drawer){
                int left=x+rail+10;
                zoom=frame.scale(width-left-48,height-114);
                cx=frame.centerX()-(left-48)/(2*zoom);cz=frame.centerY()+5/zoom;
            }
            return;
        }
        frame.add(from==null?Wayfinder.here(minecraft):from.p());
        if(selected!=null)frame.add(selected.p());
        camera(frame);
    }
    void select(Place p){drawer=false;cancelPlan();selected=p;blockPage=0;details=false;fit();}
    void tab(int n){drawer=false;settingsPage=SettingPage.MAP;walkPreview=null;targetZoom=0;wf.cancelPreview();preview=null;due=0;tab=n;details=false;blockPage=0;section=0;detailPage=0;detailMax=0;selected=null;offset=0;query="";chart=null;rebuildWidgets();}
    void text(GuiGraphicsExtractor g,String s,int a,int b,int color,int limit){
        g.text(font,font.plainSubstrByWidth(s,Math.max(1,limit)),a,b,color);
    }
    void button(GuiGraphicsExtractor g,int a,int b,int wide,int high,String title,int bg,int fg,Runnable fn){
        Hit hit=new Hit(a,b,wide,high,fn);buttons.add(hit);
        boolean over=hit.at(g.mouseX(),g.mouseY());
        Obsidian.button(g,a,b,wide,high,bg,over);
        String s=font.plainSubstrByWidth(title,wide-4);
        g.text(font,s,a+(wide-font.width(s))/2,b+(high-8)/2,fg,false);
    }
    void switcher(GuiGraphicsExtractor g,int a,int b,int width,int height,String title,String key){
        switcher(g,a,b,width,height,title,prefs.on(key),()->{
            prefs.toggle(key);wf.refresh(System.currentTimeMillis()/1000);if(!prefs.on(key))wf.until=0;
        });
    }
    void switcher(GuiGraphicsExtractor g,int a,int b,int width,int height,String title,boolean on,Runnable toggle){
        var hit=new Hit(a,b,width,height,toggle);
        buttons.add(hit);
        Obsidian.button(g,a,b,width,height,palette.panel,hit.at(g.mouseX(),g.mouseY()));
        toggleLabel(g,a,b,width,height,title,on,6);
    }
    private void toggleLabel(GuiGraphicsExtractor g,int a,int b,int width,int height,String title,boolean on,int pad){
        int mid=b+height/2;
        text(g,title,a+pad,mid-4,on?palette.text:palette.muted,width-pad-30);
        g.fill(a+width-25,mid-4,a+width-6,mid+4,on?palette.color(palette.selected,palette.primary):palette.raised);
        int k=a+width-(on?14:24);
        g.fill(k,mid-3,k+7,mid+3,on?palette.color(palette.accent,palette.text):palette.color(palette.muted,0x969696));
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g){
        buttons.clear();chart=null;tip="";
        if(minecraft.player==null||!wf.active)return;
        if(due!=0&&System.nanoTime()>=due&&preview!=null){
            due=0;
            wf.preview(preview.from(),selected,result->{preview=result;if(!manualCamera&&!drag)frameRoute();});
        }
        updateZoom();
        if(expanded){bigMap(g);return;}
        if(floatingMap()){
            openAtlas(g);
            finish(g);
            return;
        }
        g.fill(0,0,width,height,palette.color(0x9e030912,0x000000));
        if(wideStyle()){
            Obsidian.frame(g,x,y,w,h,palette.bg);
            int id=group()==7?1:group()==9?2:group()==4?3:4;
            if(id==4)Obsidian.gear(g,x+12,y+11);else item(g,NAV[id],x+9,y+7);
            String heading=id==2?"Auction House":GROUPS[id];
            g.pose().pushMatrix();
            g.pose().translate(x+32,y+9);
            g.pose().scale(1.5f,1.5f);
            g.text(font,heading,0,0,palette.text);
            g.pose().popMatrix();
            if(wf.queued!=null)button(g,x+w-180,y+6,80,18,"Skip start",palette.raised,palette.gold,()->{wf.launch(wf.queued);onClose();});
            if(wf.dest!=null)button(g,x+w-96,y+6,66,18,"Stop route",palette.raised,palette.gold,wf::stop);
            button(g,x+w-26,y+6,20,18,"X",palette.panel,palette.text,this::onClose);
        }else{
            g.fill(x-1,y-1,x+w+1,y+h+1,palette.color(0xff345160,0x484848));g.fill(x,y,x+w,y+h,palette.bg);
            g.fill(x,y,x+w,y+1,palette.primary);
            for(int i=-5;i<=5;i++){
                int r=5-Math.abs(i);
                g.fill(x+12-r,y+12+i,x+13+r,y+13+i,i<0?palette.accent:palette.color(0xff369989,palette.primary));
            }
            g.fill(x+11,y+11,x+14,y+14,palette.bg);
            text(g,"WAYFINDER",x+23,y+8,palette.text,70);
            long count=wf.skulls.stream().filter(wf::found).count();
            int center=x+w/2;
            if(inMap()&&layer==1&&wf.queued==null){
                text(g,count+" / 30 skulls",center-36,y+6,palette.gold,80);
                g.fill(center-36,y+17,center+29,y+19,palette.raised);g.fill(center-36,y+17,center-36+(int)(65*count/30),y+19,palette.gold);
            }else if(w>390&&wf.queued==null){
                String heading=group()==2?(wf.dest!=null?"To "+Routes.destination(wf.dest):"World atlas"):tab==9?"Auction house":tab==4?"Mine timers":tab==5?"Preferences":tab==8?journal().data.quests.size()+" tracked upgrades":journal().data.loadouts.size()+" / 61 mutation sets read";
                g.centeredText(font,font.plainSubstrByWidth(heading,w-188),center,y+8,palette.muted);
            }
            if(wf.queued!=null)button(g,center-42,y+3,84,17,"Skip start",palette.raised,palette.gold,()->{wf.launch(wf.queued);onClose();});
            if(wf.dest!=null)button(g,x+w-87,y+4,61,15,"Stop route",palette.raised,palette.gold,wf::stop);
            button(g,x+w-22,y+4,17,15,"X",palette.panel,palette.text,this::onClose);
        }
        navigation(g);
        if(tab>=7)tools(g);else if(tab==4)alerts(g);else if(tab==5)settings(g);else atlas(g);
        finish(g);
    }
    private void finish(GuiGraphicsExtractor g){
        super.extractRenderState(g);
        if(!tip.isEmpty()){
            tip=font.plainSubstrByWidth(tip,width-16);
            int tw=font.width(tip),tx=Math.clamp(g.mouseX()+6,6,width-tw-6),ty=Math.min(height-16,g.mouseY()+14);
            g.fill(tx-4,ty-3,tx+tw+4,ty+11,palette.bg);text(g,tip,tx,ty,palette.gold,tw);
        }
    }
    void directory(GuiGraphicsExtractor g){
        int a=x+5,b=top();
        if(!wideStyle()){
            g.fill(a,b,a+rail,b+17,palette.panel);g.fill(a,b+16,a+rail,b+17,palette.hover);
            if(sidebar.grouped&&!list.isEmpty()){
                boolean closed=sidebar.folded.containsAll(sidebar.headers.keySet());
                button(g,a+rail-18,b,18,17,closed?"+":"-",palette.raised,palette.accent,()->{
                    sidebar.folded.clear();
                    if(!closed)sidebar.folded.addAll(sidebar.headers.keySet());
                    sidebar.build(list,true);offset=0;
                });
                if(g.mouseX()>=a+rail-18&&g.mouseX()<a+rail&&g.mouseY()>=b&&g.mouseY()<b+17)tip=closed?"Expand all categories":"Collapse all categories";
            }
        }
        b+=20;Point me=from!=null?from.p():Wayfinder.here(minecraft);
        if(list.isEmpty())text(g,"No matches",a+5,b+4,palette.muted,rail-8);
        for(int slot=0;slot<rows;slot++,b+=row){
            var line=sidebar.at(offset,slot,rows);
            if(line==null)break;
            Place p=line.place();
            if(p==null){heading(g,a,b,line);continue;}
            boolean skull=MapIndex.skull(p),found=wf.found(p),hidden=wf.hidden(p);
            Hit hit=new Hit(a,b,rail,row-1,()->select(p));buttons.add(hit);
            boolean hover=hit.at(g.mouseX(),g.mouseY());
            Obsidian.row(g,a,b,rail,row-1,p==selected,hover);
            int l=a+5,r=a+rail-5,mid=b+row/2;
            String label=p.label();
            if(hover)tip=hidden?"Hidden on map":"Right-click to preview route";
            if(skull){
                label="Skull "+p.name();
                Hit check=new Hit(a+2,b,18,row-1,()->{wf.mark(p);if(selected==p)cancelPlan();});
                Hit eye=new Hit(a+rail-20,b,20,row-1,()->{
                    if(!prefs.on("skullsVisible")){prefs.set("skullsVisible",true);if(wf.hidden(p))wf.eye(p);}
                    else wf.eye(p);
                    if(selected==p)cancelPlan();
                });
                buttons.add(check);buttons.add(eye);
                int box=a+6;
                g.fill(box,mid-5,box+10,mid+5,found?palette.accent:palette.muted);g.fill(box+1,mid-4,box+9,mid+4,palette.bg);
                if(found)for(int j=0;j<7;j++){
                    int yy=mid+2-Math.abs(2-j);g.fill(box+2+j,yy-1,box+3+j,yy+1,palette.accent);
                }
                eyeIcon(g,a+rail-10,mid,!hidden);
                if(check.at(g.mouseX(),g.mouseY()))tip=found?"Mark uncollected":"Mark collected";
                if(eye.at(g.mouseX(),g.mouseY()))tip=!prefs.on("skullsVisible")?"Show collectible layer and pin":hidden?"Show pin":"Hide pin";
                l+=16;r-=17;
            }else{
                if(Deadlands.pit(p)&&rail<173)label=p.name().substring(4);
                if(Routes.mine(p)&&rail<173&&p.layer().equals("mines"))label=p.type().substring(5)+"  "+p.name();
                if(row>=25&&rail>=143){
                    if(wideStyle()&&Routes.mine(p)&&!p.blocks().isEmpty())g.item(mineIcon(p),l,mid-8);
                    else if(!wf.mobArt(g,p,l,mid-8,16))Chart.icon(g,Routes.mine(p)?29:Routes.mob(p)?30:p.layer().equals("flight")?28:21,l+8,mid,13);
                    l+=20;
                }
            }
            String dist=Math.round(me.dist(p.p()))+(wideStyle()?" m":"m");
            int tw=font.width(dist),textY=b+(row>=25?4:(row-8)/2);
            int pad=wideStyle()?4:0;
            text(g,label,l,textY,hidden?palette.muted:palette.text,r-l-tw-4-pad);
            text(g,dist,r-tw-pad,textY,p==selected?palette.accent:palette.muted,tw);
            if(row>=25)text(g,skull?(found?"Collected":"Fossil Dragon"):Routes.mob(p)?p.type()+"  /  "+p.role():Deadlands.pit(p)?"PvP • Prestige 5":!p.blocks().isEmpty()?p.blocks().getFirst():p.type()+"  "+p.role(),l,b+15,palette.muted,r-l);
        }
        int page=bottom-16;
        button(g,a,page,19,16,"<",palette.raised,palette.text,()->scroll(-Math.max(1,rows-(sidebar.grouped?1:0))));
        button(g,a+rail-19,page,19,16,">",palette.raised,palette.text,()->scroll(Math.max(1,rows-(sidebar.grouped?1:0))));
        if(Routes.mine(selected)){
            button(g,a+21,page,rail-42,16,"Set origin",palette.panel,palette.accent,()->{drawer=false;setFrom(selected);});
            if(g.mouseX()>=a+21&&g.mouseX()<a+rail-21&&g.mouseY()>=page&&g.mouseY()<page+16)
                tip="Start a route at "+selected.name()+" instead of your position";
        }
        else if(layer==1)button(g,a+21,page,rail-42,16,"Nearest",palette.panel,palette.gold,()->{wf.nearest();onClose();});
        else g.centeredText(font,list.isEmpty()?"0":sidebar.grouped?list.size()+" results":(offset+1)+" / "+list.size(),a+rail/2,page+4,palette.muted);
    }
    void atlas(GuiGraphicsExtractor g){
        directory(g);
        int l=x+rail+10,wide=mapW();
        if(details&&Routes.mine(selected))blocks(g,l,wide);else map(g,l,top());
        if(selected==null)return;
        Place p=selected;
        String coords=p.p().coords();
        if(MapIndex.skull(p))coords=(int)Math.floor(p.p().x())+"  "+(int)p.p().y()+"  "+(int)Math.floor(p.p().z());
        int tw=font.width(coords);
        int labelPad=wide>245&&wf.mobArt(g,p,l+2,bottom-39,14)?19:1;
        text(g,MapIndex.skull(p)?"Skull "+p.name():p.label(),l+labelPad,bottom-39,palette.text,wide-tw-8-labelPad);
        text(g,coords,l+wide-tw-1,bottom-39,palette.accent,tw);
        String sub=MapIndex.skull(p)?"Wardenfall  /  Fossil Dragon    •    More collectibles coming soon":
            Deadlands.pit(p)?Deadlands.rotation(wf.second)+"  /  PvP • Prestige 5  /  Check the pit screen":
            p.blocks().isEmpty()?p.type()+"  "+p.role():String.join(", ",p.blocks());
        text(g,preview==null?sub:preview.caption()+"   /   From "+Routes.shortName(from),l+labelPad,bottom-29,preview==null?palette.muted:preview.rough()?palette.color(0xffeeb2ff,0xff98d4):palette.accent,wide-labelPad-1);
        int t=bottom-17;
        // Keep one navigation action. The checklist and eye already live in the sidebar.
        int aux=preview!=null||Routes.mine(p)?Math.min(90,wide/3):0;
        if(preview!=null)button(g,l,t,aux-2,17,"Clear",palette.panel,palette.muted,()->{cancelPlan();fit();});
        else if(Routes.mine(p))button(g,l,t,aux-2,17,details?"Map":"Blocks",palette.selected,palette.accent,()->{details=!details;blockPage=0;fit();});
        if(wf.hidden(p)){
            button(g,l,t,wide,17,"Show pin",palette.selected,palette.accent,()->{
                if(!prefs.on("skullsVisible"))prefs.set("skullsVisible",true);
                if(wf.hidden(p))wf.eye(p);
            });
        }else button(g,l+aux,t,wide-aux,17,"Navigate",palette.primary,palette.onPrimary(),this::beginRoute);
    }
    void alerts(GuiGraphicsExtractor g){
        int a=x+5,half=(w-12)/2,r=Math.min(36,(bottom-body-16)/8);
        int right=a+half+2;
        boolean all=prefs.allTimers();
        int cap=prefs.num("rows",2,6),lead=prefs.num("minutes",5,30);
        int part=Math.min(125,half*2/5);
        switcher(g,a,body,half,r-2,"Top timers","timers");
        switcher(g,right,body,half-part-2,r-2,half-part>=128?"Opening alerts":"Alerts","warnings");
        button(g,right+half-part,body,part,r-2,(part>85?"Warn ":"")+lead+"m early",palette.raised,palette.gold,
            ()->prefs.set("minutes",switch(lead){case 1->5;case 5->10;case 10->15;case 15->30;default->1;}));
        switcher(g,a,body+r,half,r-2,half>=166?"Show all enabled timers":"Show all",all,()->prefs.set("timerAll",!all));
        int label=half>210?70:0;
        if(label>0)text(g,"HUD limit",right+6,body+r+(r-10)/2,palette.muted,label-8);
        for(int i=1;i<=6;i++){
            int k=i,l=right+label+(half-label)*(i-1)/6,end=right+label+(half-label)*i/6;
            boolean active=!all&&cap==i;
            button(g,l,body+r,end-l-1,r-2,""+i,active?palette.primary:palette.panel,active?palette.onPrimary():palette.muted,()->{
                prefs.values.setProperty("timerAll","false");prefs.set("rows",k);
            });
            if(g.mouseX()>=l&&g.mouseX()<end&&g.mouseY()>=body+r&&g.mouseY()<body+2*r)
                tip="Show up to "+i+" on the HUD. Alerts stay enabled for every selected mine.";
        }
        int b=body+2*r;
        for(var m:prefs.mines){
            if(b+r>bottom-11)break;
            var reading=prefs.reading(m,System.currentTimeMillis()/1000);
            if(sync){
                g.fill(a,b,a+half,b+r-1,palette.panel);
                text(g,m.name(),a+5,b+(r-9)/2,prefs.custom(m)?palette.accent:palette.text,half-9);
                button(g,a+half+1,b,half-55,r-1,"Opened now",palette.selected,palette.accent,()->{
                    long now=System.currentTimeMillis()/1000;prefs.align(m,now);wf.refresh(now);wf.until=0;
                });
                button(g,a+half*2-52,b,54,r-1,"Reset",palette.raised,prefs.custom(m)?palette.gold:palette.muted,()->{
                    prefs.restore(m);wf.refresh(System.currentTimeMillis()/1000);wf.until=0;
                });
                b+=r;continue;
            }
            boolean art=r>=20&&half>=142;
            int go=Math.min(60,Math.max(32,half/4));
            switcher(g,a,b,w-10-go-3,r-2,"",m.key());
            int mid=b+(r-2)/2;
            if(art)g.item(TimerStrip.icon(m.name()),a+6,mid-8);
            int start=art?26:6;
            text(g,m.name(),a+start,mid-4,prefs.on(m.key())?palette.text:palette.muted,half-start-4);
            text(g,reading.text(),a+half,mid-4,reading.open()?palette.accent:palette.gold,half-go-34);
            button(g,x+w-5-go,b,go,r-2,"Go",palette.selected,palette.accent,()->{wf.command("mine",m.name());onClose();});
            b+=r;
        }
        int enabled=wf.clocks.size();
        String shown=prefs.on("timers")?Math.min(enabled,prefs.timerCount())+" of "+enabled+" enabled on HUD":"Timer HUD off";
        text(g,sync?(palette==Theme.CLASSIC?"Mint":"Lavender")+" = adjusted   /   Reset to wiki":shown+"   /   Estimates   /   Open counts down to close",a+2,bottom-10,palette.muted,w-78);
        button(g,x+w-65,bottom-14,60,14,sync?"Done":"Sync",palette.selected,palette.accent,()->sync=!sync);
    }
    void saveProfit(String input){
        try{
            long amount=Prefs.parseProfit(input);
            prefs.set("vendorProfit",amount);
            journal().vendorProfit=amount;
            profitBox.setValue(Long.toString(amount));
            invalidProfit=false;
        }catch(NumberFormatException ex){invalidProfit=true;}
    }
    void auctionSettings(GuiGraphicsExtractor g,int a,int half,int r){
        int t=grid.contentY(),right=a+half+2,span=half*2+2;
        action(g,a,t,half-21,r-2,"gold_ingot","Open AH",palette.selected,palette.accent,()->openServerMenu("ah"));
        info(g,a+half-10,t+(r-2)/2,AH_HELP);
        action(g,right,t,half,r-2,"book","View market",palette.raised,palette.text,()->tab(9));
        t+=r;
        text(g,"Browse /ah to record prices. You control each page.",a+5,t+(r-10)/2,palette.muted,span-10);
        t+=r;
        switcher(g,a,t,half,r-2,"Vendor alerts","resaleAlerts");
        text(g,half<194?"Both limits apply":"Both profit limits must be met",right+5,t+(r-10)/2,palette.muted,half-10);
        t+=r;
        int margin=journal().vendorMargin;
        int btn=Math.min(39,half/7);
        int mid=half-4*btn;
        button(g,a,t,btn-1,r-2,"-5",palette.raised,palette.muted,()->setMargin(margin-5));
        button(g,a+btn,t,btn-1,r-2,"-1",palette.raised,palette.text,()->setMargin(margin-1));
        button(g,a+2*btn,t,mid-1,r-2,(mid>=117?"Min profit margin  ":"Margin  ")+margin+"%",palette.selected,palette.accent,()->setMargin(0));
        button(g,a+half-2*btn,t,btn-1,r-2,"+1",palette.raised,palette.text,()->setMargin(margin+1));
        button(g,a+half-btn,t,btn,r-2,"+5",palette.raised,palette.muted,()->setMargin(margin+5));
        g.fill(right,t,right+half,t+r-2,palette.panel);
        long profit=journal().vendorProfit;
        long payout=Math.max(1000,profit*2);
        long cap=Resale.maxAsk(payout,margin,profit);
        String example=half>250?"Vendor pays "+Book.fmt(payout)+"   /   Max ask  "+Book.fmt(cap):Book.fmt(payout)+"  /  Max "+Book.fmt(cap);
        text(g,example,right+6,t+(r-10)/2,palette.gold,half-12);
        if(g.mouseY()>=t&&g.mouseY()<t+r-2&&g.mouseX()>=a&&g.mouseX()<right+half)
            settingHelp(g,"Gross profit as % of vendor payout. Applies to alerts and Below vendor. Click the percentage to reset.");
        t+=r;
        g.fill(a,t,a+half,t+r-2,palette.panel);
        String label=(half>=210?"Min profit per listing   ":"Min profit  ")+Book.fmt(profit)+" gems";
        text(g,invalidProfit?"Enter up to 12 whole digits":label,a+6,t+(r-10)/2,invalidProfit?palette.gold:palette.text,half-12);
        g.fill(right,t,right+half-80,t+r-2,palette.raised);
        button(g,right+half-78,t,40,r-2,"Set",palette.primary,palette.onPrimary(),()->saveProfit(profitBox.getValue()));
        button(g,right+half-36,t,36,r-2,"Off",palette.panel,palette.gold,()->saveProfit("0"));
        if(g.mouseX()>=a&&g.mouseX()<a+half&&g.mouseY()>=t&&g.mouseY()<t+r-2)
            settingHelp(g,"Vendor payout minus the price of the whole stack. Both minimums must be met. Zero disables this limit.");
        t+=r;
        switcher(g,a,t,half,r-2,"Price dip alerts","ahDipAlerts");
        button(g,right,t,half,r-2,"Min dip   "+prefs.dipPercent()+"%",palette.raised,palette.text,
            ()->prefs.set("ahDipStep",prefs.num("ahDipStep",2,5)%5+1));
        if(g.mouseY()>=t&&g.mouseY()<t+r-2&&g.mouseX()>=a&&g.mouseX()<a+span)
            settingHelp(g,"Must beat both the next recent ask and the historical estimate. The gem minimum applies to the stack.");
        t+=r;
        g.enableScissor(a,t,a+span,bottom);
        int next=wrapped(g,"History and alerts use the listings you view. Prices may have changed since your last visit.",a+5,t+6,span-10,palette.muted);
        if(next+15<bottom)text(g,"You can still type /ah in chat.",a+5,next+5,palette.accent,span-10);
        g.disableScissor();
    }
    void setMargin(int percent){
        journal().vendorMargin=Math.clamp(percent,0,99);
        prefs.set("vendorMargin",journal().vendorMargin);
    }
    void codexSettings(GuiGraphicsExtractor g,int a,int half,int y0){
        int step=Math.min(35,(bottom-y0-13)/8);
        boolean enabled=Codex.enabled(prefs);
        button(g,a,y0,half,step-2,"Codex   "+(enabled?"ON":"OFF"),enabled?palette.selected:palette.raised,enabled?palette.accent:palette.gold,
            ()->prefs.toggle(Codex.ENABLED));
        int right=a+half+2;
        int columns=prefs.num("codexColumns",CodexView.AUTO,CodexView.MAX_COLUMNS);
        int auto=(CodexView.inventoryDock(width,height,false,CodexView.AUTO).width()-10)/CodexView.PITCH;
        int count=columns==CodexView.AUTO?auto:columns;
        button(g,right,y0,19,step-2,"–",palette.raised,palette.text,()->prefs.set("codexColumns",Math.max(CodexView.MIN_COLUMNS,count-1)));
        button(g,right+21,y0,half-42,step-2,columns==CodexView.AUTO?"Width   Auto":count+" cols   /   Auto",palette.panel,palette.accent,()->prefs.set("codexColumns",CodexView.AUTO));
        button(g,right+half-19,y0,19,step-2,"+",palette.raised,palette.text,()->prefs.set("codexColumns",Math.min(CodexView.MAX_COLUMNS,count+1)));
        for(int col=0;col<2;col++){
            int x0=a+col*(half+2);
            text(g,col==0?"Display":"Controls",x0+5,y0+step+(step-8)/2,palette.gold,half-10);
            for(int i=0;i<Codex.Option.PER_GROUP;i++){
                var opt=Codex.Option.ALL[col*Codex.Option.PER_GROUP+i];
                int y1=y0+(i+2)*step;
                button(g,x0,y1,half,step-2,"",palette.panel,palette.text,()->opt.next(prefs));
                String value=opt.value(prefs);
                int len=font.width(value);
                String icon=switch(opt){
                    case BACKGROUND->"glass";case FRAMES->"item_frame";case NAMES->"name_tag";
                    case PINS->"book";case TIPS->"paper";case HINTS->"glowstone_dust";
                    case SORT->"chest";case START->"compass";case QUERY->"spyglass";
                    case WHEEL->"minecart";case RIGHT->"carrot_on_a_stick";case KEYS->"tripwire_hook";
                };
                boolean art=half>=font.width(opt.label)+len+36;
                if(art)settingIcon(g,icon,x0+4,y1+(step-2)/2,step-2);
                int pad=art?24:5;
                text(g,opt.label,x0+pad,y1+(step-10)/2,palette.text,half-len-pad-9);
                text(g,value,x0+half-len-6,y1+(step-10)/2,palette.accent,len);
            }
        }
        text(g,enabled?"E opens the inventory. Use the gear for a live preview.":"Codex is off. Bookmarks and settings are saved.",a+4,y0+8*step+3,palette.muted,half*2-7);
    }
    private static final List<String> STATS_LEFT=List.of("Total XP","Rank XP left","XP gained","Shards gained","Gems gained");
    private static final List<String> STATS_RIGHT=List.of("Target XP","XP left","XP / hr","Shards / hr","Gems / hr");
    void statsSettings(GuiGraphicsExtractor g,int a,int half,int r){
        var s=wf.stats;
        long t=MiningStats.now();
        int y0=grid.contentY(),span=half*2+2,bh=Math.min(24,r)-2;
        if(!prefs.on("statsEnabled")){
            g.fill(a,y0,a+span,y0+bh,palette.panel);
            text(g,"Mining stats   /   OFF",a+6,y0+(bh-8)/2,palette.muted,span-30);
            info(g,a+span-11,y0+bh/2,STATS_HELP);
            action(g,a,y0+bh+2,span,bh,"experience_bottle","Enable stats",palette.selected,palette.accent,()->prefs.set("statsEnabled",true));
            g.enableScissor(a,y0+2*bh+4,a+span,bottom);
            int line=wrapped(g,"Track XP per hour, prestige ETA and estimated shard and gem gains in Exiles.",a+5,y0+2*bh+10,span-10,palette.text);
            line=wrapped(g,"Read XP uses /xpinfo. Read gems uses /bal. Take two readings at least 15 seconds apart for rates.",a+5,line+6,span-10,palette.muted);
            wrapped(g,"You choose when to update. The HUD continues to show visible shard and gem changes between readings.",a+5,line+6,span-10,palette.muted);
            g.disableScissor();
            return;
        }
        var table=s.table(t);
        String p=table.rank(),badge=table.badge();
        g.fill(a,y0,a+span,y0+bh,palette.panel);
        text(g,p,a+6,y0+(bh-8)/2,palette.accent,half-8);
        text(g,badge,a+span-font.width(badge)-6,y0+(bh-8)/2,palette.gold,half-6);
        int rowHeight=Math.min(29,(bottom-y0-4*(bh+2)-16)/5);
        int b=y0+bh+2;
        for(int i=0;i<5;i++){
            for(int j=0;j<2;j++){
                int l=a+j*(half+2);
                String value=(j==0?table.totals():table.rates()).get(i);
                if(half<170&&value.equals("Waiting for HUD"))value="Waiting";
                int tx=l+half-6-font.width(value);
                g.fill(l,b,l+half,b+rowHeight-1,i%2==0?palette.panel:palette.bg);
                text(g,(j==0?STATS_LEFT:STATS_RIGHT).get(i),l+5,b+(rowHeight-8)/2,palette.muted,tx-l-7);
                text(g,value,tx,b+(rowHeight-8)/2,i==3?0xff8dd6ff:i==4?palette.gold:palette.text,half-4);
            }
            b+=rowHeight;
        }
        double pct=s.progress();
        g.fill(a,b,a+span,b+2,palette.raised);g.fill(a,b,a+(int)(span*pct),b+2,palette.accent);
        b+=4;
        String note=!s.status.isEmpty()?s.status:!s.visible(t)?"Waiting for the Exiles rank HUD":
            s.hint(t)+(s.xp<0?"":"   /   XP read "+MiningStats.duration((t-s.sampled)/1000)+" ago");
        String wallet=s.bal.balance<0?"Gems from HUD":"Last /bal   "+s.lastBalance();
        int wx=a+span-font.width(wallet)-4;
        text(g,note,a+3,b,palette.muted,wx-a-9);
        text(g,wallet,wx,b,palette.gold,span-6);b+=11;
        int third=span/3,q=(span-21)/3;
        action(g,a,b,q-2,bh,"experience_bottle","Read XP",palette.selected,palette.accent,()->s.request(wf,MiningStats.now()));
        action(g,a+q,b,q-2,bh,"emerald","Read gems",palette.selected,palette.gold,()->s.request(wf,MiningStats.now(),true));
        info(g,a+2*q+9,b+bh/2,STATS_HELP);
        button(g,a+2*q+21,b,span-2*q-21,bh,"Reset",palette.raised,palette.text,()->s.reset());
        b+=bh+2;
        button(g,a,b,third-2,bh,"HUD   "+(prefs.on("statsHud")?"ON":"OFF"),palette.raised,palette.accent,()->prefs.toggle("statsHud"));
        action(g,a+third,b,third-2,bh,"item_frame","Arrange HUD",palette.raised,palette.accent,()->minecraft.gui.setScreen(new HudLayout.Editor(this)));
        button(g,a+2*third,b,span-2*third,bh,"Disable stats",palette.raised,palette.muted,()->{prefs.set("statsEnabled",false);s.clear();});
        b+=bh+2;
        button(g,a,b,span,bh,"Prediction window   /   "+s.windowLabel()+"   >",palette.raised,palette.accent,()->s.cycleWindow(prefs));
        b+=bh+7;
        if(b+10<bottom){
            g.enableScissor(a,b,a+span,bottom);
            int n=wrapped(g,table.cost()+"ETA covers XP only. The window changes hourly rates and ETA. Gains cover the whole session.",a+3,b,span-8,palette.text);
            n=wrapped(g,"Read XP sends /xpinfo. Read gems sends /bal. Take two readings at least 15 seconds apart to calculate rates.",a+3,n+5,span-8,palette.muted);
            wrapped(g,"Your first /bal starts the gem counter. Rounding and spending between readings can hide earnings.",a+3,n+5,span-8,palette.muted);
            g.disableScissor();
        }
    }
    private void themeChoice(GuiGraphicsExtractor g,int x,int y,int width,int height,Theme choice){
        boolean chosen=palette==choice;
        Hit hit=new Hit(x,y,width,height,()->{choice.select(prefs);rebuildWidgets();});
        buttons.add(hit);
        boolean over=hit.at(g.mouseX(),g.mouseY());
        int mid=y+height/2;
        Obsidian.panel(g,x,y,width,height,chosen?choice.selected:over?choice.hover:choice.panel,chosen?choice.accent:0xff524760);
        if(chosen||over)g.fill(x,y,x+3,y+height,choice.primary);
        String title=width>=145?"Style   "+choice.label:choice.label;
        int swatches=width>=124?38:0;
        text(g,title,x+8,mid-4,chosen?choice.accent:choice.text,width-15-swatches);
        if(swatches>0){
            int d=Math.min(9,height-4),l=x+width-37;
            g.fill(l,mid-d/2,l+d,mid-d/2+d,choice.primary);
            g.fill(l+11,mid-d/2,l+11+d,mid-d/2+d,choice.text);
            g.fill(l+22,mid-d/2,l+22+d,mid-d/2+d,choice.gold);
        }
    }
    private String lastHelp="";
    private int helpWidth;
    private List<net.minecraft.util.FormattedCharSequence> helpLines=List.of();
    private static final String AH_HELP="MineBounds requires you to control each action. Open AH runs /ah once. You choose the search, sort and pages. Background scans could put your account at risk.";
    private static final String QUEST_HELP="MineBounds requires you to choose each menu step. Open Enchants runs /enchants once. Select the enchant, then Modify > Upgrades to confirm the count. Automatic clicks could break the rules.";
    private static final String STATS_HELP="MineBounds disallows automatic commands. Read XP runs /xpinfo once and Read gems runs /bal once. Take a second reading after at least 15 seconds for hourly rates.";
    // The two buttons open ordinary, visible server menus. No follow-up actions.
    private void openServerMenu(String command){
        if(minecraft.gui.screen()!=this||!wf.active||wf.world!=minecraft.level||minecraft.player==null)return;
        var connection=minecraft.getConnection();
        if(connection==null||!("ah".equals(command)||"enchants".equals(command)))return;
        onClose();
        connection.sendCommand(command);
    }
    private void info(GuiGraphicsExtractor g,int cx,int cy,String message){
        boolean hover=Math.abs(g.mouseX()-cx)<=8&&Math.abs(g.mouseY()-cy)<=8;
        int edge=hover?palette.gold:palette.accent;
        // Pixel circle with a high-contrast lowercase i, independent of the server font.
        for(int row=-6;row<=6;row++){
            int half=switch(Math.abs(row)){case 6->2;case 5->4;case 4,3->5;default->6;};
            g.fill(cx-half,cy+row,cx+half+1,cy+row+1,edge);
        }
        g.fill(cx-1,cy-4,cx+1,cy-2,palette.bg);
        g.fill(cx-1,cy-1,cx+1,cy+4,palette.bg);
        if(hover)settingHelp(g,message);
    }
    private void settingHelp(GuiGraphicsExtractor g,String message){
        int cap=Math.min(216,width/2-22);
        if(cap!=helpWidth||!message.equals(lastHelp)){
            helpWidth=cap;
            lastHelp=message;
            helpLines=font.split(Component.literal(message),cap);
        }
        g.setTooltipForNextFrame(helpLines,g.mouseX(),g.mouseY());
    }
    private void settingIcon(GuiGraphicsExtractor g,String icon,int l,int mid,int height){
        if(height>=18){item(g,icon,l,mid-8);return;}
        g.pose().pushMatrix();
        g.pose().translate(l+2,mid-6);
        g.pose().scale(.75f,.75f);
        item(g,icon,0,0);
        g.pose().popMatrix();
    }
    private void action(GuiGraphicsExtractor g,int l,int t,int width,int h,String icon,String label,int bg,int fg,Runnable run){
        int space=font.width(label)+20;
        if(space>width-6){button(g,l,t,width,h,label,bg,fg,run);return;}
        button(g,l,t,width,h,"",bg,fg,run);
        int start=l+(width-space)/2;
        settingIcon(g,icon,start,t+h/2,h);
        text(g,label,start+20,t+(h-8)/2,fg,space-20);
    }
    void settingsNav(GuiGraphicsExtractor g){
        if(grid.side()==0){
            text(g,settingsPage.label,grid.left()+3,grid.top()+6,palette.accent,72);
        }else{
            int edge=grid.left()+grid.side()+3;
            g.fill(edge,grid.top(),edge+1,bottom,palette.raised);
        }
        for(var page:SettingPage.ALL){
            int i=page.ordinal(),l=grid.navX(i),t=grid.navY(i),width=grid.navWidth(i),h=grid.navHeight();
            if(grid.side()>0&&grid.heading()>4){
                String header=switch(page){case MAP->"Interface";case STATS->"Tracking";case FUN->"Extras";default->null;};
                if(header!=null)text(g,header,l+5,t-12,palette.muted,width-10);
            }
            boolean selected=page==settingsPage;
            Hit hit=new Hit(l,t,width,h,()->{
                settingsPage=page;
                profitBox.setVisible(page==SettingPage.MARKET);
            });
            buttons.add(hit);
            boolean hover=hit.at(g.mouseX(),g.mouseY());
            Obsidian.row(g,l,t,width,h,selected,hover);
            if(selected){
                if(grid.side()>0)g.fill(l,t+3,l+2,t+h-3,palette.accent);
                else g.fill(l+2,t+h-2,l+width-2,t+h,palette.accent);
            }
            int mid=t+h/2;
            if(grid.side()>0){
                item(g,page.icon,l+6,mid-8);
                text(g,page.label,l+28,mid-4,selected?palette.accent:palette.text,width-32);
            }else item(g,page.icon,l+(width-16)/2,mid-8);
            if(hover)settingHelp(g,page.label+"  •  "+page.hint);
        }
    }
    private void settingToggle(GuiGraphicsExtractor g,int l,int t,int width,int h,String name,String icon,String key,String help){
        boolean on=prefs.on(key);
        Hit hit=new Hit(l,t,width,h,()->{
            prefs.toggle(key);
            if(key.equals("lowPower"))wf.survey.detail.refresh(prefs.on(key));
            if(key.equals("skullsVisible"))wf.checkTarget();
        });
        buttons.add(hit);
        boolean hover=hit.at(g.mouseX(),g.mouseY());
        Obsidian.button(g,l,t,width,h,palette.panel,hover);
        int mid=t+h/2;
        boolean art=width>=font.width(name)+57;
        if(art)settingIcon(g,icon,l+5,mid,h);
        toggleLabel(g,l,t,width,h,name,on,art?25:6);
        if(hover)settingHelp(g,help);
    }
    void settings(GuiGraphicsExtractor g){
        int a=grid.contentX(),half=grid.half(),t=grid.contentY(),span=half*2+2;
        int r=grid.row(switch(settingsPage){case MAP,MARKET,STATS->8;default->6;});
        profitBox.setVisible(settingsPage==SettingPage.MARKET);
        settingsNav(g);
        if(settingsPage==SettingPage.STATS){statsSettings(g,a,half,r);return;}
        if(settingsPage==SettingPage.CODEX){codexSettings(g,a,half,t);return;}
        if(settingsPage==SettingPage.MARKET){auctionSettings(g,a,half,r);return;}
        if(settingsPage==SettingPage.ECHO){
            int mode=prefs.num("echoMode",1,3),height=EchoMine.position(prefs);
            button(g,a,t,half,r-2,"Echo Mine   "+EchoMine.MODES[mode-1],mode==3?palette.raised:palette.selected,palette.accent,()->prefs.set("echoMode",mode%3+1));
            button(g,a+half+2,t,half,r-2,"Position   "+EchoMine.HEIGHTS[height-1],palette.raised,palette.text,()->prefs.set("echoHeight",height%EchoMine.HEIGHTS.length+1));
            long now=EchoMine.now();
            int id=wf.echo.target(now),seconds=wf.echo.remaining(now);
            String state=id==0?"Waiting for Echo Shifted":"Echo "+id+(seconds>0?"   /   "+EchoMine.clock(seconds)+" max":"   /   Loaded blocks only");
            text(g,state,a+6,t+r+(r-8)/2,palette.accent,span-14);
            g.enableScissor(a,t+2*r,a+span,bottom-r);
            int next=wrapped(g,"The arrow points straight to the active island. Watch the gaps. The grid faces north, with the waystone at the bottom.",a+6,t+2*r+4,span-14,palette.text);
            wrapped(g,"Chat starts a 4-minute countdown. Mining 60% can end it early. Est. marks an unconfirmed island until the next shift.",a+6,next+5,span-14,palette.muted);
            g.disableScissor();
            action(g,a,bottom-r,span,r-2,"echo_shard","Preview Echo HUD   /   12s",palette.selected,palette.accent,()->{wf.echo.preview();onClose();});
            return;
        }
        if(settingsPage==SettingPage.MUTATIONS){
            int W=span;
            switcher(g,a,t,half,r-2,"Upgrade HUD","mutationHud");
            int pos=prefs.num("questOffset",3,4);
            button(g,a+half+2,t,half,r-2,"Position  "+UpgradeLayout.positions[pos-1],palette.raised,palette.accent,()->{wf.layout.quests.reset(prefs);prefs.set("questOffset",pos%4+1);});
            t+=r;
            action(g,a,t,half,r-2,"enchanted_book","Open Enchants",palette.selected,palette.accent,()->openServerMenu("enchants"));
            info(g,a+half+11,t+(r-2)/2,QUEST_HELP);
            text(g,"Manual check",a+half+25,t+(r-10)/2,palette.muted,half-28);
            t+=r;
            g.enableScissor(a,t,a+W,bottom-r);
            int next=wrapped(g,"Each block you break adds one to the estimate. At 100%, open the enchant and choose Modify > Upgrades to check the exact count.",a+6,t+4,W-12,palette.text);
            wrapped(g,"Opening Upgrades replaces the estimate with the server count.",a+6,next+6,W-12,palette.muted);
            g.disableScissor();
            action(g,a+half+2,bottom-r,half,r-2,"enchanted_book","View progress",palette.selected,palette.accent,()->tab(8));
            return;
        }
        if(settingsPage==SettingPage.FUN){
            switcher(g,a,t,span,r-2,"ranka only mode","rankaOnly");
            wrapped(g,"Hide new MEMBER chat messages on this client. Other ranks and server notifications stay visible.",a+6,t+r+6,span-15,palette.muted);
            return;
        }
        if(settingsPage==SettingPage.DEV){
            text(g,"Preview market alerts",a+6,t+(r-8)/2,palette.accent,span-8);
            action(g,a,t+r,half,r-2,"spyglass","Watchlist alert",palette.raised,palette.text,()->{journal().simulate(false);onClose();});
            action(g,a+half+2,t+r,half,r-2,"emerald","Below vendor alert",palette.selected,palette.accent,()->{journal().simulate(true);onClose();});
            wrapped(g,"Shows a sample on your HUD for 9 seconds. Your history stays unchanged.",a+6,t+2*r+6,span-15,palette.muted);
            return;
        }
        int right=a+half+2,third=(span+2)/3;
        action(g,a,t,half,r-2,"item_frame","Arrange HUD",palette.selected,palette.accent,()->minecraft.gui.setScreen(new HudLayout.Editor(this)));
        action(g,right,t,half,r-2,"bell","Timers & alerts",palette.raised,palette.accent,()->tab(4));
        t+=r;
        themeChoice(g,a,t,third-2,r-2,Theme.CLASSIC);
        themeChoice(g,a+third,t,third-2,r-2,Theme.AMETHYST);
        themeChoice(g,a+2*third,t,span-2*third,r-2,Theme.OBSIDIAN);
        t+=r;
        settingToggle(g,a,t,half,r-2,"Map motion","feather","motion","Animate map zoom and effects. Low power pauses decorative motion.");
        settingToggle(g,right,t,half,r-2,"Low power","redstone_torch","lowPower","Use smaller textures and simpler pins. Recorded terrain keeps its full detail.");
        t+=r;
        text(g,"Map & terrain",a+6,t+(r-9)/2,palette.gold,half-12);
        text(g,"Collectibles",right+6,t+(r-9)/2,palette.gold,half-12);
        t+=r;
        settingToggle(g,a,t,half,r-2,"3D markers","compass","markers","Draw the walking trail and destination marker in the world.");
        settingToggle(g,right,t,half,r-2,"Skull pins","skeleton_skull","skullsVisible","Show the collectible layer. Hiding it also stops navigation to a skull.");
        t+=r;
        settingToggle(g,a,t,half,r-2,"Minimap","filled_map","mini","Show a small map while navigating.");
        settingToggle(g,right,t,half,r-2,"Nearby skulls","spyglass","nearby","Show nearby collectible markers when 3D markers and skull pins are on.");
        t+=r;
        settingToggle(g,a,t,half,r-2,"Learn terrain","grass_block","learn","Save local surface detail as you travel.");
        settingToggle(g,right,t,half,r-2,"Hide on use","brush","click","Mark a collectible as found when you use it.");
        t+=r;
        settingToggle(g,a,t,half,r-2,"Map coverage","glass","coverage","Highlight terrain coverage on the map.");
        settingToggle(g,right,t,half,r-2,"Auto next skull","ender_eye","advance","After collecting a skull, guide me to the next one.");
        String note=prefs.issue+wf.survey.error+journal().issue;
        text(g,note.isEmpty()?wf.survey.tiles.size()+" local chunks  •  Marks stay on this device":note,a+2,bottom-10,note.isEmpty()?palette.muted:palette.gold,span-4);
    }
    void zoom(double z){zoom(z,0,0);}
    void zoom(double factor,double a,double b){
        manualCamera=true;anchorX=a;anchorY=b;
        targetZoom=Math.clamp((targetZoom>0?targetZoom:zoom)*factor,.008,Chart.MAX_ZOOM);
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
    void scroll(int n){offset=Math.clamp(offset+n,0,tab>=7?Math.max(0,options.size()-rows):sidebar.limit(rows));}
    @Override public boolean mouseScrolled(double u,double v,double dx,double dy){
        if(drag)return true;
        if(tab==8){detail(dy>0?-1:1);return true;}
        if(tab>=7&&u>=x+rail+10){detail(dy>0?-2:2);return true;}
        if(floatingMap()&&covered(u,v)){
            if(drawer&&u>=x&&u<x+rail+10)scroll(dy>0?-2:2);
            return true;
        }
        if(chart!=null&&chart.inside(u,v)){
            zoom(Math.pow(1.25,dy),u-chart.left()-chart.w()/2,v-chart.top()-chart.h()/2);
        }else scroll(dy>0?-2:2);
        return true;
    }
    @Override public boolean mouseClicked(MouseButtonEvent e,boolean dbl){
        if(inMap()&&e.isRightMouse()){
            drag=false;
            if(!expanded&&(!floatingMap()||drawer)&&e.x()>=x+5&&e.x()<x+5+rail&&e.y()>=top()+20&&e.y()<top()+20+rows*row){
                var line=sidebar.at(offset,(int)((e.y()-top()-20)/row),rows);
                if(line!=null&&line.place()!=null)route(line.place());
                return true;
            }
            if(chart!=null&&chart.inside(e.x(),e.y())){
                if(floatingMap()&&covered(e.x(),e.y()))return true;
                for(var h:buttons)if(h.at(e.x(),e.y()))return true;
                Place p=chart.hit(e.x(),e.y(),list,wf,selected);
                if(selected!=null&&!wf.hidden(selected)&&Math.abs(e.x()-chart.px(selected.p()))<9&&Math.abs(e.y()-chart.py(selected.p())+7)<12)p=selected;
                if(p==null)p=chart.terrainPin(e.x(),e.y());
                if(p!=null)route(p);
                return true;
            }
            return true;
        }
        if(!e.buttonInfo().isLeftMouse())return super.mouseClicked(e,dbl);
        drag=false;
        for(int i=buttons.size()-1;i>=0;i--){
            Hit hit=buttons.get(i);
            if(hit.at(e.x(),e.y())){setFocused(null);hit.fn.run();return true;}
        }
        if(floatingMap()){
            if(mapSearch.isMouseOver(e.x(),e.y())){
                drawer=true;details=false;
                return super.mouseClicked(e,dbl);
            }
            if(covered(e.x(),e.y()))return true;
            drawer=details=false;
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
            var p=chart.hit(e.x(),e.y(),list,wf,selected);
            if(p!=null){cancelPlan();selected=p;blockPage=0;reveal(p);}
        }
        return true;
    }

    EditBox limitBox;
    boolean details;
    int blockPage,section,detailPage,pitVariant;
    String choice="",feedback="";
    List<String> options=List.of();
    final Map<String,List<Journal.Offer>> groups=marketList.groups;
    boolean receiptsSelected(){return marketFilter==5&&MarketList.RECEIPTS.equals(choice);}
    final Map<String,net.minecraft.world.item.ItemStack> icons=new HashMap<>(),mineIcons=new HashMap<>();
    Journal journal(){return wf.journal;}
    void toolsInit(){
        if(tab==8)return;
        EditBox search=new EditBox(font,x+11,body+5,rail-12,12,Component.literal("Filter"));
        search.setBordered(false);search.setHint(Component.literal(tab==7?"Find enchant…":"Item or @seller…"));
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
            marketList.refresh(journal(),marketFilter,term,System.currentTimeMillis()/1000);
            options=marketList.options;
        }
        choose(options.contains(choice)?choice:options.isEmpty()?"":options.getFirst());
    }
    private DoubleSummaryStatistics selectedStats;
    void choose(String name){
        choice=name;detailPage=0;feedback="";
        // toolsFilter also calls choose when the journal replaces its history.
        if(tab==9)selectedStats=groups.getOrDefault(name,List.of()).stream()
            .filter(o->!o.own()).mapToDouble(Journal.Offer::unit).summaryStatistics();
        if(tab==9&&limitBox!=null){
            var cap=journal().data.limits.get(name);
            limitBox.setValue(cap==null?"":String.valueOf(cap));
        }
    }
    void tools(GuiGraphicsExtractor g){
        if(tab==8){tracker(g);return;}
        int a=x+5,l=x+rail+10,W=mapW();
        Obsidian.panel(g,a,body,rail,17,palette.panel,0xff746282);if(!Obsidian.active())g.fill(a,body+16,a+rail,body+17,palette.hover);
        for(int i=offset;i<Math.min(options.size(),offset+rows);i++){
            String name=options.get(i);int t=body+20+(i-offset)*row;
            boolean selected=name.equals(choice),marked=tab==7?inBuild(name):journal().data.limits.containsKey(name);
            Hit hit=new Hit(a,t,rail,row-1,()->choose(name));buttons.add(hit);
            Obsidian.row(g,a,t,rail,row-1,selected,hit.at(g.mouseX(),g.mouseY()));
            int pad=6;
            if(tab==7){
                int side=row>=25?20:14;
                sprite(g,book(name),a+5,t+(row-side)/2,side);pad=side+11;
            }
            boolean personal=tab==9&&marketFilter==5&&name.equals(MarketList.RECEIPTS);
            if(personal){item(g,"paper",a+4,t+(row-16)/2);pad=24;}
            else if(tab==9&&wf.art.item(g,name,a+4,t+(row-16)/2,16))pad=24;
            boolean card=tab==9&&CardIdentity.resolved(name);
            String title=card?CardIdentity.row(name):name;
            text(g,(marked?"* ":"")+title,a+pad,t+4,marked?palette.gold:palette.text,rail-pad-4);
            if(tab==9&&hit.at(g.mouseX(),g.mouseY()))tip=CardIdentity.display(name);
            if(row>=25){
                String sub;
                if(tab==7){var e=book(name);sub="Tier "+e.tier()+"   /   "+e.weight()+" weight";}
                else if(personal)sub=marketList.receipts.size()+" confirmed";
                else{
                    var q=Resale.valid(journal(),name,System.currentTimeMillis()/1000);
                    var group=groups.get(name);
                    if(marketFilter==4){
                        var d=marketList.dips.get(group.getFirst());
                        sub=d.percent()+"% lower  /  "+Book.fmt(d.saving())+" gap";
                    }else if(marketFilter==5)sub=group.size()+" possible";
                    else if(marketFilter==3)sub="+"+Book.fmt(journal().gross(group.getFirst(),System.currentTimeMillis()/1000))+" gross";
                    else if(!CardIdentity.identifiable(name))sub="Unknown edition";
                    else sub=q==null?group.size()+" sightings"+(marked?"   /   Watching":""):q.vendor()+"  "+Book.fmt(q.unit())+" each";
                    if(card)sub=CardIdentity.rarity(name)+"  /  "+sub;
                }
                if(tab==7&&journal().data.loadouts.containsKey(name)&&rail>=193)sub+="   /   "+journal().data.loadouts.get(name).used()+" slots";
                text(g,sub,a+pad,t+16,palette.muted,rail-pad-5);
            }
        }
        button(g,a,bottom-16,22,16,"<",palette.raised,palette.text,()->scroll(-rows));
        button(g,a+rail-22,bottom-16,22,16,">",palette.raised,palette.text,()->scroll(rows));
        g.centeredText(font,options.isEmpty()?"0":(offset+1)+" / "+options.size(),a+rail/2,bottom-12,palette.muted);
        if(choice.isEmpty()){
            String msg="No matches";
            if(tab==9&&groups.isEmpty())msg=switch(marketFilter){
                case 1->"Choose an item in Prices and set a watch limit.";
                case 3->"No profitable offers in the last 30 minutes meet both minimums ("+journal().vendorMargin+"% and "+Book.fmt(journal().vendorProfit)+" gems per listing). Adjust them in Market settings.";
                case 4->"No qualifying dips. Needs two sellers seen within 30 minutes and five earlier price windows. Adjust limits in Market settings.";
                case 5->"No previous sale estimates. Browse /ah to record current asking prices.";
                case 2->"Open My Listings in /ah to sync your listings.";
                default->"Open AH and browse listings to record prices.";
            };
            wrapped(g,msg,l+5,body+6,W-10,palette.gold);
            if(tab==9)limitBox.setVisible(false);
            return;
        }
        if(tab==7)calculator(g,l,W);
        else if(receiptsSelected()){limitBox.setVisible(false);sales(g,l,W);}
        else{limitBox.setVisible(marketFilter!=5&&CardIdentity.identifiable(choice));market(g,l,W);}
    }
    Book.Enchant book(String name){
        for(var e:Book.all)if(e.name().equals(name))return e;
        throw new NoSuchElementException(name);
    }
    boolean inBuild(String key){return prefs.values.containsKey("plan."+key);}
    Journal.Quest known(String name){return journal().data.quests.get(name);}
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
        g.fill(a,t,a+W,t+18,palette.panel);
        int r=Math.min(42,(W-60)/5);
        text(g,(start?"From  ":"To  ")+(start?from(e):target(e)),a+5,t+5,palette.text,W-r*5-5);
        int[] changes={-10,-1,1,10,100};
        for(int j=0;j<5;j++){
            int d=changes[j];
            button(g,a+W-r*(5-j),t,r-1,18,d==100?"Max":d>0?"+"+d:""+d,palette.raised,d>0?palette.accent:palette.muted,()->setLevel(e,start,d));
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
            Obsidian.panel(g,a,b,W,40,palette.panel,0xff504660);
            sprite(g,e,a+5,b+4,32);
            text(g,e.name()+"    /    Tier "+e.tier(),a+44,b+5,palette.text,W-49);
            text(g,e.weight()+" weight    •    "+e.mutations().size()+" mutations",a+44,b+17,palette.muted,W-49);
            var set=journal().data.loadouts.get(choice);
            String extra=q!=null?"Quest  "+q.count()+" blocks":set!=null?"Last seen  "+set.used()+" / "+set.level()+" slots":"Reference levels";
            text(g,extra,a+44,b+28,q==null?palette.gold:palette.accent,W-49);b+=43;
        }
        int l=a+6;
        if(section==0){
            b=levelBar(g,a,b,W,true,e);b=levelBar(g,a,b,W,false,e);
            text(g,(exact||cost==0?"":"Est. ")+Book.fmt(cost)+" shards    /    "+(end-start)+(end-start==1?" level":" levels"),l,b+2,palette.gold,W-8);
            b+=16;
            if(bottom-b>38){
                int t=b;
                g.enableScissor(a,b,a+W,bottom-20);b-=detailPage*12;
                if(bottom-body<=186){text(g,e.name()+"   /   Tier "+e.tier()+"   /   "+e.weight()+" weight",l,b,palette.accent,W-12);b+=14;}
                b=wrapped(g,e.description(),l,b,W-12,palette.muted)+5;
                for(var stat:e.stats()){
                    String s=stat.name()+"     "+stat.at(start)+(stat.values().length>1?"  >  "+stat.at(end):"");
                    if(stat.name().equalsIgnoreCase("Mutation target")){
                        if(q==null||q.level()!=start)continue;
                        s="Block quest    "+q.count()+"    /    Track";
                    }else if(q!=null&&q.level()==start&&end==start+1&&q.stats().containsKey(stat.name())){
                        s=stat.name()+"     "+q.stats().get(stat.name())+"     /    Synced";
                    }
                    b=wrapped(g,s,l,b,W-12,palette.text)+3;
                }
                b+=3;
                item(g,"amethyst_shard",l,b);
                text(g,"Unlock  "+(e.known()?"":"Est. ")+Book.fmt(e.unlock())+" shards",l+20,b+4,palette.gold,W-34);b+=21;
                text(g,"To level 100    "+Book.fmt(e.cost(start,100))+" shards",l,b,palette.muted,W-12);b+=15;
                if(q!=null&&b>=t&&b+18<=bottom-20)button(g,a,b,W,17,"View block quest",palette.selected,palette.accent,()->{tab(8);detailPage=new ArrayList<>(journal().data.quests.keySet()).indexOf(q.name());});if(q!=null)b+=20;
                g.disableScissor();detailMax=Math.max(0,(b+detailPage*12-bottom+31)/12);
            }
        }else if(section==1){
            int used=0;
            var set=journal().data.loadouts.get(choice);
            int available=set==null?5:set.level();
            for(var m:e.mutations())if(prefs.values.containsKey("mut."+choice+"."+m.name()))used+=trait(m).cost();
            for(int i=0;i<5;i++){
                int u=l+i*10;
                if(Obsidian.active()){Obsidian.socket(g,u,b+2,i<used,i>=available);continue;}
                g.fill(u,b+3,u+8,b+11,i<used?(i>=available?0xfff08d70:palette.accent):i<available?palette.hover:palette.color(0xff293142,0x333333));
                if(i>=available&&i>=used)g.fill(u+2,b+6,u+6,b+8,palette.muted);
            }
            text(g,"Plan  "+used+"/5"+(set==null?"":"     Equipped  "+set.used()+"/"+available),l+55,b+3,used>available?palette.gold:palette.accent,W-65);
            b+=16;
            if(bottom-b>118){
                String hint=set==null?"Visit the mutation menu to sync your slots.":"Last read "+Journal.age(set.seen())+"   •   Gold marks equipped mutations";
                text(g,hint,l,b,palette.muted,W-12);b+=14;
            }
            g.enableScissor(a,b,a+W,bottom-19);int startY=b;b-=detailPage*12;
            int j=0;
            for(var m:e.mutations()){
                var trait=trait(m);
                String k="mut."+choice+"."+m.name();boolean checked=prefs.values.containsKey(k);
                int t=b;
                String title=m.name();
                if(Obsidian.active()&&W>=210){
                    int lines=Math.max(1,font.split(Component.literal(trait.effect()),W-42).size());
                    int high=25+12*lines;
                    int visible=Math.max(startY,t),last=Math.min(bottom-19,t+high);
                    var hit=new Hit(a,visible,W,last-visible,()->prefs.set(k,checked?null:"1"));
                    if(last>visible)buttons.add(hit);
                    Obsidian.row(g,a,t,W,high,checked,hit.at(g.mouseX(),g.mouseY()));
                    if(trait.equipped())g.fill(a+1,t+5,a+3,t+high-5,palette.gold);
                    var art=wf.mutations.artwork.get(choice+"/"+title);
                    if(art!=null)g.item(art,a+8,t+(high-16)/2);
                    else item(g,mutationIcon(m,j),a+8,t+(high-16)/2);
                    text(g,title+(trait.equipped()?"   Equipped":""),a+32,t+7,trait.equipped()?palette.gold:palette.text,W-110);
                    String costLabel=trait.cost()+(trait.cost()==1?" slot":" slots");
                    text(g,costLabel,a+W-30-font.width(costLabel),t+7,palette.muted,50);
                    int mark=a+W-22;
                    Obsidian.panel(g,mark,t+5,14,14,checked?palette.primary:palette.bg,checked?palette.accent:0xff857496);
                    if(checked)for(int kx=0;kx<8;kx++){
                        int yy=t+14-Math.abs(kx-2);
                        g.fill(mark+3+kx,yy-1,mark+4+kx,yy+1,palette.text);
                    }
                    int after=wrapped(g,trait.effect(),a+32,t+21,W-42,palette.muted);
                    b=Math.max(after+5,t+high)+3;j++;continue;
                }
                int height=Math.max(0,Math.min(22,bottom-19-t));
                if(t>=startY&&height>=12){
                    var hit=new Hit(a,t,W,height,()->prefs.set(k,checked?null:"1"));buttons.add(hit);
                    g.fill(a,t,a+W,t+height,hit.at(g.mouseX(),g.mouseY())?palette.hover:checked?palette.selected:palette.raised);
                }
                if(trait.equipped())g.fill(a,t,a+2,t+22,palette.gold);
                var icon=wf.mutations.artwork.get(choice+"/"+title);
                if(icon!=null)g.item(icon,a+5,t+3);
                else item(g,mutationIcon(m,j),a+5,t+3);
                int right=a+W-7;
                for(int i=0;i<trait.cost();i++){
                    int u=right-i*9;
                    g.fill(u-7,t+7,u,t+14,checked?palette.accent:palette.color(0xffbd9df6,palette.roughRoute()));g.fill(u-6,t+8,u-3,t+10,palette.text);
                }
                String suffix=(checked?"  +":"")+(trait.equipped()&&W>=204?"   Equipped":"");
                text(g,title+suffix,a+26,t+7,trait.equipped()?palette.gold:checked?palette.accent:palette.text,W-37-trait.cost()*9);
                b=wrapped(g,trait.cost()+(trait.cost()==1?" slot   ":" slots   ")+trait.effect(),a+7,b+26,W-14,palette.muted)+6;j++;
            }
            g.disableScissor();detailMax=Math.max(0,(b+detailPage*12-bottom+30)/12);
        }else{
            text(g,weight+" / "+budget+" weight",l,b+4,weight>budget?palette.gold:palette.accent,W-76);
            button(g,a+W-68,b,68,16,"Cap "+budget,palette.raised,palette.gold,()->prefs.set("budget",budget==130?140:budget==140?150:130));b+=21;
            text(g,"Est. "+Book.fmt(sum)+" shards • upgrades",l,b,palette.gold,W-10);b+=15;
            g.enableScissor(a,b,a+W,bottom-20);b-=detailPage*12;
            for(var z:Book.all)if(inBuild(z.name())){
                sprite(g,z,l,b+1,16);b=wrapped(g,z.name()+"    "+from(z)+" > "+target(z)+"    /    "+Book.fmt(plannedCost(z)),l+23,b+5,W-36,palette.text)+6;
            }
            if(weight==0)wrapped(g,"Select an enchant and add it to your plan.",l,b,W-12,palette.muted);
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
        button(g,a,bottom-16,W-48,16,label,palette.selected,palette.accent,run);
        button(g,a+W-46,bottom-16,22,16,"^",palette.raised,palette.muted,()->detail(-3));
        button(g,a+W-22,bottom-16,22,16,"v",palette.raised,palette.muted,()->detail(3));
    }
    void detail(int delta){detailPage=Math.clamp(detailPage+delta,0,detailMax);}
    void tracker(GuiGraphicsExtractor g){
        var quests=journal().data.quests;
        int a=x+5,W=w-10,t=body;
        int pos=prefs.num("questOffset",3,4),control=Math.min(161,W/2);
        action(g,a,t,112,18,"enchanted_book","Open Enchants",palette.selected,palette.accent,()->openServerMenu("enchants"));
        info(g,a+124,t+9,QUEST_HELP);
        text(g,quests.size()+" tracked",a+139,t+5,palette.muted,W-145);
        t+=21;
        text(g,"Select an enchant, then Modify > Upgrades.",a+4,t+1,palette.accent,W-8);
        t+=13;
        switcher(g,a,t,W-control-3,18,"Upgrade HUD","mutationHud");
        button(g,a+W-control,t,control,18,"Position  "+UpgradeLayout.positions[pos-1],palette.raised,palette.accent,()->{wf.layout.quests.reset(prefs);prefs.set("questOffset",pos%4+1);});
        t+=22;
        int space=bottom-t,step=space>=125?61:44;
        int per=Math.max(1,(space-20)/step);
        boolean paged=quests.size()>per;
        detailMax=Math.max(0,quests.size()-per);
        detailPage=Math.clamp(detailPage,0,detailMax);
        if(quests.isEmpty()){
            item(g,"enchanted_book",a+5,t);
            text(g,"No block quests tracked",a+26,t+5,palette.gold,W-32);t+=22;
        }
        int i=0;
        for(var q:quests.values()){
            if(i>=detailPage+per)break;
            if(i++<detailPage)continue;
            int color=q.confirmed()?palette.gold:palette.accent,side=W>=440?105:61,r=a+W-side-4,span=r-a-39;
            g.fill(a,t,a+W,t+step-3,palette.panel);g.fill(a,t,a+2,t+step-3,color);
            var icon=UpgradeLayout.icons.get(q.name());if(icon!=null)sprite(g,icon,a+7,t+7,19);
            String cost=q.cost()>0?"    /    "+Book.fmt(q.cost())+" shards":"";
            text(g,q.name()+"   "+q.level()+" > "+(q.level()+1)+(W>=375?cost:""),a+33,t+5,palette.text,span);
            String state=q.ready()?q.status():Book.fmt(q.goal()-q.total())+" left";
            text(g,q.count()+"    /    "+state,a+33,t+18,color,span);
            int yBar=t+step-12;
            if(q.showBar()){
                g.fill(a+7,yBar,r-6,yBar+3,palette.raised);g.fill(a+7,yBar,a+7+(int)((r-a-13)*(double)q.total()/q.goal()),yBar+3,color);
            }
            if(step>44)text(g,(q.local()>0?Book.fmt(q.progress())+" confirmed   +   "+Book.fmt(q.local())+" local":q.confirmed()?"Ready to upgrade":"Confirmed count")+(W<375?cost:""),a+7,t+33,palette.muted,r-a-11);
            button(g,r,t+3,side,16,W>=440?"Calculator":"Levels",palette.selected,palette.accent,()->{
                tab(7);choose(q.name());offset=Math.clamp(options.indexOf(q.name()),0,Math.max(0,options.size()-rows));
            });
            button(g,r,t+21,side,16,W>=440?"Stop tracking":"Remove",palette.raised,palette.gold,()->journal().forget(q.name()));
            t+=step;
        }
        if(paged){
            button(g,a,bottom-16,24,16,"<",palette.raised,palette.text,()->detail(-per));
            button(g,a+W-24,bottom-16,24,16,">",palette.raised,palette.text,()->detail(per));
            g.centeredText(font,(detailPage+1)+"-"+(detailPage+per)+" / "+quests.size()+" upgrades",a+W/2,bottom-12,palette.muted);
        }else if(t+12<bottom){
            g.enableScissor(a,t,a+W,bottom);
            t=wrapped(g,"Add or refresh each enchant in /enchants > Modify > Upgrades.",a+5,t+3,W-12,palette.text)+5;
            wrapped(g,"Each break adds to the estimate. At 100%, reopen Upgrades to check your progress.",a+5,t,W-12,palette.muted);
            g.disableScissor();
        }
    }
    String trendItem;
    int trendMode;
    long trendWindow;
    PriceTrend.Graph series;
    static final java.time.format.DateTimeFormatter TIME=java.time.format.DateTimeFormatter.ofPattern("MMM d HH:mm",Locale.ENGLISH).withZone(java.time.ZoneId.systemDefault());
    static String time(long timestamp){return TIME.format(java.time.Instant.ofEpochSecond(timestamp));}
    void trend(GuiGraphicsExtractor g,int a,int b,int W,int H){
        long now=System.currentTimeMillis()/1000;
        if(series==null||!choice.equals(trendItem)||trendMode!=trendRange||trendWindow!=PriceTrend.window(now)){
            series=PriceTrend.graph(journal().data,choice,now,trendRange);
            trendItem=choice;trendMode=trendRange;trendWindow=PriceTrend.window(now);
        }
        if(series.high()==0)return;
        Obsidian.panel(g,a,b,W,H,palette.panel,0xff50465f);
        int step=W>=245?33:26;
        String[] options={"6h","24h","7d"};
        for(int i=0;i<3;i++){
            int j=i;
            button(g,a+W-4-(3-i)*step,b+3,step-2,14,options[i],trendRange==i?palette.selected:palette.bg,trendRange==i?palette.accent:palette.muted,()->trendRange=j);
        }
        String unit=switch(trendRange){case 1->"1h";case 2->"6h";default->"15m";};
        text(g,W<265?"Low / "+unit:"Lowest ask per item   /   "+unit,a+6,b+6,palette.text,W-15-3*step);
        String hi=Book.price(series.high()),lo=Book.price(series.low());
        int pad=Math.min(W/3,Math.max(font.width(hi),font.width(lo))+12);
        int left=a+pad,right=a+W-8,top=b+25,base=b+H-18;
        var points=series.points();
        double delta=series.high()-series.low();
        if(delta>0){
            text(g,hi,a+6,top-4,palette.muted,pad-9);
            text(g,lo,a+6,base-4,palette.muted,pad-9);
        }else text(g,hi,a+6,(top+base)/2-4,palette.muted,pad-9);
        for(int k=0;k<=2;k++){
            int y=top+k*(base-top)/2;
            g.fill(left,y,right,y+1,palette.raised);
        }
        text(g,time(series.start()),left,base+6,palette.muted,right-left-25);
        text(g,"Now",right-18,base+6,palette.muted,22);
        int hover=g.mouseY()>=top-4&&g.mouseY()<base+5&&g.mouseX()>=left&&g.mouseX()<right?
            (g.mouseX()-left)*points.length/(right-left):-1;
        var line=Stroke.begin(left,top-2,right-left,base-top+4);
        int px=0,py=0;
        for(int i=0;i<points.length;i++){
            var sample=points[i];
            int xx=left+(2*i+1)*(right-left)/(2*points.length);
            if(i==hover){
                g.fill(xx,top-3,xx+1,base+4,palette.muted);
                long start=series.start()+(long)i*series.stride();
                tip=time(start)+"  /  "+(sample==null?"No observations":Book.price(sample.low())+" each   /   "+sample.count()+" samples");
            }
            if(sample==null)continue;
            int yy=delta==0?(base+top)/2:base-(int)Math.round((base-top)*(sample.low()-series.low())/delta);
            if(i>0&&points[i-1]!=null)line.line(px,py,xx,yy);
            if(Obsidian.active()&&i>0&&points[i-1]!=null){
                // Only shade intervals with observations on both sides. Preserve gaps.
                int stride=Math.max(1,(right-left)/220);
                for(int u=px;u<xx;u+=stride){
                    int yy0=py+(yy-py)*(u-px)/(xx-px);
                    if(yy0<base)g.fillGradient(u,yy0,Math.min(u+stride,xx),base,0x8eae37ed,0x0d8425b5);
                }
            }else g.fill(xx-1,yy,xx+2,base+1,palette.color(0x5032c49f,palette.primary));
            px=xx;py=yy;
        }
        line.draw(g,1.7f,palette.accent);
        for(int i=0;i<points.length;i++)if(points[i]!=null){
            int xx=left+(2*i+1)*(right-left)/(2*points.length);
            int yy=delta==0?(base+top)/2:base-(int)Math.round((base-top)*(points[i].low()-series.low())/delta);
            int r=i==hover?3:2;
            g.fill(xx-r,yy-r,xx+r+1,yy+r+1,i==hover?palette.gold:palette.accent);
        }
    }
    // One slot per visible row. Offers and quotes are immutable and replaced on updates.
    // Recheck the live profit thresholds each frame, but reuse formatted prices and ages.
    record OfferRow(Journal.Offer offer,Resale.Quote quote,int width,boolean below,long second,String title,String tail){
        static OfferRow prepare(OfferRow old,Journal.Offer o,Resale.Quote quote,int width,boolean below,long now){
            if(old!=null&&old.offer==o&&old.quote==quote&&old.width==width&&old.below==below&&old.second==now)return old;
            String title=Book.price(o.unit())+" each   x"+o.quantity();
            if(!o.listedBy().isEmpty())title+="  •  @"+o.listedBy();
            if(below&&width>210)title+="  /  "+Resale.profitLabel(quote,o);
            if(width>320&&!below)title+="    /    "+Book.fmt(o.total())+" total";
            return new OfferRow(o,quote,width,below,now,title,o.label()+"  "+Journal.age(o.seen(),now));
        }
    }
    private OfferRow[] offerRows=new OfferRow[0];
    void sales(GuiGraphicsExtractor g,int a,int W){
        int b=body;
        Obsidian.panel(g,a,b,W,34,palette.panel,0xff554965);
        text(g,"Your AH receipts   /   30 days",a+6,b+5,palette.text,W-12);
        text(g,marketList.receiptTotal+"  •  "+marketList.receipts.size()+" sales",a+6,b+20,palette.accent,W-12);
        b+=39;
        if(marketList.receipts.isEmpty()){
            wrapped(g,"Your sale receipts appear here. Older estimates are listed separately.",a+5,b+4,W-10,palette.muted);
            detailMax=0;return;
        }
        int visible=Math.max(1,(bottom-b-19)/21);
        detailMax=Math.max(0,marketList.receipts.size()-visible);
        int first=Math.min(detailPage,detailMax);
        for(int i=first;i<Math.min(marketList.receipts.size(),first+visible);i++,b+=21){
            var r=marketList.receipts.get(i);
            String name=r.name().isEmpty()?"Item unspecified":CardIdentity.display(r.name())+" x"+r.quantity();
            String when=time(r.seen()),total=Book.fmt(r.total())+" gems";
            int edge=a+W-6-font.width(when);
            g.fill(a,b,a+W,b+19,i%2==0?palette.panel:palette.bg);
            text(g,total,a+5,b+6,palette.gold,W-10);
            int left=a+12+font.width(total);
            if(edge-left>=6)text(g,name,left,b+6,palette.text,edge-left-4);
            if(edge>=left)text(g,when,edge,b+6,palette.muted,a+W-edge);
            if(g.mouseX()>=a&&g.mouseX()<a+W&&g.mouseY()>=b&&g.mouseY()<b+19)tip=name+"  /  "+total+"  /  "+when;
        }
        text(g,"Server receipts only",a+4,bottom-13,palette.muted,W-55);
        button(g,a+W-46,bottom-17,22,16,"^",palette.raised,palette.muted,()->detail(-1));
        button(g,a+W-22,bottom-17,22,16,"v",palette.raised,palette.muted,()->detail(1));
    }
    void market(GuiGraphicsExtractor g,int a,int W){
        var d=journal().data;var offers=groups.get(choice);
        var stats=selectedStats;
        int b=body;
        boolean identified=CardIdentity.identifiable(choice);
        String label=CardIdentity.display(choice);
        String period=marketFilter==3||marketFilter==4?"30 min":"7 days";
        if(Obsidian.active()&&W>=305&&bottom-b>=256&&marketFilter<2&&identified&&stats.getCount()>0){
            Obsidian.panel(g,a,b,W,61,palette.panel,0xff554965);
            int pad=wf.art.item(g,choice,a+7,b+8,44)?59:9;
            text(g,label+"    •    7 days",a+pad,b+8,palette.text,W-pad-8);
            int step=(W-pad-6)/3;
            String[] names={"Lowest ask","Mean ask","Public asks"};
            String[] values={Book.price(stats.getMin()),Book.price(stats.getAverage()),""+stats.getCount()};
            for(int i=0;i<3;i++){
                int u=a+pad+i*step;
                if(i>0)g.fill(u-5,b+25,u-4,b+54,palette.hover);
                text(g,names[i],u,b+25,palette.muted,step-7);
                if(i<2)item(g,"diamond",u,b+37);
                text(g,values[i],u+(i<2?18:0),b+41,palette.text,step-(i<2?23:7));
                if(g.mouseX()>=u&&g.mouseX()<u+step&&g.mouseY()>=b+23&&g.mouseY()<b+56)tip=names[i]+"   "+values[i];
            }
            b+=65;
        }else{
            String summary=switch(marketFilter){
                case 2->offers.size()+" personal listings";
                case 3->"Best   +"+Book.fmt(journal().gross(offers.getFirst(),System.currentTimeMillis()/1000))+" gross per stack";
                case 4->{
                    var dip=marketList.dips.get(offers.getFirst());
                    yield dip.percent()+"% dip   /   Next seen "+Book.price(dip.nextAsk())+"   /   History "+Book.price(dip.historical())+" each";
                }
                case 5->offers.size()+" possible sales   /   Last asks only";
                default->!identified?"Unknown edition   /   Browse again":stats.getCount()==0?"No public asks":
                    "Low "+Book.price(stats.getMin())+"   /   "+stats.getCount()+" asks";
            };
            g.fill(a,b,a+W,b+30,palette.panel);
            int pad=W>=225&&wf.art.item(g,choice,a+4,b+2,26)?35:5;
            text(g,label+"    •    "+period,a+pad,b+4,palette.accent,W-pad-5);
            text(g,summary,a+pad,b+17,palette.gold,W-pad-5);b+=34;
        }
        long now=System.currentTimeMillis()/1000;
        var quote=Resale.valid(journal(),choice,now);
        if(quote!=null&&marketFilter!=5&&bottom-b>=78){
            String suffix=CardIdentity.resolved(choice)?"Check rotation":Journal.age(quote.seen(),now);
            text(g,quote.vendor()+"  "+Book.fmt(quote.unit())+" gems each   /   "+suffix,a+5,b,palette.accent,W-10);
            b+=14;
        }
        if(identified&&!query.startsWith("@")&&marketFilter<2&&bottom-b>=130&&W>=155&&stats.getCount()>0){
            int height=Math.min(Obsidian.active()?Math.clamp((bottom-b)/2,94,204):112,bottom-b-66);
            trend(g,a,b,W,height);
            b+=height+4;
        }
        if(bottom-b>96){
            String hint=switch(marketFilter){
                case 2->"Last status shown by the server";
                case 3->"Sorted by stack profit before fees";
                case 4->"Gap uses the lower of both prices • recent listings only";
                case 5->"Previous estimates • sales unconfirmed";
                default->"Asking prices per item   /   Hover for details";
            };
            text(g,hint,a+5,b,palette.muted,W-10);b+=15;
        }
        int end=bottom-35;
        g.enableScissor(a,b,a+W,end);
        int first=Math.min(detailPage,Math.max(0,offers.size()-1));
        int visible=Math.min(offers.size()-first,Math.ceilDiv(Math.max(0,end-b),19));
        if(offerRows.length<visible)offerRows=new OfferRow[visible];
        Double cap=d.limits.get(choice);
        for(int slot=0;slot<visible;slot++,b+=19){
            var o=offers.get(first+slot);
            g.fill(a,b,a+W,b+17,slot%2==0?palette.panel:palette.bg);
            boolean below=now-o.seen()<1800&&Resale.meetsMinimums(quote,o,journal().vendorMargin,journal().vendorProfit);
            if(below)g.fill(a,b,a+2,b+17,palette.accent);
            var line=OfferRow.prepare(offerRows[slot],o,quote,W,below,now);
            offerRows[slot]=line;
            String title=line.title(),tail=line.tail();
            var dip=marketList.dips.get(o);
            if(dip!=null)tail="-"+dip.percent()+"%   /   "+Book.fmt(dip.saving())+" gap";
            if(marketFilter==5)tail="#"+o.rank().place()+" / "+o.rank().size()+" sellers";
            int tw=font.width(tail);
            if(g.mouseX()>=a&&g.mouseX()<a+W&&g.mouseY()>=b&&g.mouseY()<Math.min(end,b+17)){
                String full=title+"   /   "+tail+"   /   "+time(o.seen());
                if(dip!=null)full+="   /   Next seen "+Book.price(dip.nextAsk())+"   /   History "+Book.price(dip.historical())+" ("+dip.windows()+" windows)";
                if(o.possibleSale())full+="   /   Possible sale, expiry or withdrawal";
                if(below&&W<=210)full+="   /   "+Resale.profitLabel(quote,o);
                g.setTooltipForNextFrame(Component.literal(full),g.mouseX(),g.mouseY());
            }
            text(g,title,a+5,b+5,o.absent()?palette.muted:below||cap!=null&&o.unit()<=cap?palette.accent:palette.text,W-tw-15);
            text(g,tail,a+W-tw-6,b+5,o.own()?palette.gold:palette.muted,tw);
        }
        detailMax=Math.max(0,offers.size()-1);g.disableScissor();
        String alert=marketFilter==5?"Possible sales only":!identified?"Edition unknown":cap!=null?"Watching <= "+Book.price(cap)+" each":"Set max price per item";
        text(g,feedback.isEmpty()?alert:feedback,a+4,bottom-30,palette.gold,W-50);
        button(g,a+W-46,bottom-33,22,14,"^",palette.raised,palette.muted,()->detail(-1));
        button(g,a+W-22,bottom-33,22,14,"v",palette.raised,palette.muted,()->detail(1));
        if(marketFilter==5||!identified){
            text(g,marketFilter==5?"Could also expire or be removed":"View the card in /ah to identify it",a+4,bottom-13,palette.muted,W-(cap!=null&&marketFilter!=5?50:8));
            if(!identified&&cap!=null&&marketFilter!=5)button(g,a+W-41,bottom-17,41,17,"Off",palette.panel,palette.gold,()->{journal().limit(choice,0);toolsFilter();});
            return;
        }
        Obsidian.panel(g,a,bottom-17,W-99,17,palette.raised,0xff625776);
        button(g,a+W-97,bottom-17,54,17,"Watch",palette.primary,palette.onPrimary(),()->{
            try{
                double value=Double.parseDouble(limitBox.getValue().replace(",",""));
                if(value<=0||!Double.isFinite(value)||value>1e16)throw new NumberFormatException();
                journal().limit(choice,value);feedback="";
                if(stats.getCount()>0&&stats.getMin()<=value)journal().notify("AH • "+label+" seen at "+Book.price(stats.getMin())+" each");
            }catch(NumberFormatException ex){feedback="Enter a positive price";}
        });
        button(g,a+W-41,bottom-17,41,17,"Off",palette.panel,palette.gold,()->{journal().limit(choice,0);limitBox.setValue("");feedback="";});
    }
    // These tabs describe possible assignments. They never label a pit as the live Cobalt mine.
    void pitBlocks(GuiGraphicsExtractor g,int a,int b,int W,int end){
        int room=end-b;
        if(room<56){text(g,"PvP • "+Deadlands.rotation(wf.second),a+5,b+4,palette.gold,W-10);return;}
        var pool=Deadlands.POOLS.get(pitVariant);
        var layout=Deadlands.layout(W,room);
        int pitch=layout.pitch(),cols=layout.cols(),cw=(W-6)/cols,per=layout.per();
        int pages=Math.ceilDiv(pool.ores().size(),per);
        blockPage=Math.min(blockPage,pages-1);
        int reserve=pages>1?55:0;
        text(g,Deadlands.rotation(wf.second)+"  •  PvP  /  Prestige 5",a+5,b+4,palette.gold,W-reserve-10);
        if(pages>1)button(g,a+W-54,b+1,51,14,(blockPage+1)+"/"+pages+"  >",palette.selected,palette.accent,()->blockPage=(blockPage+1)%pages);
        b+=17;
        for(int i=0;i<3;i++){
            int k=i,u=a+3+(W-6)*i/3,w=(W-6)*(i+1)/3-(W-6)*i/3-2;
            var option=Deadlands.POOLS.get(i);
            button(g,u,b,w,17,option.tab(),k==pitVariant?palette.primary:palette.raised,
                k==pitVariant?palette.onPrimary():palette.text,()->{pitVariant=k;blockPage=0;});
            if(g.mouseX()>=u&&g.mouseX()<u+w&&g.mouseY()>=b&&g.mouseY()<b+17)
                tip=option.title()+"  /  Possible blocks • check the pit screen";
        }
        b+=20;
        if(layout.hint()){
            text(g,W>=330?"Check the pit screen for its type  •  Base prices in gems":"Check pit screen for type",a+5,b+2,palette.muted,W-9);
            b+=14;
        }
        for(int i=0;i<per&&i+blockPage*per<pool.ores().size();i++){
            var ore=pool.ores().get(i+blockPage*per);
            int u=a+3+cw*(i%cols),v=b+pitch*(i/cols);
            Hit hit=new Hit(u,v,cw-2,pitch-2,()->findBlock(ore.name()));buttons.add(hit);
            boolean hot=hit.at(g.mouseX(),g.mouseY());
            g.fill(u,v,u+cw-2,v+pitch-2,hot?palette.hover:palette.raised);
            String price=ore.price();
            int pw=cw>=136?font.width(price)+9:0;
            int mid=v+pitch/2-1;
            if(!ore.name().equals("Cobalt")||!wf.art.item(g,ore.name(),u+3,mid-8,16))
                g.item(blockIcon(ore.name().equals("Cobalt")?"Lapis Lazuli":ore.name()),u+3,mid-8);
            text(g,ore.name(),u+22,mid-4,palette.text,cw-26-pw);
            if(pw>0)text(g,price,u+cw-pw,mid-4,palette.gold,pw-4);
            if(hot)tip=ore.name()+" • "+ore.rarity()+" • "+price+" gems before bonuses";
        }
    }
    void findBlock(String block){
        query=block;offset=0;selected=null;blockPage=0;
        if(floatingMap()){details=false;drawer=true;}
        rebuildWidgets();
    }
    void blocks(GuiGraphicsExtractor g,int a,int W){
        var p=selected;int b=top()+(floatingMap()?23:0),end=bottom-(floatingMap()?4:43);
        g.fill(a,b,a+W,end,palette.panel);
        if(Deadlands.pit(p)){pitBlocks(g,a,b,W,end);return;}
        int cols=Math.clamp(W/160,1,4),cw=(W-8)/cols;
        int gap=end-b>108?44:20;
        int per=cols*Math.max(1,(end-b-gap-3)/23);
        int pages=Math.max(1,(p.blocks().size()+per-1)/per);
        blockPage=Math.min(blockPage,pages-1);
        text(g,p.blocks().size()+" block types",a+6,b+5,palette.accent,W-60);
        if(pages>1)button(g,a+W-56,b+2,54,15,(blockPage+1)+"/"+pages+"  >",palette.selected,palette.accent,()->blockPage=(blockPage+1)%pages);
        if(gap>20){
            String timer="";
            for(var m:prefs.mines)if(p.name().equalsIgnoreCase(m.name()))timer="   /   "+prefs.reading(m,System.currentTimeMillis()/1000).text();
            text(g,p.type()+timer+"   /   Closest flight • "+wf.atlas.nearestFlight(p.p()).name(),a+6,b+18,palette.text,W-12);
            text(g,"Click a block to find other mines",a+6,b+30,palette.muted,W-12);
        }
        b+=gap;
        if(p.blocks().isEmpty())text(g,"No published block list",a+6,b+5,palette.gold,W-12);
        for(int i=0;i<per&&i+blockPage*per<p.blocks().size();i++){
            String block=p.blocks().get(i+blockPage*per);int u=a+4+cw*(i%cols),v=b+23*(i/cols);
            var item=blockIcon(block);
            Hit hit=new Hit(u,v,cw-2,21,()->findBlock(block));buttons.add(hit);
            g.fill(u,v,u+cw-2,v+21,hit.at(g.mouseX(),g.mouseY())?palette.hover:palette.raised);
            g.item(item,u+3,v+2);text(g,block,u+24,v+6,palette.text,cw-28);
        }
        int mapTop=b+Math.max(1,(p.blocks().size()+cols-1)/cols)*23+5;
        if(!floatingMap()&&end-mapTop>=100){
            if(!manualCamera){
                cx=view().u(p.p());cz=view().v(p.p());
                zoom=Math.clamp(Math.min(W,end-mapTop)/180.,.4,3.0);
            }
            chart=new Chart(a,mapTop,W,end-mapTop,cx,cz,zoom,view(),wf.survey.detail);
            chart.paint(g,wf,p,list,false,null);
            button(g,a+W-56,mapTop+5,50,16,"Center",palette.bg,palette.accent,()->manualCamera=false);
        }
    }

}
