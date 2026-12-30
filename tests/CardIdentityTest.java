package wayfinder;

import java.util.*;

final class CardIdentityTest {
    private static void check(boolean ok,String message){
        if(!ok)throw new AssertionError(message);
    }
    private static String key(String title,String... lore){
        return CardIdentity.key(title,List.of(lore));
    }
    static void run(){
        String common="Villager Card · Common #07",uncommon="Villager Card · Uncommon #08";
        String rare="Villager Card · Rare #09",ultra="Warden Card · Ultra Rare #66";
        check(key("ᴠɪʟʟᴀɢᴇʀ ᴄᴀʀᴅ x3","ʀᴀʀɪᴛʏ: Common","Set: Exiles Season 0",
            "MB01 - 07/67\ue119ʀᴏɢᴜᴇ ʙᴀɴᴋᴇʀ: ꑛ2,000").equals(common),"styled tooltip");
        check(key("§aVil\ue0fflager\u00a0Card§r ×2","ᴍʙ01 – 08/67").equals(uncommon),"number alone");
        check(key("Villager Card","ʀᴀʀɪᴛʏ\ue111 Rare").equals(rare),"rarity alone");
        check(key("Rare Villager Card").equals(rare),"prefix");
        check(key("Villager Card [Rare]").equals(rare),"bracketed suffix");
        check(key("Warden Card · Ultra Rare").equals(ultra),"Codex title");
        check(key("Warden Card #66").equals(ultra),"short card number");
        check(key("Warden Card MB01 - 66/67").equals(ultra),"printed card number");
        check(key("Warden Card 66/67 MB01").equals(ultra)&&key("Warden Card","66/67 MB01").equals(ultra),"number first");
        check(CardIdentity.row(ultra).equals("66/67 MB01  Warden"),"compact market title");
        check(CardIdentity.display(ultra).equals("Warden Card · Ultra Rare #66/67 MB01"),"full market title");
        for(String other:List.of("Warden Card","Rare Card Pack","Pet Kibble"))
            check(CardIdentity.row(other).equals(other)&&CardIdentity.display(other).equals(other),"no invented numbers "+other);
        check(key("Creeper Card","MB01 - 29/67  Rogue Banker: ꑛ5,000").equals("Creeper Card · Uncommon #29"),"footer");
        check(key("Ender Dragon Card","Rarity: Ultra Rare","MB01 - 67/67").equals("Ender Dragon Card · Ultra Rare #67"),"last edition");
        check(CardIdentity.iconName(ultra).equals("Ultra Rare Warden Card"),"icon alias");
        check(CardIdentity.rarity(rare).equals("Rare")&&CardIdentity.number(rare)==9,"edition metadata");
        check(CardIdentity.isCard("ʙʟᴀᴢᴇ ᴄᴀʀᴅ")&&CardIdentity.isCard("Warden Card [Rare]"),"card detection");
        check(CardIdentity.identifiable(rare)&&CardIdentity.identifiable("Rare Card Pack")&&
            !CardIdentity.identifiable("Villager Card")&&!CardIdentity.identifiable("VILLAGER CARD"),"history filter");
        for(String name:List.of("Card Pack","Rare Card Pack","Card Pack (Ultra Rare)","Cardboard","Postcard","Pet Kibble"))
            check(!CardIdentity.isCard(name)&&key(name,"Rarity: Rare").equals(name),"unrelated item "+name);

        for(String invalid:List.of("","Rogue Banker: ꑛ2,000","MB01 - 06/67","MB01 - 00/67","MB01 - 68/67",
                "MB01 - 07/68","MB02 - 07/67","MB01 - 07","Rarity: Ultra Rare","Rarity: Mythic",
                "07/68 MB01","07/67 MB02","07/67 MB01 Rarity: Rare","08/67 MB01 MB01 - 07/67",
                "Rarity: Rare  MB01 - 07/67","MB01 - 07/67 MB01 - 08/67","Set: Exiles Season 1 Rarity: Common")){
            String result=key("Villager Card",invalid);
            check(result.equals("Villager Card")&&!CardIdentity.resolved(result),"no guessed quote for "+invalid);
        }
        check(!CardIdentity.resolved(key(common,"Rarity: Rare")),"conflicting canonical title");
        check(!CardIdentity.resolved(key("Rare Villager Card","MB01 - 07/67")),"conflicting prefix");
        check(!CardIdentity.resolved(key("Mystery Card","Rarity: Common","MB01 - 07/67")),"unknown subject");
        check(CardIdentity.matches(common,"07")&&CardIdentity.matches(common,"#7")&&
            CardIdentity.matches(common,"MB01 - 07/67")&&CardIdentity.matches(common,"common vil"),"loose search");
        check(!CardIdentity.matches(uncommon,"Common")&&!CardIdentity.matches(ultra,"Rare")&&
            CardIdentity.matches(ultra,"Ultra Rare 66")&&!CardIdentity.matches(rare,"#07"),"disjoint grades");

        // Every printed number has a single owner, including the four ultra rares.
        var seen=new HashSet<Integer>();
        for(String subject:List.of("Steve","Alex","Villager","Snow Golem","Moobloom","Tadpole",
                "Zombie","Zombie Horse","Skeleton","Creeper","Slime","Creaking","Guardian","Blaze",
                "Ghast","Piglin","Enderman","Elder Guardian","Wither","Warden","Ender Dragon")){
            String name=subject+" Card";
            for(String rank:List.of("Common","Uncommon","Rare","Ultra Rare")){
                String edition=key(name,"Rarity: "+rank);
                if(!CardIdentity.resolved(edition))continue;
                int n=CardIdentity.number(edition);
                check(n>0&&n<=67&&seen.add(n),"unique edition "+edition);
                check(CardIdentity.base(edition).equals(name)&&key(edition).equals(edition),"stable key");
                check(key(name,"MB01 - "+n+"/67").equals(edition),"number round trip "+edition);
            }
        }
        check(seen.size()==67,"all MB01 editions");
        for(var card:new Codex().filter(0,0,"MB01",null)){
            var id=key(card.name());
            String label=card.sub().split(" · ")[0];
            check(CardIdentity.number(id)==card.mb01()&&CardIdentity.row(id).startsWith(label+" "),"Codex and Market agree "+id);
            check(key(CardIdentity.display(id)).equals(id)&&CardIdentity.matches(id,label),"display and search round trip "+id);
        }
    }
    public static void main(String[] args){run();}
}
