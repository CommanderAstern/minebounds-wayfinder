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
    final Map<String,ItemStack> resolved=new HashMap<>();
    private Object resources;
    void clear(){models.clear();items.clear();resolved.clear();resources=null;}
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
        if(stack.isEmpty()||name.isBlank()||name.length()>96||items.size()>=1024&&!items.containsKey(name))return;
        var icon=new ItemStack(stack.getItem());
        var model=stack.get(DataComponents.ITEM_MODEL);
        var custom=stack.get(DataComponents.CUSTOM_MODEL_DATA);
        // A text-only auction entry may carry plain paper as its backing item.
        if(stack.is(Items.PAPER)&&custom==null&&(model==null||model.toString().equals("minecraft:paper")))return;
        if(model!=null)icon.set(DataComponents.ITEM_MODEL,model);
        if(custom!=null)icon.set(DataComponents.CUSTOM_MODEL_DATA,custom);
        items.put(name,icon);
    }
    // Price history contains display names, not a guaranteed card rarity.
    // These are display aliases only. Never change the original market key.
    static String alias(String key){
        String grade="common";
        for(String r:List.of("ultra_rare","uncommon","common","rare")){
            if(key.startsWith(r+"_")||key.endsWith("_"+r)){
                grade=r;
                key=key.startsWith(r+"_")?key.substring(r.length()+1):key.substring(0,key.length()-r.length()-1);
                break;
            }
        }
        if(key.equals("card_pack"))return switch(grade){
            case "rare" -> "set_one_rare_pack";
            case "ultra_rare" -> "set_one_ultra_rare_pack";
            default -> "set_one_pack";
        };
        if(key.endsWith("_card"))return "setone_"+(grade.equals("ultra_rare")?"ur":grade)+"_"+key.substring(0,key.length()-5);
        if(!grade.equals("common"))return "";
        if(key.endsWith("_gemplate"))return "gemplate_"+key.substring(0,key.length()-9);
        if(key.endsWith("_blueprint"))return "blueprint_"+key.substring(0,key.length()-10);
        if(key.endsWith("_egg")){
            String pet=key.substring(0,key.length()-4);
            return "pets_egg_"+switch(pet){
                case "fire_dragon" -> "dragon";
                case "hex_wizard" -> "wizard";
                case "construct" -> "golem";
                default -> pet.replace("_","");
            };
        }
        if(key.startsWith("stabilized_core_lv_")||key.startsWith("unstable_core_lv_")){
            int i=key.lastIndexOf("_lv_");
            int n=List.of("","i","ii","iii","iv").indexOf(key.substring(i+4));
            if(n>0)return key.substring(0,i)+"_"+n;
        }
        return switch(key){
            case "cherries" -> "fruit_cherry";
            case "golden_cherries" -> "fruit_golden_cherry";
            default -> "";
        };
    }
    ItemStack lookup(String name){
        String key=slug(name);
        var icon=model("nexo",key);
        if(icon.isEmpty())icon=model("nexo",alias(key));
        if(icon.isEmpty())icon=model("minebounds","item/misc/"+key);
        if(icon.isEmpty())icon=model("minebounds","reinforcements/"+key);
        if(icon.isEmpty())icon=model("nexo","fruit_"+key);
        if(icon.isEmpty())icon=model("minecraft",key);
        return icon;
    }
    boolean item(GuiGraphicsExtractor g,String name,int x,int y,int size){
        var manager=Minecraft.getInstance().getResourceManager();
        if(resources!=manager){
            models.clear();resolved.clear();resources=manager;
        }
        var icon=items.get(name);
        if(icon==null){
            if(resolved.size()>=4096){models.clear();resolved.clear();}
            icon=resolved.computeIfAbsent(name,this::lookup);
        }
        return render(g,icon,x,y,size);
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
