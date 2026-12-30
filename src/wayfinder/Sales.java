package wayfinder;

import java.util.*;
import java.util.regex.Pattern;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.*;

// Only the non-overlay GAME event is a receipt source. Never infer a sale or
// an item identity from a disappeared listing or an equal asking price.
final class Sales {
    private static final Pattern SOLD=Pattern.compile("\ua455 Your item sold for \ua45b([1-9][0-9]{0,2}(?:,[0-9]{3}){0,5})\\.");
    record Receipt(String name,int quantity,long total,long seen){
        boolean valid(){
            if(name==null||total<=0||total>999_999_999_999_999_999L||seen<0)return false;
            if(name.isEmpty())return quantity==0;
            return quantity>0&&quantity<=999_999_999&&name.length()<=96&&!name.isBlank()&&name.equals(name.strip())
                &&name.chars().noneMatch(Character::isISOControl)&&CardIdentity.identifiable(name);
        }
    }
    static Receipt parse(Component message,long second){
        if(message==null||second<0)return null;
        var match=SOLD.matcher(message.getString(64));
        if(!match.matches())return null;
        var receipt=new Receipt("",0,Journal.number(match.group(1)),second);
        try{
            var found=new HoverEvent.ShowItem[1];
            var ambiguous=message.visitUnbounded((style,text)->{
                if(!text.isBlank()&&style.getHoverEvent() instanceof HoverEvent.ShowItem item){
                    if(found[0]!=null&&!found[0].equals(item))return Optional.of(true);
                    found[0]=item;
                }
                return Optional.empty();
            },Style.EMPTY);
            if(ambiguous.isEmpty()&&found[0]!=null)return identify(receipt,found[0]);
        }catch(RuntimeException ignored){
            // An unsupported hover payload doesn't invalidate the amount.
        }
        return receipt;
    }
    private static Receipt identify(Receipt receipt,HoverEvent.ShowItem hover){
        var stack=hover.item();
        var patch=stack.components();
        var title=patch.get(DataComponentMap.EMPTY,DataComponents.CUSTOM_NAME);
        if(title==null)title=patch.get(DataComponentMap.EMPTY,DataComponents.ITEM_NAME);
        if(title==null)return receipt;
        String raw=title.getString(129);
        if(raw.length()>128||Journal.fields(raw).size()!=1)return receipt;
        String name=Resale.name(raw);
        var count=Journal.STACK.matcher(Resale.clean(raw));
        if(count.matches()&&Journal.number(count.group(2))!=stack.count())return receipt;
        if(CardIdentity.isCard(name)){
            var lore=patch.get(DataComponentMap.EMPTY,DataComponents.LORE);
            var lines=new ArrayList<String>();
            if(lore!=null){
                if(lore.lines().size()>64)return receipt;
                for(var line:lore.lines()){
                    String text=line.getString(257);
                    if(text.length()>256)return receipt;
                    lines.add(text);
                }
            }
            name=CardIdentity.key(name,lines);
        }
        var result=new Receipt(name,stack.count(),receipt.total,receipt.seen);
        return result.valid()?result:receipt;
    }
}
