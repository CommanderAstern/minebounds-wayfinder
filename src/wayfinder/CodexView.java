package wayfinder;
import static wayfinder.Theme.palette;

import java.util.*;
import net.fabricmc.fabric.api.client.screen.v1.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotGroup;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.inventory.RecipeBookType;
import net.minecraft.world.item.*;
import wayfinder.Codex.*;
import static com.mojang.blaze3d.platform.InputConstants.*;

/** One shared browser for the player's inventory, chest screens and the Wayfinder menu.
 * It never clicks a slot, opens a server menu or synthesizes a key press. */
final class CodexView {
    static boolean supports(Screen screen){
        return screen instanceof InventoryScreen||screen instanceof ContainerScreen||screen instanceof Library;
    }
    static final class Library extends Screen {
        Library(){super(Component.literal("Wayfinder Codex"));}
        @Override public boolean isPauseScreen(){return false;}
    }
    private final Wayfinder wf;
    private final Minecraft mc=Minecraft.getInstance();
    private final Font font=mc.font;
    // Keep only the current popup and tooltip. Wrapping the full lore is
    // independent of scrolling, but live bag text can change on any sample.
    static final class TextBlock {
        private String note;
        private List<String> facts;
        private int width;
        private long second;
        private List<FormattedCharSequence> lines=List.of();
        int intro;
        void clear(){facts=null;note=null;lines=List.of();intro=0;}
        List<FormattedCharSequence> wrap(Font font,String note,List<String> facts,int width,long second){
            if(this.width==width&&this.second==second&&Objects.equals(this.note,note)&&facts.equals(this.facts))return lines;
            var next=new ArrayList<FormattedCharSequence>();
            if(note!=null)next.addAll(font.split(Component.literal(note),width));
            intro=next.size();
            for(String fact:facts)next.addAll(font.split(Component.literal(fact),width));
            this.width=width;this.second=second;this.note=note;this.facts=List.copyOf(facts);
            lines=next;return lines;
        }
    }
    private final TextBlock tooltip=new TextBlock(),body=new TextBlock();
    private Crafting crafts;
    private Codex book;
    private Set<String> saved;
    private final Map<String,ItemStack> models=new HashMap<>();
    private static final Identifier SHEET=Chart.texture("codex_items"),FACES=Chart.texture("codex_faces");
    private record Hit(int x,int y,int w,int h,Entry entry,Runnable run){
        boolean contains(double a,double b){return a>=x&&a<x+w&&b>=y&&b<y+h;}
    }
    private record State(Entry entry,int spot,int scroll,int qty,boolean uses,boolean map,String query,boolean reading,int offset,int copy){}
    private final List<Hit> targets=new ArrayList<>();
    private final SlotHighlight highlight=new SlotHighlight();
    private Hit searchHit;
    private final Deque<State> back=new ArrayDeque<>();
    private final Map<String,Integer> held=new HashMap<>();
    private Entry selected,hover;
    private boolean reading;
    private int lineOffset,lineMax,copy;
    private final List<List<String>> carried=new ArrayList<>();
    private Entry preview;
    private String search="",detail="",hint="";
    private int tab,category,page,bookmarkPage,focus,scroll,spot,qty=1,capacity=1,pinCapacity=1,rowCount=1;
    private int w,h,mx,my,rail,panelX,panelY,panelW,panelH;
    // Bound the inventory browser independently of the full library. All coordinates are GUI pixels.
    record Dock(int width,int top,int height){
        boolean contains(int screenWidth,double x,double y){
            return x>=screenWidth-width&&y>=top&&y<top+height;
        }
    }
    static final int AUTO=1, MIN_COLUMNS=5, MAX_COLUMNS=24, PITCH=19;
    static int maxColumns(int w,boolean shifted){
        int room=(w-(shifted?336:176))/2-8;
        // Keep space for the centered details popup as well as the vanilla inventory.
        return Math.clamp((Math.min(room,(w-232)/2)-10)/PITCH,MIN_COLUMNS,MAX_COLUMNS);
    }
    static Dock inventoryDock(int w,int h,boolean shifted,int columns){
        int room=(w-(shifted?336:176))/2-8;
        int width=columns==AUTO?Math.clamp(w/5,116,186)
            :10+PITCH*Math.clamp(columns,MIN_COLUMNS,maxColumns(w,shifted));
        width=Math.min(room,width);
        return new Dock(width,2,h-4);
    }
    record Grid(int top,int bottom,int cols,int lines){}
    static Grid inventoryGrid(Dock dock,int filterRows,boolean items){
        return inventoryGrid(dock,filterRows,items,0);
    }
    static Grid inventoryGrid(Dock dock,int filterRows,boolean items,int reminderHeight){
        int top=dock.top()+76+15*(filterRows-1),bottom=dock.top()+dock.height()-24-reminderHeight;
        int cols=Math.max(1,(dock.width()-10)/(items?PITCH:56));
        int lines=Math.max(1,(bottom-top)/(items?PITCH:42));
        return new Grid(top,bottom,cols,lines);
    }
    static int hintY(int height,int chestRows){
        int y=height/2+(chestRows==0?83:57+9*chestRows)+6;
        return y+10<=height?y:-1;
    }
    private Dock dock;
    private boolean settings;
    private int columns,limit,settingsGroup,tipMode;
    private boolean frames,lowPower;
    private int backdrop,tileIndex;
    // Tiles may number in the hundreds. Keep the clickable rectangles for the
    // visible page, but always use the live cursor for hover and popup priority.
    private final List<Hit> tileTargets=new ArrayList<>();
    private int lastBag=-1,pressed=-1;
    private boolean savedOnly,uses,map,library,recipeBook,compact,collapsed;
    private List<Entry> results;
    private List<Row> rows=List.of();
    CodexView(Wayfinder wf){this.wf=wf;}
    private int option(Option option){return option.index(wf.prefs);}
    private void readSettings(){
        columns=wf.prefs.num("codexColumns",AUTO,MAX_COLUMNS);
        collapsed=!wf.prefs.on("codexInventory");
        frames=option(Option.FRAMES)!=0;
        lowPower=wf.prefs.on("lowPower");
        backdrop=Codex.background(wf.prefs);
        tipMode=option(Option.TIPS);
    }
    private void prepare(){
        if(book==null){
            crafts=wf.crafting();
            if(crafts==null)return;
            book=crafts.book;
            saved=book.saved(wf.prefs);
        }
        readSettings();
        closeDetails();
        int start=Codex.initialTab(wf.prefs,tab);
        int lastPage=page;
        if(start!=tab||option(Option.QUERY)!=0){
            highlight.reset();
            tab=start;search="";category=0;savedOnly=false;lastPage=0;
        }
        filter();page=lastPage;
        if(library&&!results.isEmpty())open(results.getFirst(),false);
    }
    void attach(Screen screen){
        library=screen instanceof Library;settings=false;
        highlight.detach();searchHit=null;
        pressed=-1;focus(0);hover=null;targets.clear();
        prepare();
        ScreenEvents.remove(screen).register(s->{
            highlight.detach();searchHit=null;
            focus(0);body.clear();tooltip.clear();carried.clear();held.clear();lastBag=-1;
        });
        ScreenEvents.afterExtract(screen).register((s,g)->{
            if(!active(s)){focus(0);return;}
            // Poll only while the current inventory is visible. A closed
            // screen must never steal focus when the worker finishes.
            if(book==null)prepare();
            if(book==null){
                String msg=wf.codexFailed()?"Codex unavailable":"Loading Codex...";
                g.text(font,msg,Math.max(4,g.guiWidth()-font.width(msg)-7),7,palette.text);
                return;
            }
            draw(s,g);
        });
        ScreenMouseEvents.allowMouseClick(screen).register((s,e)->{
            if(!live(s))return true;
            boolean consume=click(e);
            pressed=consume?e.button():-1;
            return !consume;
        });
        ScreenMouseEvents.allowMouseDrag(screen).register((s,e,x,y)->pressed!=e.button());
        ScreenMouseEvents.allowMouseRelease(screen).register((s,e)->{
            if(pressed!=e.button())return true;
            pressed=-1;return false;
        });
        ScreenMouseEvents.allowMouseScroll(screen).register((s,x,y,dx,dy)->!live(s)||!wheel(x,y,dy));
        ScreenKeyboardEvents.allowKeyPress(screen).register((s,e)->!live(s)||!key(e));
        ScreenKeyboardEvents.allowCharType(screen).register((s,e)->{
            if(!live(s)||focus==0)return true;
            String value=input();
            if(e.isAllowedChatCharacter()&&value.length()<56&&!(value.isEmpty()&&e.codepoint()=='/'))
                change(value+e.codepointAsString());
            return false;
        });
    }
    private boolean live(Screen s){return book!=null&&active(s);}
    private boolean active(Screen s){
        return wf.active&&Codex.enabled(wf.prefs)&&mc.player!=null&&mc.gui.screen()==s;
    }
    private boolean pinnedFilter(){return tab==0&&Codex.FILTER[0][category].equals("Pinned");}
    private void quantity(int next){
        qty=Math.clamp(next,1,99);
        if(crafts.quantity(selected.name())>0)crafts.set(selected.name(),qty);
    }
    private void filter(){
        var list=book.filter(tab,category,search,savedOnly?saved:null,crafts.pins());
        results=Codex.sorted(list,option(Option.SORT),saved);
        if(tab!=0)highlight.reset();
        else highlight.update(search,results,!savedOnly&&category==0);
        page=0;
    }
    private void refresh(){rows=selected==null?List.of():book.details(selected,uses,detail);scroll=0;}
    private void closeDetails(){
        reading=false;carried.clear();body.clear();selected=null;back.clear();map=uses=false;focus(0);detail="";rows=List.of();
    }
    private void open(Entry e,boolean showUses){
        if(e==null)return;
        if(selected!=null){
            if(back.size()>=48)back.removeLast();
            back.push(new State(selected,spot,scroll,qty,uses,map,detail,reading,lineOffset,copy));
        }
        reading=false;carried.clear();selected=e;uses=showUses;focus(0);spot=0;map=false;qty=Math.max(1,crafts.quantity(e.name()));detail="";
        if(e.tab()!=0&&!search.isBlank()&&e.rows().stream().anyMatch(r->Codex.lower(r.label()).contains(Codex.lower(search))))detail=search;
        lastBag=-1;
        refresh();
    }
    private void previous(){
        if(reading){reading=false;return;}
        if(map){map=false;return;}
        if(back.isEmpty()){closeDetails();return;}
        var v=back.pop();selected=v.entry;spot=v.spot;qty=crafts.quantity(selected.name());if(qty==0)qty=v.qty;uses=v.uses;map=v.map;detail=v.query;
        focus(0);refresh();scroll=v.scroll;reading=v.reading;lineOffset=v.offset;copy=v.copy;lastBag=-1;
    }
    private void mark(Entry e){
        if(e==null)return;
        if(!saved.remove(e.name()))saved.add(e.name());
        wf.prefs.set("codexPins",String.join("|",saved));
        if(savedOnly||option(Option.SORT)==3)filter();
    }
    private void focus(int field){
        if(focus==field)return;
        focus=field;
        // The SDL client only delivers typed characters while a text owner is active.
        mc.textInputManager().onTextInputFocusChange(this,field!=0);
    }
    private String input(){return focus==1?search:detail;}
    private void change(String text){
        if(focus==1){search=text;filter();}
        else{detail=text;refresh();}
    }
    static int widthStep(KeyEvent e){
        // Some keyboards report the navigation cluster as keypad 4 and 6.
        if(e.key()==KEY_LEFT||e.keycode()==KEYCODE_LEFT||e.key()==KEY_NUMPAD4)return -1;
        if(e.key()==KEY_RIGHT||e.keycode()==KEYCODE_RIGHT||e.key()==KEY_NUMPAD6)return 1;
        return 0;
    }
    private boolean key(KeyEvent e){
        int k=e.key();
        if(settings){
            if(k==KEY_ESCAPE||mc.options.keyInventory.matches(e)){settings=false;return true;}
            int step=widthStep(e);
            if(step!=0)resize(step);
            if(k==KEY_RETURN||k==KEY_NUMPADENTER)settings=false;
            return true;
        }
        if(focus!=0){
            String value=input();
            if(k==KEY_ESCAPE){focus(0);return true;}
            if(k==KEY_RETURN||k==KEY_NUMPADENTER){
                if(focus==1&&!results.isEmpty())open(results.getFirst(),false);
                else if(focus==2&&!rows.isEmpty())follow(rows.getFirst());
                focus(0);return true;
            }
            if(k==KEY_BACKSPACE&&!value.isEmpty())change(e.hasControlDown()?"":value.substring(0,value.offsetByCodePoints(value.length(),-1)));
            if(k==KEY_DELETE||k==KEY_A&&e.hasControlDown())change("");
            return true;
        }
        if(!library&&(collapsed||recipeBook||compact))return false;
        if(k==KEY_ESCAPE||mc.options.keyInventory.matches(e)){
            if(reading){reading=false;return true;}
            if(selected!=null&&!library){closeDetails();return true;}
            if(library){closeLibrary();return true;}
            return false;
        }
        if(option(Option.KEYS)!=0)return selected!=null||library;
        if(k==KEY_SLASH){focus(1);return true;}
        if(k==KEY_LEFT&&selected!=null){previous();return true;}
        if(k==KEY_PAGEDOWN||k==KEY_PAGEUP){turn(k==KEY_PAGEUP?-1:1);return true;}
        Entry target=hover!=null?hover:selected;
        if(target!=null){
            if(k==KEY_A){mark(target);return true;}
            if(k==KEY_R||k==KEY_U){open(target,k==KEY_U&&target.tab()==0);return true;}
        }
        return selected!=null||library;
    }
    private int pages(){return Math.max(1,(results.size()+capacity-1)/capacity);}
    private void turn(int delta){page=Math.clamp(page+delta,0,pages()-1);}
    private void shift(int delta){scroll=Math.clamp(scroll+delta,0,Math.max(0,rows.size()-rowCount));}
    private boolean inside(double x,double y){return selected!=null&&x>=panelX&&x<panelX+panelW&&y>=panelY&&y<panelY+panelH;}
    private boolean wheel(double x,double y,double delta){
        int n=delta>0?-1:1;
        if(settings)return true;
        if(reading&&inside(x,y)){lineOffset=Math.clamp(lineOffset+n*2,0,lineMax);return true;}
        if(inside(x,y)){shift(n*(rows.size()>25?3:1));return true;}
        if(!library&&(collapsed||recipeBook||compact))return false;
        int wheel=option(Option.WHEEL);
        if(wheel==1)n=-n;
        if(dock!=null&&dock.contains(w,x,y)){if(wheel!=2)turn(n);return true;}
        if(option(Option.PINS)==0&&x<rail&&saved.size()>pinCapacity){
            if(wheel==2)return true;
            bookmarkPage=Math.clamp(bookmarkPage+n,0,(saved.size()-1)/pinCapacity);return true;
        }
        return selected!=null||library;
    }
    static boolean bookmarkClick(MouseButtonEvent event){
        return event.buttonInfo().isRightMouse();
    }
    private boolean click(MouseButtonEvent e){
        focus(0);
        for(int i=targets.size()-1;i>=0;i--){
            Hit hit=targets.get(i);
            if(!hit.contains(e.x(),e.y()))continue;
            if(hit==searchHit&&e.isLeftMouse()&&!settings){
                if(highlight.click(e.x(),e.y(),System.nanoTime()/1_000_000))
                    highlight.update(search,results,!savedOnly&&category==0);
            }else highlight.cancelClick();
            if(bookmarkClick(e)&&hit.entry!=null){
                int action=option(Option.RIGHT);
                if(action==0)mark(hit.entry);
                else if(action==1)open(hit.entry,hit.entry.tab()==0);
            }
            else if(e.isLeftMouse()){
                if(hit.run==null)open(hit.entry,false);
                else hit.run.run();
            }
            return true;
        }
        highlight.cancelClick();
        if(selected!=null){
            if(!inside(e.x(),e.y())&&!library&&(dock==null||!dock.contains(w,e.x(),e.y())))closeDetails();
            return true;
        }
        return library||dock!=null&&dock.contains(w,e.x(),e.y());
    }
    private void closeLibrary(){
        if(mc.gui.screen() instanceof Library)mc.gui.screen().onClose();
        else{library=false;closeDetails();targets.clear();}
    }
    private void follow(Row row){
        if(row.label().contains("PvP Mine")){
            var menu=new Menu(wf,2);
            menu.layer=MapIndex.MINES;menu.query=row.label();menu.drawer=true;
            if(mc.gui.screen() instanceof ContainerScreen chest)chest.onClose();
            mc.gui.setScreen(menu);
            return;
        }
        if(row.target().isEmpty()&&selected!=null&&selected.tab()==0&&row.amount()==0){
            readInfo();return;
        }
        if(row.target().startsWith("@")){
            spot=Integer.parseInt(row.target().substring(1));map=true;focus(0);
        }else open(book.entries.get(row.target()),false);
    }
    private String title(ItemStack stack){
        if(stack.isEmpty())return null;
        return book.byTitle.get(Codex.lower(Resale.name(stack.getHoverName().getString(128))));
    }
    private void inventory(){
        if(lastBag>=0&&wf.age-lastBag<8)return;
        lastBag=wf.age;held.clear();carried.clear();
        var bag=mc.player.getInventory();
        for(int i=0;i<bag.getContainerSize();i++){
            var stack=bag.getItem(i);
            String name=title(stack);
            if(name==null)continue;
            held.merge(name,stack.getCount(),Integer::sum);
            if(!reading||!name.equals(selected.name()))continue;
            var lore=stack.get(net.minecraft.core.component.DataComponents.LORE);
            if(lore==null)continue;
            var lines=lore.lines().stream().limit(64).map(l->Codex.loreLine(l.getString(384)))
                .filter(l->!l.isBlank()&&!l.equalsIgnoreCase(name)).toList();
            if(!lines.isEmpty()&&!carried.contains(lines))carried.add(lines);
        }
    }
    private void draw(Screen screen,GuiGraphicsExtractor g){
        targets.clear();searchHit=null;tileIndex=0;preview=hover=null;hint="";dock=null;
        w=g.guiWidth();h=g.guiHeight();mx=g.mouseX();my=g.mouseY();
        boolean shifted=screen instanceof InventoryScreen&&mc.player.getRecipeBook().isOpen(RecipeBookType.CRAFTING);
        recipeBook=shifted&&w<578;
        compact=w<386||h<228;
        g.nextStratum();
        if(!library&&(collapsed||recipeBook||compact)){
            settings=false;focus(0);
            if(selected!=null)closeDetails();
            button(g,w-60,4,56,16,collapsed?"Codex +":"Codex >",palette.selected,palette.accent,()->{
                if(collapsed){collapsed=false;wf.prefs.set("codexInventory",true);}
                if(recipeBook||compact){
                    // On narrow windows keep the chest open behind the full Codex.
                    if(screen instanceof ContainerScreen)library=true;
                    else mc.gui.setScreen(new Library());
                }
            });
            return;
        }
        int center=Math.clamp(w/3,224,366);
        limit=maxColumns(w,shifted);
        dock=library?new Dock(Math.clamp(w/3,108,Math.max(108,w-174)),0,h):inventoryDock(w,h,shifted,columns);
        rail=dock.width();
        if(!library&&!settings&&selected==null&&screen instanceof AbstractContainerScreen<?> container)
            highlight.draw(container,g,book,wf.age);
        if(library)g.fill(0,0,w,h,palette.color(0xed060f19,0x0a0a0a));
        else if(selected!=null)g.fill(0,0,w,h,palette.color(0x9a040911,0x000000));
        panelW=library?Math.min(w-rail-14,Math.max(250,center)):Math.min(center,w-2*rail-8);
        panelH=Math.min(390,h-16);
        if(Obsidian.active()&&selected!=null&&!reading&&!map&&!uses&&selected.category().equals("Recipe"))
            panelH=Math.min(panelH,195+Math.max(1,rows.size())*26);
        panelY=(h-panelH)/2;
        panelX=library?Math.max(4,(w-rail-panelW)/2):(w-panelW)/2;
        if(library&&w-rail-panelW>110)panelX=Math.min(w-rail-panelW-7,panelX+46);
        drawIndex(g);
        if(option(Option.PINS)==0)drawPins(g);
        if(selected!=null){g.nextStratum();drawEntry(g);}
        else if(library)g.centeredText(font,"Choose an entry",w/2,h/2,palette.muted);
        else{
            // 26.4 groups inventory slots by section instead of exposing each as a direct child.
            for(var widget:screen.children()){
                SlotWidget slot=widget instanceof SlotGroup group?group.getHoveredSlot():
                    widget instanceof SlotWidget single?single:null;
                if(slot!=null&&slot.isMouseOver(mx,my)){
                    String n=title(slot.slot().getItem());
                    if(n!=null)hover=book.entries.get(n);
                    break;
                }
            }
            int hintY=hintY(h,screen instanceof ContainerScreen chest?chest.getMenu().getRowCount():0);
            if(!shifted&&hintY>=0&&w-2*rail>206&&option(Option.HINTS)==0&&option(Option.KEYS)==0)
                g.centeredText(font,"R Details   U Uses   A Save   / Search",w/2,hintY,palette.muted);
        }
        if(settings){g.nextStratum();drawSettings(g);}
        if(!hint.isEmpty()){
            g.nextStratum();
            if(preview!=null&&hover==preview){
                int tw=Math.min(240,w-12);
                var lines=tooltip.wrap(font,preview.note(),List.of(),tw-12,wf.second);
                int count=Math.min(3,lines.size()),th=32+10*count;
                int x=mx>tw+10?mx-tw-6:Math.min(w-tw-4,mx+8),y=Math.clamp(my+9,4,h-th-4);
                box(g,x,y,tw,th,palette.color(0xff425d6d,0x5a5a5a),palette.color(0xff0a1624,palette.bg));
                g.fill(x,y,x+2,y+th,palette.accent);
                text(g,preview.name(),x+6,y+5,palette.accent,tw-11);
                text(g,preview.sub(),x+6,y+16,palette.muted,tw-11);
                for(int i=0;i<count;i++)g.text(font,lines.get(i),x+6,y+28+10*i,palette.text);
            }else{
                int tw=Math.min(w-12,font.width(hint)+10),x=Math.clamp(mx+8,3,w-tw-3),y=my>h-32?my-20:my+10;
                box(g,x,y,tw,16,palette.color(0xff425d6d,0x5a5a5a),palette.color(0xff0a1624,palette.bg));
                text(g,hint,x+5,y+4,palette.text,tw-8);
            }
        }
    }
    private static void box(GuiGraphicsExtractor g,int x,int y,int w,int h,int border,int fill){
        if(Obsidian.active()){Obsidian.panel(g,x,y,w,h,fill,border);return;}
        g.fill(x,y,x+w,y+h,border);g.fill(x+1,y+1,x+w-1,y+h-1,fill);
    }
    private void text(GuiGraphicsExtractor g,String s,int x,int y,int c,int limit){
        if(limit<=0||s.isEmpty())return;
        String line=font.width(s)>limit?font.plainSubstrByWidth(s,Math.max(1,limit-6))+"…":s;
        g.text(font,line,x,y,c);
    }
    private boolean hit(int x,int y,int width,int height,String title,Entry e,Runnable action){
        var target=new Hit(x,y,width,height,e,action);
        targets.add(target);
        boolean over=target.contains(mx,my);
        if(over){hint=title;hover=e;}
        return over;
    }
    private void button(GuiGraphicsExtractor g,int x,int y,int width,int height,String label,int bg,int fg,Runnable run){
        boolean over=hit(x,y,width,height,font.width(label)>width-4?label:"",null,run);
        Obsidian.button(g,x,y,width,height,bg,over);
        String value=font.plainSubstrByWidth(label,Math.max(1,width-2));
        g.centeredText(font,value,x+width/2,y+(height-8)/2,fg);
    }
    // Draw a seven-pixel pushpin independently of the active server font.
    private static void pushpin(GuiGraphicsExtractor g,int x,int y,int ink){
        g.fill(x+3,y+5,x+4,y+9,palette.text);
        g.fill(x+1,y,x+6,y+1,ink);
        g.fill(x+2,y+1,x+5,y+4,ink);
        g.fill(x+1,y+4,x+6,y+5,ink);
        g.fill(x,y+5,x+7,y+6,ink);
        g.fill(x+2,y+1,x+3,y+3,palette.text);
    }
    private void pinButton(GuiGraphicsExtractor g,int x,int y,int width,int height,String label,int bg,int fg,Runnable run){
        if(width<font.width(label)+14){
            button(g,x,y,width,height,label,bg,fg,run);
            return;
        }
        boolean over=hit(x,y,width,height,"",null,run);
        Obsidian.button(g,x,y,width,height,bg,over);
        int left=x+(width-font.width(label)-11)/2;
        pushpin(g,left,y+(height-9)/2,Obsidian.active()?palette.gold:fg);
        g.text(font,label,left+11,y+(height-8)/2,fg);
    }
    private void field(GuiGraphicsExtractor g,int x,int y,int width,int id,String placeholder){
        String value=id==1?search:detail;
        boolean chosen=focus==id;
        if(chosen)mc.textInputManager().setTextInputArea(x+4,y+2,width-8,13);
        boolean items=id==1&&!library&&tab==0;
        boolean lit=items&&highlight.enabled();
        String help=items&&!lit&&!chosen?"Double-click to highlight matching slots":"";
        hit(x,y,width,17,help,null,()->focus(id));
        if(items)searchHit=targets.getLast();
        box(g,x,y,width,17,lit?palette.gold:chosen?palette.accent:palette.hover,palette.color(0xff081320,0x0a0a0a));
        if(value.isEmpty()&&!chosen)text(g,placeholder,x+5,y+5,palette.muted,width-8);
        else{
            while(!value.isEmpty()&&font.width(value)>width-29)value=value.substring(value.offsetByCodePoints(0,1));
            text(g,value+(chosen?"_":""),x+5,y+5,palette.text,width-20);
            button(g,x+width-15,y+1,14,15,"×",palette.panel,palette.muted,()->{focus(id);change("");});
        }
    }
    private void art(GuiGraphicsExtractor g,Entry e,int x,int y,int size){
        if(e.icon()<0){
            var stack=models.computeIfAbsent(e.vanilla(),k->
                BuiltInRegistries.ITEM.getOptional(Identifier.withDefaultNamespace(k)).orElse(Items.BRICKS).getDefaultInstance());
            g.item(stack,x+(size-16)/2,y+(size-16)/2);
            return;
        }
        sheetIcon(g,e,x,y,size);
    }
    static void sheetIcon(GuiGraphicsExtractor g,Entry e,int x,int y,int size){
        int c=e.tab()==0?32:20,r=e.tab()==0?33:11;
        float u=(e.icon()%c)/(float)c,v=(e.icon()/c)/(float)r;
        g.blit(e.tab()==0?SHEET:FACES,x,y,x+size,y+size,u,u+1f/c,v,v+1f/r);
    }
    private void tile(GuiGraphicsExtractor g,Entry e,int x,int y,int width,int height,boolean label,boolean pin){
        Hit rect=tileIndex<tileTargets.size()?tileTargets.get(tileIndex):null;
        if(rect==null||rect.entry!=e||rect.x!=x||rect.y!=y||rect.w!=width||rect.h!=height){
            rect=new Hit(x,y,width,height,e,null);
            if(tileIndex==tileTargets.size())tileTargets.add(rect);
            else tileTargets.set(tileIndex,rect);
        }
        tileIndex++;targets.add(rect);
        boolean hot=rect.contains(mx,my);
        if(hot){
            hover=e;
            hint=tipMode==2?"":tipMode==1?e.shortTitle():e.name()+"  ·  "+e.sub();
            if(tipMode==0&&e.tab()==0)preview=e;
        }
        boolean active=e==selected;
        if(lowPower&&!hot&&!active){
            if(library||pin||frames)g.fill(x,y,x+width,y+height,palette.raised);
        }else if(Obsidian.active()&&!library&&!hot&&!active&&!label){
            if(pin||frames)Obsidian.panel(g,x,y,width,height,palette.panel,0xff524761);
            else if(backdrop!=0)g.fill(x,y,x+width,y+height,0x4810091d);
        }else if(library||frames||hot||active)
            box(g,x,y,width,height,active||hot?palette.accent:palette.color(0xff314859,0x414141),active?palette.selected:hot?palette.hover:palette.color(0xff1d3042,palette.raised));
        else if(pin)g.fill(x,y,x+width,y+height,palette.color(0x990b1621,palette.bg));
        int size=!library&&e.tab()==0&&!pin?16:Math.min(52,Math.min(width-4,height-(label?15:4)));
        art(g,e,x+(width-size)/2,y+(height-size-(label?11:0))/2,size);
        if(label)text(g,e.name(),x+4,y+height-11,active?palette.accent:palette.text,width-7);
        if(crafts.quantity(e.name())>0){
            g.fill(x,y,x+9,y+11,palette.color(0xf00b1621,palette.bg));
            pushpin(g,x+1,y+1,palette.accent);
        }
        if(!pin&&saved.contains(e.name()))g.text(font,"★",x+width-9,y+1,palette.gold);
    }
    private void drawPins(GuiGraphicsExtractor g){
        int width=Math.min(rail-8,(selected!=null||library)?panelX-9:rail-8);
        if(width<46)return;
        if(!library&&saved.isEmpty())return;
        int top=dock.top();
        boolean strip=Obsidian.active()&&!library;
        width=strip?(saved.size()>(dock.height()-56)/25?50:25):Math.min(width,library?197:120);
        if(strip){
            int high=Math.min(dock.height()-4,27+25*Math.min(saved.size(),(dock.height()-56)/25));
            top+=Math.max(0,(dock.height()-high)/2);
            Obsidian.frame(g,3,top,width+4,high,palette.bg);
            g.centeredText(font,"★",5+width/2,top+7,palette.gold);
        }else text(g,"★ Bookmarks",7,top+8,palette.gold,width);
        int cols=Math.max(1,width/23),size=width/cols;
        pinCapacity=cols*Math.max(1,(dock.height()-56)/size);
        bookmarkPage=Math.min(bookmarkPage,Math.max(0,(saved.size()-1)/pinCapacity));
        int i=0;
        for(String name:saved){
            int idx=i++-bookmarkPage*pinCapacity;
            if(idx<0)continue;
            if(idx>=pinCapacity)break;
            tile(g,book.entries.get(name),6+(idx%cols)*size,top+23+(idx/cols)*size,size-2,size-2,false,true);
        }
        if(saved.size()>pinCapacity){
            button(g,6,dock.top()+dock.height()-32,19,14,"<",palette.panel,palette.accent,()->bookmarkPage=Math.max(0,bookmarkPage-1));
            button(g,27,dock.top()+dock.height()-32,19,14,">",palette.panel,palette.accent,()->bookmarkPage++);
        }
        if(library&&width>86&&option(Option.HINTS)==0)text(g,"Use Save in the popup",6,h-13,palette.muted,width);
    }
    private void resize(int delta){
        int current=(rail-10)/PITCH;
        int next=delta==0?AUTO:Math.clamp(current+delta,MIN_COLUMNS,limit);
        if(delta!=0&&(next==current||limit<MIN_COLUMNS))return;
        if(next==columns)return;
        columns=next;
        wf.prefs.set("codexColumns",columns);
    }
    private void drawGear(GuiGraphicsExtractor g,int x,int y){
        boolean hot=hit(x,y,18,14,"Codex settings",null,()->settings=!settings);
        Obsidian.button(g,x,y,18,14,settings?palette.selected:palette.raised,hot);
        int ink=hot||settings?palette.accent:palette.text;
        // Pixel gear, independent of the server font's Unicode coverage.
        for(int i=0;i<GEAR.length;i++)for(int j=0;j<9;j++)
            if((GEAR[i]&(1<<j))!=0)g.fill(x+5+j,y+2+i,x+6+j,y+3+i,ink);
    }
    private static final int[] GEAR={56,186,254,455,455,455,254,186,56};
    private void drawSettings(GuiGraphicsExtractor g){
        int width=166,x=w-width-3,y=dock.top()+20;
        // Let the first outside click dismiss the popover without picking up a stack.
        hit(0,0,w,h,"",null,()->settings=false);
        box(g,x,y,width,198,palette.selected,palette.bg);
        hit(x,y,width,198,"",null,()->{});
        int n=(rail-10)/PITCH;
        text(g,"Grid width",x+7,y+7,palette.accent,72);
        text(g,columns==AUTO?"Automatic":n<columns?"Screen limit":"Custom",x+86,y+7,palette.muted,75);
        button(g,x+6,y+20,18,16,"–",palette.raised,n>MIN_COLUMNS?palette.text:palette.muted,()->resize(-1));
        g.centeredText(font,n+" cols",x+55,y+24,palette.text);
        button(g,x+86,y+20,18,16,"+",palette.raised,n<limit?palette.text:palette.muted,()->resize(1));
        button(g,x+108,y+20,52,16,"Auto",columns==AUTO?palette.selected:palette.raised,palette.accent,()->resize(0));
        for(int col=0;col<2;col++){
            int group=col;
            button(g,x+6+col*78,y+42,76,16,col==0?"Display":"Controls",col==settingsGroup?palette.selected:palette.panel,
                col==settingsGroup?palette.accent:palette.muted,()->settingsGroup=group);
        }
        for(int i=0;i<Option.PER_GROUP;i++){
            var opt=Option.ALL[settingsGroup*Option.PER_GROUP+i];
            int row=y+62+i*18;
            button(g,x+6,row,154,17,"",palette.panel,palette.text,()->{
                opt.next(wf.prefs);readSettings();
                if(opt==Option.SORT)filter();
            });
            String value=opt.value(wf.prefs);
            int len=font.width(value);
            text(g,opt.label,x+11,row+5,palette.text,139-len);
            text(g,value,x+155-len,row+5,palette.accent,len);
        }
        button(g,x+6,y+175,154,17,"Done",palette.selected,palette.accent,()->settings=false);
    }
    private static final String[] STOP_ONE={"Double-click again to stop highlighting"};
    private static final String[] STOP_TWO={"Double-click again","to stop highlighting"};
    private static final String[] STOP_THREE={"Double-click","again to stop","highlighting"};
    private int reminder(GuiGraphicsExtractor g,int x,int end,int width){
        if(library||tab!=0||!highlight.enabled())return 0;
        var lines=font.width(STOP_ONE[0])<=width-6?STOP_ONE:
            Math.max(font.width(STOP_TWO[0]),font.width(STOP_TWO[1]))<=width-6?STOP_TWO:STOP_THREE;
        int height=4+lines.length*10,y=end-23-height;
        g.fill(x,y,x+width,y+height,palette.panel);
        for(int i=0;i<lines.length;i++)g.centeredText(font,lines[i],x+width/2,y+3+i*10,palette.gold);
        return height;
    }
    private void drawIndex(GuiGraphicsExtractor g){
        int left=w-rail,x=left+5,width=rail-10,base=dock.top(),end=base+dock.height();
        if(Obsidian.active()){
            int face=library?palette.bg:backdrop;
            if(face!=0)Obsidian.frame(g,left,base,rail,end-base,face);
        }else if(library)g.fill(left,base,w,end,palette.color(0xf50e1b29,palette.bg));
        else if(backdrop!=0)g.fill(left,base,w,end,backdrop);
        if(!Obsidian.active())g.fill(left,base,w,base+1,palette.primary);
        text(g,"CODEX",x+2,base+7,palette.accent,46);
        int space=width-(library?89:110);
        if(space>=24){
            String title=Codex.TABS[tab];
            if(results.size()==1)title=title.substring(0,title.length()-1);
            text(g,results.size()+(space>=54?" "+title:""),x+45,base+7,palette.muted,space);
        }
        if(!library)drawGear(g,w-65,base+4);
        button(g,w-44,base+4,18,14,"★",savedOnly?palette.selected:palette.raised,savedOnly?palette.gold:palette.muted,()->{savedOnly=!savedOnly;filter();});
        button(g,w-23,base+4,18,14,library?"×":"–",palette.raised,palette.text,()->{
            if(library)closeLibrary();
            else{collapsed=true;wf.prefs.set("codexInventory",false);closeDetails();}
        });
        for(int i=0;i<3;i++){
            int k=i,a=x+i*width/3,b=x+(i+1)*width/3;
            button(g,a,base+21,b-a-1,16,Codex.TABS[i],tab==i?(Obsidian.active()?palette.primary:palette.selected):palette.panel,tab==i&&!Obsidian.active()?palette.accent:palette.text,()->{
                tab=k;category=0;search="";savedOnly=false;filter();closeDetails();
                if(library&&!results.isEmpty())open(results.getFirst(),false);
            });
            if(tab==i&&!Obsidian.active())g.fill(a,base+36,b-1,base+37,palette.primary);
        }
        String[] categories=Codex.FILTER[tab];
        int perLine=width<(tab==0?210:156)?3:categories.length;
        for(int i=0;i<categories.length;i++){
            int k=i,a=x+i%perLine*width/perLine,b=x+(i%perLine+1)*width/perLine;
            String label=categories[i];
            if(font.width(label)>b-a-4)label=switch(label){
                case "Pinned"->"Pins";case "Recipe"->"Craft";case "Aggressive"->"Aggro";case "Reactive"->"React";case "Passive"->"Calm";case "Wildlife"->"Wild";default->label;};
            int y=base+40+i/perLine*15,bg=category==i?palette.raised:palette.bg,fg=category==i?palette.gold:palette.muted;
            Runnable choose=()->{category=k;if(pinnedFilter()){savedOnly=false;search="";}filter();};
            if(categories[i].equals("Pinned"))pinButton(g,a,y,b-a-1,14,label,bg,fg,choose);
            else button(g,a,y,b-a-1,14,label,bg,fg,choose);
        }
        int filterRows=1+(categories.length-1)/perLine;
        Grid grid;
        if(library){
            int top=base+57+15*(filterRows-1),bottom=end-45;
            int high=tab==0?Math.clamp(h/18,22,33):Math.clamp(h/10,46,66);
            grid=new Grid(top,bottom,Math.max(1,width/(tab==0?high:Math.max(55,high+14))),Math.max(1,(bottom-top)/high));
        }else grid=inventoryGrid(dock,filterRows,tab==0,reminder(g,x,end,width));
        int top=grid.top(),bottom=grid.bottom(),cols=grid.cols(),lines=grid.lines();
        int first=page*capacity;
        capacity=cols*lines;page=first/capacity;turn(0);
        int start=page*capacity;
        boolean names=tab!=0&&option(Option.NAMES)==0;
        for(int i=0;i<capacity&&start+i<results.size();i++){
            int a=x+i%cols*width/cols,b=x+(i%cols+1)*width/cols;
            int y=top+i/cols*(bottom-top)/lines,t=top+(i/cols+1)*(bottom-top)/lines;
            tile(g,results.get(start+i),a,y,b-a-1,t-y-1,names,false);
        }
        if(results.isEmpty()){
            if(pinnedFilter()&&crafts.pins().isEmpty()){
                text(g,"No pins yet",x+3,top+8,palette.accent,width-6);
                text(g,"Recipe > Pin recipe",x+3,top+22,palette.muted,width-6);
                button(g,x,top+38,width,16,"Recipes",palette.selected,palette.accent,()->{category=1;search="";savedOnly=false;filter();});
            }else{
                text(g,savedOnly?"No bookmarks":"No matches",x+3,top+9,palette.muted,width-6);
                button(g,x,top+23,width,16,"Reset",palette.selected,palette.accent,()->{savedOnly=false;category=0;search="";filter();});
            }
        }
        int pager=library?end-41:top-19;
        button(g,x,pager,20,15,"<",palette.raised,palette.text,()->turn(-1));
        button(g,w-25,pager,20,15,">",palette.raised,palette.text,()->turn(1));
        g.centeredText(font,(page+1)+" / "+pages(),x+width/2,pager+4,palette.muted);
        field(g,x,end-21,width,1,tab==0?(option(Option.KEYS)==0?"/  ":"")+"Search items…":tab==1?"NPC or stock…":"Mob or drop…");
    }
    private void readInfo(){
        focus(0);lineOffset=copy=0;lastBag=-1;reading=true;
    }
    private void drawInfo(GuiGraphicsExtractor g,Entry e,int x,int top,int width,int bottom){
        int right=x+width;
        inventory();
        int count=carried.size();
        if(copy>count){copy=0;lineOffset=0;}
        if(count>0){
            int half=width/2;
            button(g,x,top,half-1,16,"Guide",copy==0?palette.selected:palette.panel,copy==0?palette.accent:palette.text,()->{copy=0;lineOffset=0;});
            String label=count==1?"In bag":copy==0?"In bag ("+count+")":"Bag "+copy+"/"+count+" >";
            button(g,x+half+1,top,width-half-1,16,label,copy>0?palette.selected:palette.panel,copy>0?palette.accent:palette.text,
                ()->{copy=copy%count+1;lineOffset=0;});
            top+=19;
        }
        var lines=body.wrap(font,copy==0?e.note():null,copy==0?e.facts():carried.get(copy-1),width-12,wf.second);
        int intro=body.intro;
        int visible=Math.max(1,(bottom-top-25)/12);
        lineMax=Math.max(0,lines.size()-visible);
        lineOffset=Math.clamp(lineOffset,0,lineMax);
        for(int i=0;i<visible&&i+lineOffset<lines.size();i++){
            int row=i+lineOffset,y=top+i*12;
            if(row>=intro)g.fill(x,y,right,y+12,(row-intro)%2==0?palette.panel:palette.raised);
            g.text(font,lines.get(row),x+5,y+2,row<intro?palette.accent:palette.text);
        }
        int controls=bottom-17;
        button(g,x,controls,width-46,17,"Back to details",palette.selected,palette.accent,()->reading=false);
        if(lineMax>0){
            button(g,right-42,controls,19,17,"▲",palette.panel,palette.text,()->lineOffset=Math.max(0,lineOffset-visible));
            button(g,right-20,controls,19,17,"▼",palette.panel,palette.text,()->lineOffset=Math.min(lineMax,lineOffset+visible));
        }
    }
    private void drawEntry(GuiGraphicsExtractor g){
        int x=panelX+8,y=panelY,width=panelW-16,right=x+width,bottom=y+panelH-8;
        var e=selected;
        int accent=e.tab()==1||e.category().startsWith("Shop")?palette.gold:e.tab()==2||e.category().equals("Drops")?palette.color(0xffc6a7ff,0xffa4d8):palette.accent;
        // Shield the inventory and any covered tiles even between mouse moves.
        hit(panelX,panelY,panelW,panelH,"",null,()->{});
        if(Obsidian.active())Obsidian.frame(g,panelX,y,panelW,panelH,palette.bg);
        else{
            g.fill(panelX-2,y-2,panelX+panelW+2,y+panelH+2,palette.color(0x92020a10,0x000000));
            box(g,panelX,y,panelW,panelH,palette.color(0xff426276,0x575757),palette.bg);
            g.fill(panelX,y,panelX+panelW,y+2,accent);
        }
        button(g,x,y+5,17,14,"<",palette.panel,palette.muted,this::previous);
        text(g,reading?"ITEM INFO":map?"LOCATION":uses?"USED IN":e.category().toUpperCase(Locale.ROOT),x+23,y+8,accent,width-113);
        boolean pinned=saved.contains(e.name());
        button(g,right-84,y+5,63,14,pinned?"★ Saved":"☆ Save",palette.panel,pinned?palette.gold:palette.muted,()->mark(e));
        button(g,right-17,y+5,17,14,"×",palette.raised,palette.text,this::closeDetails);
        box(g,x,y+24,36,36,accent,palette.raised);
        art(g,e,x+3,y+27,30);
        text(g,e.name(),x+44,y+30,palette.text,width-44);
        text(g,e.sub(),x+44,y+45,palette.muted,width-44);
        if(hit(x,y+24,width,36,e.name()+" · "+e.sub(),e,()->mark(e)))hint+=" · A to save";
        int top=y+66;
        if(reading){drawInfo(g,e,x,top,width,bottom);return;}
        boolean has=!uses&&!e.spots().isEmpty();
        if(has){
            int count=e.spots().size();
            spot=Math.clamp(spot,0,count-1);
            var p=e.spots().get(spot);
            var dest=p.place(e.name());
            var pt=dest.p();
            int a=bottom-49;
            Obsidian.panel(g,x,a,width,29,palette.panel,0xff574967);
            int len=width-(count>1?75:6);
            text(g,p.label(),x+5,a+4,palette.text,len-4);
            text(g,pt.coords(),x+5,a+16,palette.muted,len-4);
            hit(x,a,len,29,p.label(),null,()->map=!map);
            if(count>1){
                button(g,right-73,a+6,15,16,"<",palette.raised,palette.accent,()->spot=Math.floorMod(spot-1,count));
                g.centeredText(font,(spot+1)+"/"+count,right-36,a+10,palette.muted);
                button(g,right-15,a+6,15,16,">",palette.raised,palette.accent,()->spot=(spot+1)%count);
            }
            button(g,x,bottom-17,width/2-2,17,map?"Details":"Show on map",palette.raised,palette.text,()->map=!map);
            button(g,x+width/2+1,bottom-17,width-width/2-1,17,"Navigate",palette.selected,palette.accent,()->{
                wf.start(dest);mc.gui.screen().onClose();
            });
            bottom=a-5;
            if(map){
                Relief view=Relief.view(true);
                new Chart(x,top,width,Math.max(25,bottom-top),view.u(pt),view.v(pt),1.85,view,null)
                    .paint(g,wf,dest,List.of(),false,null);
                return;
            }
        }
        if(!uses&&e.tab()==0){
            int available=width-43;
            var lines=body.wrap(font,e.note(),List.of(),available,wf.second);
            int count=Math.min(2,lines.size());
            g.fill(x,top,right,top+22,palette.panel);
            for(int i=0;i<count;i++)g.text(font,lines.get(i),x+3,top+2+i*10,palette.text);
            hit(x,top,width,22,"Read the full description",null,this::readInfo);
            button(g,right-37,top+3,35,16,"Info >",palette.selected,palette.accent,this::readInfo);
            top+=25;
        }else if(!uses&&!e.note().isEmpty()){
            int n=0;
            for(var line:body.wrap(font,e.note(),List.of(),width,wf.second)){
                if(++n>2)break;
                g.text(font,line,x,top,palette.muted);top+=10;
            }
            top+=3;
        }
        boolean amounts=!uses&&e.rows().stream().anyMatch(r->r.amount()>0);
        if(amounts){
            inventory();
            button(g,x,top,15,15,"–",palette.raised,palette.text,()->quantity(qty-1));
            g.centeredText(font,"×"+qty,x+31,top+4,palette.text);
            button(g,x+48,top,15,15,"+",palette.raised,palette.text,()->quantity(qty+1));
            boolean recipe=Crafting.recipe(e);
            if(recipe){
                boolean tracked=crafts.quantity(e.name())>0;
                pinButton(g,right-76,top,76,15,tracked?"Unpin":"Pin recipe",tracked?palette.selected:Obsidian.active()?palette.primary:palette.raised,Obsidian.active()?palette.text:palette.accent,()->{
                    crafts.set(e.name(),tracked?0:qty);
                    if(pinnedFilter())filter();
                });
            }
            if(width>216||!recipe)text(g,"Have / Need",x+70,top+4,palette.muted,width-(recipe?151:70));
            top+=18;
        }
        if(e.tab()!=0&&(e.rows().size()>6||!detail.isEmpty())){
            field(g,x,top,width,2,e.tab()==1?"Search stock…":"Find a drop…");top+=21;
        }
        int rowH=h<300?21:26;
        rowCount=Math.max(1,(bottom-top-17)/rowH);
        shift(0);
        String heading=e.tab()==1?(e.rows().isEmpty()?"Services":"Shop stock"):e.tab()==2?"Drops":uses?"Used in":e.category().equals("Recipe")?"Ingredients":"Details";
        text(g,heading+"  ·  "+rows.size(),x,top+3,accent,width-60);
        if(rows.size()>rowCount){
            button(g,right-41,top,19,13,"▲",palette.panel,palette.text,()->shift(-rowCount));
            button(g,right-19,top,19,13,"▼",palette.panel,palette.text,()->shift(rowCount));
        }
        top+=16;
        if(rows.isEmpty())text(g,uses?"No linked recipes":detail.isEmpty()?"No entries recorded":"No matches",x,top+5,palette.muted,width);
        for(int i=0;i<rowCount&&i+scroll<rows.size();i++){
            var row=rows.get(i+scroll);
            Entry target=book.entries.get(row.target());
            int at=top+i*rowH;
            String cost=row.label().contains("PvP Mine")?"7 pits >":row.cost();
            int tone=palette.gold;
            if(row.amount()>0){
                long want=(long)row.amount()*qty;
                int count=held.getOrDefault(row.target(),0);
                boolean gems=row.label().equals("Gems");
                cost=gems?String.format(Locale.ROOT,"%,d",want):count+" / "+want;
                if(!gems&&count>=want)tone=Obsidian.active()?0xff96e88f:palette.accent;
            }
            String tip=row.label()+"  "+row.info()+"  "+cost;
            boolean hot=hit(x,at,width-3,rowH-1,tip,target,()->follow(row));
            Obsidian.button(g,x,at,width-3,rowH-1,palette.raised,hot);
            int label=x+5;
            if(target!=null){
                art(g,target,label,at+(rowH-17)/2,17);
                label+=22;
            }
            int cw=Math.min(width/2,font.width(cost));
            text(g,cost,right-8-cw,at+(rowH-8)/2,tone,cw);
            int limit=right-14-cw-label;
            text(g,row.label(),label,at+(row.info().isEmpty()?(rowH-8)/2:rowH/2-9),palette.text,limit);
            if(!row.info().isEmpty())text(g,row.info(),label,at+rowH/2+1,palette.muted,limit);
        }
        if(rows.size()>rowCount){
            int a=rowCount*rowH;
            g.fill(right-2,top+a*scroll/rows.size(),right,top+a*(scroll+rowCount)/rows.size(),accent);
        }
    }
}
