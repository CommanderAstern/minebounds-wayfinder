package wayfinder;

import java.util.*;
import java.util.regex.Pattern;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotGroup;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import static wayfinder.Theme.palette;

/** Local, visual search over the slots of the currently open container. */
final class SlotHighlight {
    private boolean enabled,armed;
    private long lastClick;
    private double x,y;
    private String query="";
    private boolean includeUnknown;
    private final Set<String> matches=new HashSet<>();
    private final Map<ItemStack,Boolean> cache=new IdentityHashMap<>();
    private int lastSample=-1;

    boolean enabled(){return enabled;}
    boolean searching(){return enabled&&!query.isEmpty();}
    void cancelClick(){armed=false;}
    boolean click(double x,double y,long now){
        if(armed&&now-lastClick>=0&&now-lastClick<=300&&Math.abs(x-this.x)<=5&&Math.abs(y-this.y)<=5){
            armed=false;
            enabled=!enabled;
            return true;
        }
        armed=true;
        this.x=x;this.y=y;lastClick=now;
        return false;
    }
    void detach(){
        cancelClick();
        cache.clear();matches.clear();query="";lastSample=-1;
    }
    void reset(){detach();enabled=false;}
    void update(String text,List<Codex.Entry> results,boolean all){
        detach();
        if(!enabled||text.isBlank())return;
        query=Codex.lower(text.strip());
        includeUnknown=all;
        for(var e:results)matches.add(e.name());
    }
    boolean matches(Codex book,ItemStack stack){
        if(!searching()||stack.isEmpty())return false;
        String title=Codex.lower(Resale.name(stack.getHoverName().getString(128)));
        String key=book.byTitle.get(title);
        if(key==null&&title.endsWith(" card"))key=card(book,title,stack);
        // An item missing from the bundled guide can still be found by its visible name.
        return key==null?includeUnknown&&title.contains(query):matches.contains(key);
    }
    private static final Pattern NUMBER=Pattern.compile("(?i)\\bMB01\\s*[-–—:]?\\s*#?([0-9]{1,2})\\s*/\\s*67\\b");
    private static String card(Codex book,String title,ItemStack stack){
        var lore=stack.get(DataComponents.LORE);
        if(lore==null||lore.lines().size()>64)return null;
        String found=null;
        for(var line:lore.lines()){
            var number=NUMBER.matcher(Resale.clean(line.getString(256)));
            while(number.find()){
                String key=book.cardTitles.get(Integer.parseInt(number.group(1)));
                if(key==null||!Codex.lower(key).startsWith(title+" · ")||found!=null&&!found.equals(key))return null;
                found=key;
            }
        }
        return found;
    }
    void draw(AbstractContainerScreen<?> screen,GuiGraphicsExtractor g,Codex book,int age){
        if(!searching()||!screen.getMenu().getCarried().isEmpty())return;
        // Slot widgets already account for GUI scale, chest size and recipe book position.
        // Reuse decisions between ticks. Moving a different stack into a slot is immediate.
        if(lastSample<0||age<lastSample||age-lastSample>=8){cache.clear();lastSample=age;}
        for(var child:screen.children()){
            if(child instanceof SlotGroup group&&group.isVisible()){
                var slots=group.children();
                for(int i=0;i<slots.size();i++)drawSlot(slots.get(i),g,book);
            }else if(child instanceof SlotWidget widget)drawSlot(widget,g,book);
        }
    }
    private void drawSlot(SlotWidget widget,GuiGraphicsExtractor g,Codex book){
        if(!widget.isVisible()||!widget.slot().isActive())return;
        var stack=widget.slot().getItem();
        if(stack.isEmpty())return;
        Boolean match=cache.get(stack);
        if(match==null){match=matches(book,stack);cache.put(stack,match);}
        int x=widget.getX(),y=widget.getY();
        if(match)g.outline(x,y,18,18,palette.gold);
        else g.fill(x+1,y+1,x+17,y+17,0xb0090811);
    }
}
