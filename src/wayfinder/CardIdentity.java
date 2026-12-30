package wayfinder;

import java.util.*;
import java.util.regex.Pattern;

// Auction rows often say just "Villager Card". Only the item's own
// tooltip can distinguish that listing from the other Villager editions.
final class CardIdentity {
    private CardIdentity(){}
    private record Edition(String base,String rarity,int number,String key,String row,String display){}
    private static final Map<String,Edition> KEYS=new HashMap<>();
    private static final Map<String,String> BASES=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    private static final Map<String,Edition> GRADES=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    private static final Edition[] MB01=new Edition[68];
    static {
        // Set One, in printed MB01 order. The final four ultra rares follow
        // the 21 common/uncommon/rare triples. Prices are not identifiers.
        for(String subject:List.of("Steve","Alex","Villager","Snow Golem","Moobloom","Tadpole",
                "Zombie","Zombie Horse","Skeleton","Creeper","Slime","Creaking","Guardian",
                "Blaze","Ghast","Piglin","Enderman","Elder Guardian","Wither","Warden","Ender Dragon")){
            for(String grade:List.of("Common","Uncommon","Rare"))register(subject,grade);
        }
        for(String subject:List.of("Elder Guardian","Wither","Warden","Ender Dragon"))
            register(subject,"Ultra Rare");
    }
    private static void register(String subject,String rarity){
        int n=KEYS.size()+1;
        String base=subject+" Card",label=base+" · "+rarity;
        // Saved prices and watches keep the original #NN key. Only the UI expands it.
        String digits=(n<10?"0":"")+n,key=label+" #"+digits;
        var edition=new Edition(base,rarity,n,key,digits+"/67 MB01  "+subject,key+"/67 MB01");
        MB01[n]=edition;
        BASES.put(base,base);
        KEYS.put(edition.key,edition);
        GRADES.put(label,edition);
    }

