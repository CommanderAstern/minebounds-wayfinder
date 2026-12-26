package wayfinder;

import java.util.*;
import java.util.regex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.*;
import net.minecraft.server.dialog.Dialog;
import net.minecraft.server.dialog.body.*;
import net.minecraft.world.item.ItemStack;

// Collector quotes use the same gem icon as the auction browse prices.
// Ignore perks, buy prices and currencies that cannot be compared in gems.
final class Resale {
    record Quote(String vendor,long unit,long seen,String model,boolean ambiguous){}
    static final Pattern CANDIDATE=Pattern.compile("sell|collector|black ?market|rogue|gems|ᴄᴏʟʟᴇᴄᴛᴏʀ|ʙʟᴀᴄᴋ|ʀᴏɢᴜᴇ",Pattern.CASE_INSENSITIVE);
    static final long AGE=86400;
    static final Pattern PRICE=Pattern.compile("(?i)\\b(collector|black\\s*market|rogue\\s*banker)(?:\\s+sell(?: value| price)?)?\\s*:\\s*(?:ꑛ\\s*([0-9][0-9,]{0,12})(?:\\s*gems?)?|([0-9][0-9,]{0,12})\\s*gems?)(?:\\s*(?:each|per item))?\\s*$");
    private static final Pattern AMOUNT=Pattern.compile("(?:[0-9]+|[0-9]{1,3}(?:,[0-9]{3})+)");
    static String clean(String s){
        var fields=Journal.fields(s,true);
        return fields.size()==1?fields.getFirst():String.join(" ",fields);
    }
    static Quote quote(List<String> lines,String model,long time){
        Quote best=null;
        for(String raw:lines){
            String s=clean(raw);
            if(s.toLowerCase(Locale.ROOT).contains("unsellable"))return null;
            Matcher m=PRICE.matcher(s);if(!m.find())continue;
            String amount=m.group(2)!=null?m.group(2):m.group(3);
            if(!AMOUNT.matcher(amount).matches())continue;
            long unit=Journal.number(amount);
            // PRICE already matched one of the three vendor names.
            String vendor=switch(Character.toLowerCase(s.charAt(m.start(1)))){
                case 'c' -> "Collector";
                case 'b' -> "Black Market";
                case 'r' -> "Rogue Banker";
                default -> throw new IllegalArgumentException("Unknown vendor");
            };
            if(unit>0&&(best==null||unit>best.unit))best=new Quote(vendor,unit,time,model,false);
        }
        return best;
    }
    static String name(String title){
        String text=clean(title);
        var m=Journal.STACK.matcher(text);
        return cardKey(m.matches()?m.group(1).strip():text);
    }
    // Small-cap card names decode to lower case. Browse uses title case.
    // Preserve the complete name, including any variant or rarity prefix.
    static String cardKey(String name){
        if(name.length()<=5||!name.regionMatches(true,name.length()-5," Card",0,5))return name;
        StringBuilder key=new StringBuilder(name.toLowerCase(Locale.ROOT));
        for(int i=0;i<key.length();i++)if(i==0||key.charAt(i-1)==' ')
            key.setCharAt(i,Character.toUpperCase(key.charAt(i)));
        return key.toString();
    }
    static void learn(Journal j,String name,Quote q){
        if(q==null||name.isEmpty()||name.length()>96)return;
        var old=j.data.quotes.get(name);
        if(old!=null&&q.seen-old.seen<AGE){
            boolean conflict=old.ambiguous||old.unit!=q.unit||
                (!old.model.isEmpty()&&!q.model.isEmpty()&&!old.model.equals(q.model));
            if(conflict){
                if(old.ambiguous)return;
                q=new Quote(q.vendor,q.unit,q.seen,q.model,true);
            }else if(q.seen-old.seen<900)return;
        }
        if(old==null&&j.data.quotes.size()>=4096)j.data.quotes.entrySet().removeIf(e->qExpired(e.getValue(),System.currentTimeMillis()/1000));
        if(old==null&&j.data.quotes.size()>=4096)return;
        j.data.quotes.put(name,q);j.dirty=true;
    }
    static boolean qExpired(Quote quote,long now){return quote==null||quote.seen>now||now-quote.seen>=AGE;}
    static Quote valid(Journal j,String name,long now){
        Quote q=j.data.quotes.get(cardKey(name));
        return qExpired(q,now)||q.ambiguous||q.unit<=0?null:q;
    }
    static boolean below(Journal j,Journal.Offer o,long now){
        return meetsMinimums(valid(j,o.name(),now),o,j.vendorMargin,j.vendorProfit);
    }
    static boolean meetsMinimums(Quote q,Journal.Offer o,int percent,long minProfit){
        if(q==null||o.own()||o.absent()||o.quantity()<=0||o.total()<=0||q.unit<=0||
           q.unit>Long.MAX_VALUE/o.quantity()||percent<0||percent>99||minProfit<0)return false;
        return o.total()<=maxAsk(q.unit*o.quantity(),percent,minProfit);
    }
    static long maxAsk(long payout,int percent,long minProfit){
        // Gross margin uses vendor revenue. Compare whole gems without rounding
        // a per-item price or overflowing on large stacks.
        int keep=100-percent;
        long byMargin=payout/100*keep+payout%100*keep/100;
        return Math.max(0,Math.min(byMargin,payout-Math.max(1,minProfit)));
    }
    static String profitLabel(Quote q,Journal.Offer o){
        long payout=q.unit*o.quantity(),profit=payout-o.total();
        return "+"+Book.fmt(profit)+" gross ("+String.format(Locale.ROOT,"%.1f",100.0*profit/payout)+"%)";
    }
    static void stack(Wayfinder wf,ItemStack stack,long time,boolean auction){
        if(stack.isEmpty())return;
        var lore=stack.get(DataComponents.LORE);if(lore==null&&!auction)return;
        String name=name(stack.getHoverName().getString(128));
        if(name.isBlank()||name.length()>96)return;
        if(auction)wf.art.remember(name,stack);
        if(lore==null)return;
        List<String> lines=new ArrayList<>();
        for(var c:lore.lines()){
            if(lines.size()>=64)break;
            var raw=c.getString(256);
            if(raw.indexOf('ꑛ')>=0||raw.indexOf('ꜱ')>=0||CANDIDATE.matcher(raw).find())lines.add(raw);
        }
        if(lines.isEmpty())return;
        var model=stack.get(DataComponents.ITEM_MODEL);
        var value=quote(lines,model==null?"":model.toString(),time);
        if(value!=null){learn(wf.journal,name,value);wf.art.remember(name,stack);}
    }
    static void sample(Wayfinder wf,Minecraft mc){
        try{
            long time=System.currentTimeMillis()/1000;
            var bag=mc.player.getInventory();
            for(int i=0;i<bag.getContainerSize();i++)stack(wf,bag.getItem(i),time,false);
            if(mc.gui.screen() instanceof AbstractContainerScreen<?> screen){
                for(var slot:screen.getMenu().slots)if(slot.container!=bag)stack(wf,slot.getItem(),time,false);
            }
        }catch(RuntimeException ex){wf.prefs.issue="Unsupported tooltip format";}
    }
    static void dialog(Wayfinder wf,Dialog dialog,String raw,long time){
        boolean auction=raw.contains("BROWSE")&&raw.contains("SELL");
        try{
            // Decorative text spans can exhaust a shared budget before the
            // last card. Bound item and text tooltips independently.
            var items=Collections.newSetFromMap(new IdentityHashMap<HoverEvent,Boolean>());
            var texts=Collections.newSetFromMap(new IdentityHashMap<HoverEvent,Boolean>());
            for(var body:dialog.common().body()){
                if(body instanceof ItemBody b)stack(wf,b.item().create(),time,auction);
            }
            for(var message:DialogText.messages(dialog.common().body())){
                message.visitUnbounded((style,span)->{
                    var h=style.getHoverEvent();
                    if(h instanceof HoverEvent.ShowItem item&&items.size()<512&&items.add(h))
                        stack(wf,item.item().create(),time,auction);
                    if(h instanceof HoverEvent.ShowText text&&texts.size()<128&&texts.add(h)){
                        var rows=text.value().getString(4096).lines().toList();
                        if(rows.size()>1){
                            var q=quote(rows,"",time);
                            if(q!=null)learn(wf.journal,name(rows.getFirst()),q);
                        }
                    }
                    return Optional.empty();
                },Style.EMPTY);
            }
        }catch(RuntimeException ex){wf.prefs.issue="Unsupported market tooltip";}
    }
}
