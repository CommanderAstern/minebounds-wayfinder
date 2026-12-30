package wayfinder;

import java.util.List;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemLore;

final class SalesTest {
    private static final String PREFIX="\ua455 Your item sold for \ua45b",LINE=PREFIX+"12,000.";
    private static final Sales.Receipt TOTAL=new Sales.Receipt("",0,12000,35);
    private static HoverEvent.ShowItem item(String name,int quantity,String... lore){
        var patch=DataComponentPatch.builder().set(DataComponents.CUSTOM_NAME,Component.literal(name));
        if(lore.length>0)patch.set(DataComponents.LORE,
            new ItemLore(java.util.Arrays.stream(lore).map(Component::literal).map(Component.class::cast).toList()));
        return new HoverEvent.ShowItem(new ItemStackTemplate(Items.PAPER,patch.build()).withCount(quantity));
    }
    private static Component sale(HoverEvent hover){
        return Component.literal(LINE).withStyle(s->s.withHoverEvent(hover));
    }
    private static void check(boolean ok,String why){
        if(!ok)throw new AssertionError(why);
    }
    static void run(){
        check(TOTAL.valid()&&TOTAL.equals(Sales.parse(Component.literal(LINE),35)),"plain receipt");
        check(Sales.parse(Component.literal(PREFIX+"299,999."),35).total()==299999,"grouped amount");
        for(String other:List.of("Player: "+LINE,"[NPC] "+LINE,LINE+"!"," "+LINE,LINE+"\n",
               "Your item sold for 12,000.",LINE.replace("sold","expired"),LINE.replace("sold","cancelled"),
               LINE.replace("item","items"),LINE.replace("\ua45b","$"),LINE.replace("\ua455",""),
               PREFIX+"0.",PREFIX+"12.50.",PREFIX+"12,00.",PREFIX+"012,000.",PREFIX+"12,000",
               PREFIX+"1,000,000,000,000,000,000.")){
            check(Sales.parse(Component.literal(other),35)==null,"rejected non-receipt "+other);
        }
        var bomb=item("Shard Bomb",4);
        var message=Component.literal(PREFIX).append(Component.literal("12,000."))
            .withStyle(s->s.withHoverEvent(bomb));
        check(new Sales.Receipt("Shard Bomb",4,12000,35).equals(Sales.parse(message,35)),"repeated item hover");
        var rare=item("Villager Card",1,"Rarity: Rare","MB01 #09/67");
        check(new Sales.Receipt("Villager Card · Rare #09",1,12000,35).equals(Sales.parse(sale(rare),35)),
              "card edition from item lore");
        var mixed=Component.literal(PREFIX).withStyle(s->s.withHoverEvent(bomb))
            .append(Component.literal("12,000.").withStyle(s->s.withHoverEvent(rare)));
        for(Component unknown:List.of(mixed,sale(item("Villager Card",1)),
                sale(item("Villager Card",1,"Rarity: Rare","MB01 #07/67")),
                sale(item("Shard Bomb x8",4)),sale(item("X".repeat(130),1)),
                sale(new HoverEvent.ShowText(Component.literal("Shard Bomb x4"))),
                sale(new HoverEvent.ShowItem(new ItemStackTemplate(Items.PAPER)))))
            check(TOTAL.equals(Sales.parse(unknown,35)),"unknown or ambiguous tooltip");
        for(var bad:List.of(new Sales.Receipt(null,0,1,35),new Sales.Receipt("",1,1,35),
                new Sales.Receipt("Stone",0,1,35),new Sales.Receipt("Stone",1,0,35),
                new Sales.Receipt("Stone",1,1,-1),new Sales.Receipt("Villager Card",1,1,35)))
            check(!bad.valid(),"invalid saved receipt");
    }
}