    private static final String RANK="(ultra[ -]rare|rare|uncommon|common)";
    private static final String CODE="MB01\\s*[-–—:]?\\s*#?(\\d{1,2})\\s*/\\s*67\\b";
    private static final Pattern CARD=Pattern.compile("(?i) card\\b(?! +packs?\\b)");
    private static final Pattern TITLE=Pattern.compile("(?i)^(?:"+RANK+" )?([a-z]+(?: [a-z]+){0,3} card)\\b(.*)$");
    private static final String PRINTED="#?(\\d{1,2})\\s*/\\s*67\\s+MB01\\b";
    private static final Pattern SUFFIX=Pattern.compile("(?i)^(?:[ ·•-]*[\\[(]?"+RANK+"[\\])]?)?"
        +"(?:[ ·•-]*(?:#(\\d{1,2})(?:/67)?|"+CODE+"|"+PRINTED+"))?$");
    // Match unrecognized labels too. An invalid set, rarity or number must
    // veto a partial match from another line of the same tooltip.
    private static final Pattern META=Pattern.compile("(?i)\\b(?:rarity\\s*[:·=-]?\\s*"+RANK+"\\b|"+CODE
        +"|"+PRINTED+"|set\\s*:\\s*exiles season (0)\\b|rarity\\b|mb\\d+|set\\s*:)");
    private static final Pattern FORMAT=Pattern.compile("(?i)§[0-9a-fk-orx]");
    private static final Pattern SPACES=Pattern.compile("[\\s\\u00a0\\u202f]+");
    private static String clean(String raw){
        if(raw.indexOf('§')>=0)raw=FORMAT.matcher(raw).replaceAll("");
        return SPACES.matcher(String.join(" ",Journal.fields(raw,true))).replaceAll(" ").strip();
    }
    static boolean isCard(String title){
        if(title==null||title.length()<6)return false;
        if(title.indexOf('C')<0&&title.indexOf('c')<0&&title.indexOf('ᴄ')<0)return false;
        if(title.endsWith(" Card")||KEYS.containsKey(title))return true;
        if(title.indexOf('§')>=0||title.indexOf('\ue0ff')>=0||title.indexOf('ᴄ')>=0||
           title.indexOf('\u00a0')>=0||title.indexOf('\u202f')>=0)title=clean(title);
        // History scans touch thousands of ordinary names. Allocate a matcher
        // only for possible card suffixes, where "Rare Card Pack" also occurs.
        for(int i=title.indexOf(' ');i>=0;i=title.indexOf(' ',i+1)){
            if(title.regionMatches(true,i+1,"card",0,4))return CARD.matcher(title).find();
        }
        return false;
    }
    static boolean resolved(String key){return KEYS.containsKey(key);}
    static boolean identifiable(String name){return resolved(name)||!isCard(name);}
    static String rarity(String key){var e=KEYS.get(key);return e==null?"":e.rarity;}
    static String display(String key){var e=KEYS.get(key);return e==null?key:e.display;}
    static String row(String key){var e=KEYS.get(key);return e==null?key:e.row;}
    static int number(String key){var e=KEYS.get(key);return e==null?0:e.number;}
    static String iconName(String key){var e=KEYS.get(key);return e==null?key:e.rarity+" "+e.base;}
    static String base(String name){
        var e=KEYS.get(name);
        if(e!=null)return e.base;
        if(!isCard(name))return name;
        var m=TITLE.matcher(clean(name));
        return m.matches()?BASES.getOrDefault(m.group(2),m.group(2)):name;
    }
    static String key(String title,List<String> lore){
        if(!isCard(title)||lore.isEmpty()&&resolved(title))return title;
        String name=clean(title);
        var stack=Journal.STACK.matcher(name);
        if(stack.matches())name=stack.group(1);
        var t=TITLE.matcher(name);
        if(!t.matches())return name;
        String base=BASES.get(t.group(2));
        if(base==null)return t.group(2);
        var suffix=SUFFIX.matcher(t.group(3));
        if(!suffix.matches())return base;
        var id=new Evidence(base);
        if(!id.grade(t.group(1))||!id.grade(suffix.group(1))||
           !id.code(suffix.group(2))||!id.code(suffix.group(3))||!id.code(suffix.group(4)))return base;
        for(String line:lore){
            var m=META.matcher(clean(line));
            while(m.find()){
                if(m.group(1)==null&&m.group(2)==null&&m.group(3)==null&&m.group(4)==null)return base;
                if(!id.grade(m.group(1))||!id.code(m.group(2))||!id.code(m.group(3)))return base;
            }
        }
        return id.edition==null?base:id.edition.key;
    }
    // Every piece of evidence must identify the same subject AND edition.
    private static final class Evidence {
        final String base;
        Edition edition;
        Evidence(String base){this.base=base;}
        boolean accept(Edition next){
            if(next==null||!next.base.equals(base)||edition!=null&&edition!=next)return false;
            edition=next;
            return true;
        }
        boolean grade(String grade){
            return grade==null||accept(GRADES.get(base+" · "+grade.replace('-',' ')));
        }
        boolean code(String code){
            if(code==null)return true;
            int n=Integer.parseInt(code);
            return n<MB01.length&&accept(MB01[n]);
        }
    }

    private static final Pattern TERMS=Pattern.compile("[^a-z0-9]+");
    static boolean matches(String name,String query){
        if(query.isBlank())return true;
        String q=query.toLowerCase(Locale.ROOT).strip();
        var e=KEYS.get(name);
        if(e==null)return name.toLowerCase(Locale.ROOT).contains(q);
        String base=e.base.toLowerCase(Locale.ROOT),rank=e.rarity.toLowerCase(Locale.ROOT);
        q=q.replace("ultra-rare","ultra rare").replace("ultra rare","ultrarare").replace("/67","");
        for(String term:TERMS.split(q)){
            if(term.isEmpty()||term.equals("mb01"))continue;
            if(term.equals("common")||term.equals("uncommon")||term.equals("rare")||term.equals("ultrarare")){
                if(!term.equals(rank.replace(" ","")))return false;
            }else if(Character.isDigit(term.charAt(0))){
                if(!term.equals(Integer.toString(e.number))&&!term.equals(name.substring(name.length()-2)))return false;
            }else if(!base.contains(term)&&!rank.contains(term))return false;
        }
        return true;
    }
}
