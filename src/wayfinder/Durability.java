package wayfinder;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Pattern;

// A small projection of Codex facts keeps the full catalogue off the AH scan path.
final class Durability {
    static final Map<String,Integer> MAX=load();
    private static Map<String,Integer> load(){
        var out=new TreeMap<String,Integer>(String.CASE_INSENSITIVE_ORDER);
        try(var input=Durability.class.getResourceAsStream("/wf-durability.tsv");
            var reader=new BufferedReader(new InputStreamReader(input,StandardCharsets.UTF_8))){
            for(String line;(line=reader.readLine())!=null;){
                int sep=line.indexOf('\t');
                out.put(line.substring(0,sep),Integer.parseInt(line.substring(sep+1)));
            }
        }catch(IOException e){throw new UncheckedIOException(e);}
        return Collections.unmodifiableMap(out);
    }

    private static final Pattern LABEL=Pattern.compile("(?i)durability|ᴅᴜʀᴀʙɪʟɪᴛʏ");
    private static final Pattern PREFIX=Pattern.compile("^[:·-]\\s*");
    private static final Pattern VALUE=Pattern.compile(
        "(∞|[0-9]{1,8}|[0-9]{1,3}(?:,[0-9]{3}){1,2})(?:\\s*(?:/|of)\\s*([0-9]{1,8}|[0-9]{1,3}(?:,[0-9]{3}){1,2})|\\s*(%))?",
        Pattern.CASE_INSENSITIVE);
    static boolean relevant(String line){return LABEL.matcher(line).find();}
    // Native damage and server lore are independent. A clean backing item
    // (often paper) cannot override a worn or unreadable custom weapon.
    static boolean eligible(String name,int damage,int nativeMax,List<String> lines){
        if(damage!=0)return false;
        int base=MAX.getOrDefault(name,0);
        boolean verified=base==0||nativeMax==base;
        for(String line:lines){
            if(!relevant(line))continue;
            for(String part:Journal.fields(line)){
                var label=LABEL.matcher(part);
                if(!label.find())continue;
                String before=part.substring(0,label.start()).strip();
                String after=PREFIX.matcher(part.substring(label.end()).strip()).replaceFirst("");
                var v=VALUE.matcher(after.isEmpty()?before:after);
                if(!v.matches())return false;
                if(v.group(1).equals("∞")){
                    if(base!=0||v.group(2)!=null||v.group(3)!=null)return false;
                    continue;
                }
                long current=Journal.number(v.group(1));
                long max=v.group(2)!=null?Journal.number(v.group(2)):v.group(3)!=null?100:base;
                if(current==0||current!=max)return false;
                verified=true;
            }
        }
        return verified;
    }

    // Match repeated names in display order within this page only. If a
    // tooltip is missing or duplicated, don't guess which copy is worn.
    static final class Page {
        private final Map<String,List<Boolean>> checks=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        private record Card(String key,boolean ok){}
        private final Map<String,List<Card>> cards=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        boolean failed;
        void add(String name,boolean eligible){
            if(CardIdentity.isCard(name)){
                cards.computeIfAbsent(CardIdentity.base(name),k->new ArrayList<>()).add(new Card(name,eligible));
                return;
            }
            checks.computeIfAbsent(name,k->new ArrayList<>()).add(eligible);
        }
        void apply(List<Journal.Offer> offers){
            if(offers.isEmpty())return;
            var counts=new TreeMap<String,Integer>(String.CASE_INSENSITIVE_ORDER);
            for(var o:offers)counts.merge(CardIdentity.base(o.name()),1,Integer::sum);
            var position=new TreeMap<String,Integer>(String.CASE_INSENSITIVE_ORDER);
            var conflicts=new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
            for(var o:offers)if(CardIdentity.isCard(o.name())){
                String base=CardIdentity.base(o.name());
                var list=cards.get(base);
                if(!o.vendorEligible())conflicts.add(base);
                if(list==null)continue;
                int index=position.merge(base,1,Integer::sum)-1;
                if(list.size()!=counts.get(base)&&(counts.get(base)!=1||!list.stream().allMatch(list.getFirst()::equals))
                    ||CardIdentity.resolved(o.name())&&!o.name().equals(list.get(Math.min(index,list.size()-1)).key))
                    conflicts.add(base);
            }
            position.clear();
            for(int i=0;i<offers.size();i++){
                var o=offers.get(i);
                if(CardIdentity.isCard(o.name())){
                    String base=CardIdentity.base(o.name());
                    var list=cards.get(base);
                    boolean eligible=!failed&&!conflicts.contains(base);
                    String key=eligible?o.name():base;
                    if(list!=null&&eligible){
                        int index=position.merge(base,1,Integer::sum)-1;
                        Card tip=list.get(index);
                        key=tip.key;eligible=tip.ok;
                    }
                    offers.set(i,o.identified(key,o.ordinal(),eligible&&CardIdentity.resolved(key)));
                    continue;
                }
                var flags=checks.get(o.name());
                if(failed)offers.set(i,o.checked(false));
                else if(flags!=null){
                    boolean ok=flags.size()==counts.get(o.name())
                        ?flags.get(position.merge(o.name(),1,Integer::sum)-1)
                        :!MAX.containsKey(o.name())&&!flags.contains(false);
                    offers.set(i,o.checked(ok));
                }
            }
        }
    }
}
