package wayfinder;

import net.minecraft.world.phys.Vec3;
import java.nio.file.*;
import java.io.IOException;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;

// Read only the exact Wardenfall item model from loaded display entities.
// Never inspect inventories or players. No interaction, packet or claim.
final class Plushies {
    static final String MODEL="nexo:clickable_fossil_dragon_plushie";
    record Pin(int x,int y,int z){}
    static boolean matches(String key){return MODEL.equals(key);}
    static boolean identified(String item,String model,Float data,String name){
        return matches(model)||("minecraft:paper".equals(item)&&"minecraft:paper".equals(model)
            &&Float.valueOf(1361f).equals(data)&&Atlas.norm(name).contains("fossildragonplushie"));
    }
    private static boolean matches(ItemStack stack){
        if(stack==null||stack.isEmpty())return false;
        var model=stack.get(DataComponents.ITEM_MODEL);
        if(model==null)return false;
        if(matches(model.toString()))return true;
        var data=stack.get(DataComponents.CUSTOM_MODEL_DATA);
        if(data==null||!"minecraft:paper".equals(model.toString()))return false;
        var name=stack.get(DataComponents.ITEM_NAME);
        var custom=stack.get(DataComponents.CUSTOM_NAME);
        String label=(name==null?"":name.getString(160))+" "+(custom==null?"":custom.getString(160));
        return identified(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(),
            model.toString(),data.getFloat(0),label);
    }
    private static boolean found(Entity entity){
        if(entity instanceof ArmorStand stand){
            for(EquipmentSlot slot:EquipmentSlot.values())if(matches(stand.getItemBySlot(slot)))return true;
        }else if(entity instanceof Display.ItemDisplay || entity instanceof net.minecraft.world.entity.decoration.ItemFrame){
            if(entity instanceof Display.ItemDisplay d && d.itemRenderState()!=null && matches(d.itemRenderState().itemStack()))return true;
            var values=entity.getEntityData().getNonDefaultValues();
            if(values!=null)for(var value:values){
                Object raw=value.value();
                if(raw instanceof Optional<?> opt)raw=opt.orElse(null);
                if(raw instanceof ItemStack stack&&matches(stack))return true;
            }
        }
        return false;
    }
    boolean loadedAt(Minecraft mc,Pin pin){
        for(var e:mc.level.entitiesForRendering()){
            if(e.isRemoved()||!(e instanceof Display.ItemDisplay||e instanceof ArmorStand||
               e instanceof net.minecraft.world.entity.decoration.ItemFrame))continue;
            var b=e.blockPosition();
            if(b.getX()!=pin.x()||b.getY()!=pin.y()||b.getZ()!=pin.z()||
                e.getRootVehicle() instanceof net.minecraft.world.entity.player.Player)continue;
            try{if(found(e))return true;}catch(RuntimeException ignored){}
        }
        return false;
    }
    static double alongRay(Vec3 eye,Vec3 direction,double distance,Pin p){
        double t0=0,t1=distance;
        double[] origin={eye.x-p.x()-.5,eye.y-p.y()-.5,eye.z-p.z()-.5};
        double[] step={direction.x,direction.y,direction.z};
        for(int i=0;i<3;i++){
            if(Math.abs(step[i])<1e-8){if(Math.abs(origin[i])>.4)return Double.POSITIVE_INFINITY;continue;}
            double a=(-.4-origin[i])/step[i],b=(.4-origin[i])/step[i];
            t0=Math.max(t0,Math.min(a,b));t1=Math.min(t1,Math.max(a,b));
            if(t0>t1)return Double.POSITIVE_INFINITY;
        }
        return t0;
    }
}
