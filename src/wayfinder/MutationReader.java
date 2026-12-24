package wayfinder;

import java.util.*;
import java.util.regex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.dialog.DialogScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.*;
import net.minecraft.server.dialog.body.*;
import net.minecraft.world.item.ItemStack;

// Keep only known enchant metadata and session-local menu icons. Never save stacks.
final class MutationReader {
    record Trait(int cost,String effect,boolean equipped){}
    record Loadout(int level,Map<String,Trait> traits,long seen){
        int used(){return traits.values().stream().filter(Trait::equipped).mapToInt(Trait::cost).sum();}
    }
    record Result(String name,Loadout loadout){}
    static final Pattern LEVEL=Pattern.compile("(?i)mutation level\\s*:?\\s*([0-5])\\s*/\\s*5\\b");
    static final Pattern COST=Pattern.compile("(?i)slots?\\s*:\\s*([1-5])\\b");
    final Map<String,ItemStack> artwork=new HashMap<>();
    Object previous;
    int fingerprint;
    void clear(){previous=null;artwork.clear();fingerprint=0;}
    static String clean(String line){return String.join(" ",Journal.fields(line)).replaceAll("\\s+"," ").strip();}
    static String key(String line){return Atlas.norm(clean(line));}
    static Result parse(List<List<String>> entries,long time){
        for(var header:entries){
            if(header.isEmpty())continue;
            String name=key(header.getFirst());
            var level=LEVEL.matcher(clean(String.join(" ",header)));
            if(!level.find())continue;
            for(var e:Book.all){
                String id=Atlas.norm(e.name());
                if(!name.equals(id)&&!name.matches("tier[ivx]+"+id))continue;
                var traits=new LinkedHashMap<String,Trait>();
                for(var row:entries){
                    if(row.size()<2)continue;
                    String k=key(row.getFirst());
                    for(var m:e.mutations()){
                        if(!k.equals(Atlas.norm(m.name())))continue;
                        StringBuilder effect=new StringBuilder();
                        for(int i=1;i<row.size();i++){
                            String line=clean(row.get(i));if(line.isBlank())continue;
                            var match=COST.matcher(line);
                            if(match.find()){
                                boolean active=row.stream().anyMatch(s->clean(s).equalsIgnoreCase("equipped"));
                                if(effect.length()>0&&effect.length()<260)traits.put(m.name(),new Trait(Integer.parseInt(match.group(1)),effect.toString(),active));
                                break;
                            }
                            if(!effect.isEmpty())effect.append(' ');
                            effect.append(line);
                        }
                    }
                }
                if(traits.size()==e.mutations().size())return new Result(e.name(),new Loadout(Integer.parseInt(level.group(1)),Map.copyOf(traits),time));
            }
        }
        return null;
    }
    static List<String> lines(ItemStack item){
        List<String> r=new ArrayList<>();
        r.add(item.getHoverName().getString(200));
        var lore=item.get(DataComponents.LORE);
        if(lore!=null)for(var line:lore.lines())r.add(line.getString(512));
        return r;
    }
    void sample(Minecraft mc,Journal journal){
        var screen=mc.gui.screen();
        if(!(screen instanceof AbstractContainerScreen<?> menu)){previous=null;return;}
        var slots=menu.getMenu().slots;
        if(slots.size()<44)return;
        var center=lines(slots.get(20).getItem());
        if(!LEVEL.matcher(clean(String.join(" ",center))).find())return;
        List<List<String>> rows=new ArrayList<>();rows.add(center);
        var icons=new HashMap<String,ItemStack>();
        for(int i:new int[]{7,8,16,17,25,26,34,35}){
            var stack=slots.get(i).getItem();if(stack.isEmpty())continue;
            var entry=lines(stack);rows.add(entry);icons.put(key(entry.getFirst()),stack);
        }
        if(previous==screen&&fingerprint==rows.hashCode())return;
        previous=screen;fingerprint=rows.hashCode();record(rows,icons,journal);
    }
    void dialog(DialogScreen<?> screen,Journal journal)throws ReflectiveOperationException{
        var d=DialogText.value(screen);
        var rows=new ArrayList<List<String>>();var icons=new HashMap<String,ItemStack>();
        for(var body:d.common().body()){
            if(rows.size()>=80)break;
            if(body instanceof ItemBody item){
                var stack=item.item().create();var entry=lines(stack);
                rows.add(entry);icons.put(key(entry.getFirst()),stack);
            }
            if(body instanceof PlainMessage m&&m.contents().getString(4096).indexOf("BROWSE")<0){
                m.contents().visitUnbounded((style,text)->{
                    if(style.getHoverEvent() instanceof HoverEvent.ShowText h&&rows.size()<80){
                        var entry=h.value().getString(2048).lines().toList();
                        if(!rows.contains(entry))rows.add(entry);
                    }
                    return Optional.empty();
                },Style.EMPTY);
            }
        }
        if(rows.size()>=6)record(rows,icons,journal);
    }
    void record(List<List<String>> rows,Map<String,ItemStack> icons,Journal journal){
        Result r=parse(rows,System.currentTimeMillis()/1000);
        if(r==null)return;
        journal.data.loadouts.put(r.name,r.loadout);journal.dirty=true;
        for(var label:r.loadout.traits.keySet()){
            var item=icons.get(Atlas.norm(label));
            if(item!=null)artwork.put(r.name+"/"+label,item.copyWithCount(1));
        }
        journal.notify(r.name+" • "+r.loadout.used()+" / "+r.loadout.level+" slots equipped");
    }
}
