package wayfinder;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

// Resolve names against the active resource pack. No textures or player
// inventory stacks are exported. A missing model falls back to a map symbol.
final class PackArt {
    final Map<String,ItemStack> models=new HashMap<>();
    final Map<String,ItemStack> items=new HashMap<>();
    void clear(){models.clear();items.clear();}
    static String slug(String name){
        return name.toLowerCase(Locale.ROOT).replace("'","").replaceAll("[^a-z0-9]+","_").replaceAll("^_|_$","");
    }
    static String head(String name){
        String key=slug(name);
        return switch(key){
            case "crystal_elk","feral_elk" -> "elk";
            case "albino_rat","sewer_rat","vampire_rat" -> "rat";
            case "grizzly_bear","black_bear","dire_bear" -> "bears";
            case "giant_ent" -> "ent";
            case "glimmerbug" -> "lavafly";
            default -> key;
        };
    }
    ItemStack model(String ns,String name){
        if(name.isEmpty()||name.length()>112)return ItemStack.EMPTY;
        String key=ns+":"+name;
        return models.computeIfAbsent(key,ignored->{
            try{
                var mgr=Minecraft.getInstance().getResourceManager();
                if(mgr.getResource(Identifier.fromNamespaceAndPath(ns,"items/"+name+".json")).isEmpty())return ItemStack.EMPTY;
                var icon=new ItemStack(Items.PAPER);
                icon.set(DataComponents.ITEM_MODEL,Identifier.fromNamespaceAndPath(ns,name));
                return icon;
            }catch(RuntimeException e){return ItemStack.EMPTY;}
        });
    }
    void remember(String name,ItemStack stack){
        if(stack.isEmpty()||name.isBlank()||name.length()>96||items.size()>=1024)return;
        var icon=new ItemStack(stack.getItem());
        var model=stack.get(DataComponents.ITEM_MODEL);
        var custom=stack.get(DataComponents.CUSTOM_MODEL_DATA);
        if(model!=null)icon.set(DataComponents.ITEM_MODEL,model);
        if(custom!=null)icon.set(DataComponents.CUSTOM_MODEL_DATA,custom);
        items.put(name,icon);
    }
    boolean item(GuiGraphicsExtractor g,String name,int x,int y){
        var icon=items.get(name);
        if(icon==null)icon=model("nexo",slug(name));
        if(icon.isEmpty())icon=model("minecraft",slug(name));
        return render(g,icon,x,y,16);
    }
    boolean mob(GuiGraphicsExtractor g,Atlas.Place place,int x,int y,int size){
        if(!Routes.mob(place)&&!place.layer().equals("boss"))return false;
        var key=head(place.name());
        var icon=model("modelengine",key+"/head");
        if(icon.isEmpty())icon=model("minecraft",slug(place.name())+"_spawn_egg");
        if(icon.isEmpty()&&key.startsWith("skeletal_"))icon=model("minecraft","skeleton_skull");
        return render(g,icon,x,y,size);
    }
    static boolean render(GuiGraphicsExtractor g,ItemStack stack,int x,int y,int size){
        if(stack==null||stack.isEmpty())return false;
        var pose=g.pose();pose.pushMatrix();
        try{
            pose.translate(x,y).scale(size/16f,size/16f);g.fakeItem(stack,0,0);return true;
        }catch(RuntimeException ignored){return false;}
        finally{pose.popMatrix();}
    }
}
