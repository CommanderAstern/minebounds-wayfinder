package wayfinder;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import com.google.gson.Gson;
import static wayfinder.Book.*;

final class Journal {
    record Quest(String name,int level,int progress,int goal,int cost,long synced,int local,Map<String,String> stats){
        Quest {stats=stats==null?Map.of():Map.copyOf(stats);}
        Quest read(int credit,long now){return new Quest(name,level,credit,goal,cost,now,0,stats);}
        Quest step(){return new Quest(name,level,progress,goal,cost,synced,local+1,stats);}
        int total(){return (int)Math.min(goal,(long)progress+local);}
        boolean ready(){return total()>=goal;}
        boolean confirmed(){return progress>=goal;}
        // A completed block requirement does not prove the player spent the shards.
        boolean showBar(){return level<99||level==99&&!confirmed();}
        String count(){return fmt(total())+" / "+fmt(goal);}
    }
    record Offer(String name,int quantity,long total,int seller,int ordinal,boolean own,String state,long seen,String listedBy,boolean vendorEligible){
        Offer(String name,int quantity,long total,int seller,int ordinal,boolean own,String state,long seen,String listedBy){
            this(name,quantity,total,seller,ordinal,own,state,seen,listedBy,!Durability.MAX.containsKey(name));
        }
        Offer checked(boolean ok){
            return vendorEligible==ok?this:new Offer(name,quantity,total,seller,ordinal,own,state,seen,listedBy,ok);
        }
        Offer(String name,int quantity,long total,int seller,int ordinal,boolean own,String state,long seen){
            this(name,quantity,total,seller,ordinal,own,state,seen,"");
        }
        Offer {if(own||listedBy==null||listedBy.length()>64)listedBy="";}
        double unit(){return (double)total/quantity;}
        String signature(){return name+"|"+quantity+"|"+total+"|"+seller;}
        String key(){return signature()+"|"+ordinal+"|"+own;}
        boolean absent(){return !own&&!state.equals("seen");}
        String label(){
            if(own)return "Yours • "+state;
            return switch(state){
                case "missed" -> "Missed once • seen";
                case "missing" -> "Missing • seen";
                default -> "Seen";
            };
        }
        Offer missed(){
            if(own||state.equals("missing"))return this;
            return new Offer(name,quantity,total,seller,ordinal,false,state.equals("missed")?"missing":"missed",seen,listedBy,vendorEligible);
        }
    }
    static class Data {
        // Read the old single-quest fields once, then write only the per-enchant records.
        Quest quest;
        Map<String,Quest> quests=new LinkedHashMap<>();
        Map<String,MutationReader.Loadout> loadouts=new TreeMap<>();
        Map<String,String> stats;
        List<Offer> history=new ArrayList<>();
        TreeMap<Long,Map<String,PriceTrend.Sample>> prices=new TreeMap<>();
        // The worker reads older snapshots while the client can still receive
        // listings for any window, including one before a clock correction.
        private transient Set<Long> sharedWindows=new HashSet<>();
        TreeMap<Long,Map<String,PriceTrend.Sample>> snapshotPrices(){
            sharedWindows=new HashSet<>(prices.keySet());
            return new TreeMap<>(prices);
        }
        Map<String,PriceTrend.Sample> editWindow(Long time){
            var items=prices.get(time);
            if(sharedWindows.remove(time)||items==null){
                items=items==null?new HashMap<>():new HashMap<>(items);
                prices.put(time,items);
            }
            return items;
        }
        Map<String,Resale.Quote> quotes=new TreeMap<>();
        Map<String,Double> limits=new TreeMap<>();
    }
    // Queue a single check on the transition to a full local estimate.
    // An exact reading clears it. No timer can enqueue another check.
    final Set<String> pendingGoals=new LinkedHashSet<>();
    final Path file;
    Data data=new Data();
    boolean dirty;
    volatile String issue="";
    String toast="",banner="";
    boolean bargain;
    boolean resaleAlerts=true;
    int vendorMargin;
    long vendorProfit;
    long dealUntil;
    String demo="";
    long demoUntil;
    void simulate(boolean vendor){
        demo=vendor?"AH • TEST • Shard Bomb  1,800 each  <  Collector 2,500  /  x1"
                   :"AH • TEST • Experience Bomb   225,000 each   /   Under watch limit";
        demoUntil=System.currentTimeMillis()/1000+9;
    }
    long until;
    static final Gson JSON=new Gson();
    static final long MAX_BYTES=32L*1024*1024;
    static void validate(Data d){
        if(d.history.size()>3000||d.quests.size()>128||d.loadouts==null||d.loadouts.size()>128||
           d.quotes.size()>4096||d.prices.size()>672)throw new IllegalArgumentException();
        for(var o:d.history)if(o.name==null||o.name.length()>96||o.state==null||o.quantity<=0||o.total<=0)
            throw new IllegalArgumentException();
        d.quests.forEach((name,q)->{
            if(!name.equals(q.name)||q.level<1||q.level>=100||q.progress<0||q.local<0||q.goal<1||q.progress>q.goal)
                throw new IllegalArgumentException();
        });
        d.loadouts.values().forEach(set->set.traits().values().forEach(t->Objects.requireNonNull(t.effect())));
        d.quotes.values().forEach(q->{Objects.requireNonNull(q.model());Objects.requireNonNull(q.vendor());});
        for(double amount:d.limits.values())if(!Double.isFinite(amount)||amount<=0)throw new IllegalArgumentException();
        for(var window:d.prices.values())for(var s:window.values())
            if(s.count()<1||!Double.isFinite(s.sum())||s.sum()<=0)throw new IllegalArgumentException();
    }
    Journal(Path path){
        file=path;
        if(path!=null&&Files.exists(path))try{
            if(!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS)||Files.size(path)>MAX_BYTES)
                throw new IllegalArgumentException();
            Data d;
            try(var input=Files.newBufferedReader(path)){
                d=JSON.fromJson(input,Data.class);
            }
            if(d==null||d.history==null||d.limits==null)throw new IllegalArgumentException();
            if(d.quotes==null)d.quotes=new TreeMap<>();
            if(d.quests==null)throw new IllegalArgumentException();
            if(d.quest!=null){
                var q=d.quest;
                d.quests.putIfAbsent(q.name,new Quest(q.name,q.level,q.progress,q.goal,q.cost,q.synced,q.local,d.stats));
                d.quest=null;d.stats=null;dirty=true;
            }
            if(d.prices==null)d.prices=new TreeMap<>();
            validate(d);
            for(String key:List.copyOf(d.quotes.keySet())){
                String canonical=Resale.cardKey(key);
                if(!canonical.equals(key)){
                    d.quotes.putIfAbsent(canonical,d.quotes.remove(key));
                    dirty=true;
                }
            }
            if(d.prices.isEmpty()&&!d.history.isEmpty()){
                for(var o:d.history)PriceTrend.add(d,o);
                dirty=true;
            }
            data=d;
        }catch(Exception e){issue="Journal unreadable. Check the local JSON file.";}
    }
    // Gson emits individual punctuation and short field names. Batch those
    // writes on the single journal worker before invoking the UTF-8 encoder.
    private static final class JsonBuffer extends Writer {
        private final Writer out;
        private final char[] buffer=new char[2048];
        private int used;
        JsonBuffer(Path file,Data snapshot)throws IOException{
            // Enforce the same byte cap on the temporary file as on load.
            boolean large=snapshot.prices.size()>=16||snapshot.history.size()>=256||snapshot.quotes.size()>=256;
            var bytes=new BufferedOutputStream(Files.newOutputStream(file),large?65536:8192){
                long left=MAX_BYTES;
                @Override public void write(byte[] b,int off,int len)throws IOException{
                    if(len>left)throw new IOException("Journal size limit");
                    super.write(b,off,len);
                    left-=len;
                }
                @Override public void write(int b)throws IOException{
                    if(left==0)throw new IOException("Journal size limit");
                    super.write(b);
                    left--;
                }
            };
            out=new OutputStreamWriter(bytes,StandardCharsets.UTF_8);
        }
        private void drain()throws IOException{
            if(used>0)out.write(buffer,0,used);
            used=0;
        }
        public void write(int ch)throws IOException{
            if(used==buffer.length)drain();
            buffer[used++]=(char)ch;
        }
        public void write(String text,int start,int size)throws IOException{
            if(size>buffer.length-used)drain();
            if(size>buffer.length){out.write(text,start,size);return;}
            text.getChars(start,start+size,buffer,used);
            used+=size;
        }
        public void write(char[] text,int start,int size)throws IOException{
            drain();out.write(text,start,size);
        }
        public void flush()throws IOException{drain();out.flush();}
        public void close()throws IOException{try(out){drain();}}
    }
    void flush(java.util.concurrent.Executor worker){
        if(!dirty||file==null||!issue.isEmpty())return;
        dirty=false;
        var copy=new Data();copy.quests=new LinkedHashMap<>(data.quests);copy.quotes=Map.copyOf(data.quotes);copy.loadouts=Map.copyOf(data.loadouts);copy.history=List.copyOf(data.history);copy.limits=Map.copyOf(data.limits);
        copy.prices=data.snapshotPrices();
        worker.execute(()->{
            try{
                Path tmp=Files.createTempFile(file.toAbsolutePath().getParent(),"journal-",".tmp");
                try{
                    try(var output=new JsonBuffer(tmp,copy)){
                        JSON.toJson(copy,output);
                    }
                    Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING);
                }finally{Files.deleteIfExists(tmp);}
            }catch(Exception e){issue="Could not save local journal";}
        });
    }
    static final String CAPS="ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ";
    static List<String> fields(String str){return fields(str,false);}
    private static boolean separator(char c,boolean keepGem){
        if(c=='\ue0ff'||keepGem&&c=='\ua45b')return false;
        return c=='\r'||c=='\n'||c>='\ue000'&&c<='\uf8ff'||c>='\ua400'&&c<='\ua64f'||c>='\ua900'&&c<='\ua9ff';
    }
    // A pack spacer inside a word joins its two halves. The gem glyph
    // separates menu fields but is part of the price in a vendor tooltip.
    static List<String> fields(String str,boolean keepGem){
        var result=new ArrayList<String>();
        StringBuilder edited=null;
        int start=0;
        for(int i=0;i<=str.length();i++){
            char c=i==str.length()?'\n':str.charAt(i);
            if(separator(c,keepGem)){
                String field=(edited==null?str.substring(start,i):edited.append(str,start,i).toString()).strip();
                if(!field.isEmpty())result.add(field);
                start=i+1;edited=null;
            }else if(c>127){
                int index=CAPS.indexOf(c);
                if(index<0&&c!='\ue0ff')continue;
                if(edited==null)edited=new StringBuilder();
                edited.append(str,start,i);
                if(index>=0)edited.append((char)('a'+index));
                start=i+1;
            }
        }
        return List.copyOf(result);
    }
    static final Pattern COUNT=Pattern.compile("([\\d,]+)\\s*/\\s*([\\d,]+)");
    static final Pattern LEVEL=Pattern.compile("(?i)level(?:\\s*:\\s*|\\s+)(\\d+)\\s*/\\s*100");
    static final Pattern MAX_LEVEL=Pattern.compile("(?i)level(?:\\s*:\\s*|\\s+)(?:100\\s*/\\s*100(?:\\s*\\(max\\))?|max(?:ed)?)");
    static final Pattern STACK=Pattern.compile("(.+?)\\s+[x×X](\\d[\\d,]{0,8})$");
    static final Pattern SELLER=Pattern.compile("(?i)^by\\s+(.{1,64}?)\\s+[-–—•·]\\s*.+$");
    static final Pattern AMOUNT=Pattern.compile("[0-9][0-9,]{0,17}");
    static long number(String s){return Long.parseLong(s.replace(",",""));}
    // A maxed enchant can lose the entire "Required mutation quest" section.
    // Only trust an unambiguous name and current level in the same menu header.
    static String maxedEnchant(List<String> fields){
        if(browse(fields))return null;
        String name=null;
        boolean max=false;
        for(int i=0;i<fields.size();i++){
            String field=fields.get(i);
            if(field.equalsIgnoreCase("next level"))return null;
            if(MAX_LEVEL.matcher(field).matches()){
                if(name==null||max)return null;
                max=true;
            }else if(LEVEL.matcher(field).matches())return null;
            else if(i<8){
                for(var e:Book.all)if(e.name().equalsIgnoreCase(field)){
                    if(name!=null&&!name.equals(e.name()))return null;
                    name=e.name();break;
                }
            }
        }
        return max?name:null;
    }
    int hudCount(){
        int count=0;
        for(var quest:data.quests.values())if(quest.showBar())count++;
        return count;
    }
    static Quest quest(List<String> f,long now){
        String full=String.join("|",f).toLowerCase(Locale.ROOT);
        if(!full.contains("required mutation quest")||!full.contains("blocks mined"))return null;
        int level=0,progress=-1,goal=0,cost=0;
        String name="";
        boolean inQuest=false;
        for(int i=0;i<f.size();i++){
            String s=f.get(i);
            if(s.equalsIgnoreCase("required mutation quest"))inQuest=true;
            if(level==0)for(var e:Book.all)if(e.name().equalsIgnoreCase(s)){name=e.name();break;}
            var lv=LEVEL.matcher(s);
            if(lv.matches())level=Integer.parseInt(lv.group(1));
            if(s.equalsIgnoreCase("next level")&&i>0&&AMOUNT.matcher(f.get(i-1)).matches())cost=Math.toIntExact(number(f.get(i-1)));
            var m=COUNT.matcher(s);
            if(inQuest&&m.matches()&&((i+1<f.size()&&f.get(i+1).equalsIgnoreCase("blocks mined"))||(i>0&&f.get(i-1).equalsIgnoreCase("blocks mined")))){
                progress=Math.toIntExact(number(m.group(1)));goal=Math.toIntExact(number(m.group(2)));
            }
        }
        return goal>0&&progress>=0&&progress<=goal&&level>0&&level<100&&!name.isEmpty()?new Quest(name,level,progress,goal,cost,now,0,Map.of()):null;
    }
    static boolean browse(List<String> f){
        return f.stream().anyMatch(s->s.equalsIgnoreCase("BROWSE"))&&f.stream().anyMatch(s->s.equalsIgnoreCase("SELL"))
            &&f.stream().anyMatch(s->s.regionMatches(true,0,"MY LISTINGS",0,11));
    }
    static boolean personal(List<String> f){return f.stream().anyMatch(s->s.regionMatches(true,0,"Your listings",0,13));}
    static List<Offer> offers(List<String> f,long now){return offers(f,now,null);}
    static List<Offer> offers(List<String> f,long now,Durability.Page page){
        var result=new ArrayList<Offer>();
        if(!browse(f))return result;
        var repeated=new HashMap<String,Integer>();
        boolean own=personal(f);
        for(int i=2;i<f.size();i++){
            String detail=f.get(i),price=f.get(i-2),name=f.get(i-1);
            String status=detail.toLowerCase(Locale.ROOT);
            if(!AMOUNT.matcher(price).matches()||name.isBlank()||name.length()>96||name.contains("[minebounds:"))continue;
            var sellerLine=SELLER.matcher(detail);
            if(!own&&!sellerLine.matches())continue;
            if(own&&!status.matches("^(listed|sold|expired|removed|cancelled|canceled)\\b.*"))continue;
            String state=own?status.split("\\b",2)[0]:"seen";
            String listedBy=own?"":sellerLine.group(1).strip();
            int seller=own?0:("by "+listedBy).hashCode();
            var stack=STACK.matcher(name);int qty=1;
            if(stack.matches()){qty=Math.toIntExact(number(stack.group(2)));name=stack.group(1);}
            if(qty<=0||number(price)<=0)continue;
            int ordinal=repeated.merge(name+"|"+price+"|"+qty+"|"+seller,1,Integer::sum);
            if(result.size()>=32)throw new IllegalArgumentException("Unexpected listing count");
            result.add(new Offer(name,qty,number(price),seller,ordinal,own,state,now,listedBy));
        }
        if(page!=null)page.apply(result);
        return result;
    }
    void notify(String message){demoUntil=0;toast=message;until=System.currentTimeMillis()/1000+9;}
    void observe(String raw,long now){observe(fields(raw),now,null);}
    void observe(List<String> f,long now,Durability.Page page){
        banner="";bargain=false;
        if(!data.quests.isEmpty()){
            String maxed=maxedEnchant(f);
            if(maxed!=null&&data.quests.containsKey(maxed)){
                forget(maxed);
                return;
            }
        }
        Quest next=quest(f,now);
        if(next!=null){
            var stats=new TreeMap<String,String>();
            for(var enchant:Book.all)if(enchant.name().equals(next.name())){
                for(var stat:enchant.stats()){
                    int i=f.indexOf(stat.name().toLowerCase(Locale.ROOT));
                    // The server lays out right-aligned values in reverse order.
                    if(i>=2&&f.get(i-1).endsWith("→")){
                        String before=f.get(i-1).replace("→","").strip(),after=f.get(i-2);
                        if(before.length()<30&&after.length()<30)stats.put(stat.name(),before+"  >  "+after);
                    }
                }
            }
            pendingGoals.remove(next.name);
            data.quests.put(next.name,new Quest(next.name,next.level,next.progress,next.goal,next.cost,now,0,stats));dirty=true;
            banner=next.name()+"  •  "+next.count()+" blocks  /  Synced";
            notify(next.name()+(next.ready()?" • Block goal met":" • "+next.count()+" blocks"));
        }
        recordOffers(offers(f,now,page),now);
    }
    void recordOffers(List<Offer> offers,long now){
        if(offers.isEmpty())return;
        var seen=new LinkedHashMap<String,Offer>();
        for(var old:data.history)if(now-old.seen<604800)seen.put(old.key(),old);
        Offer deal=null,match=null,resale=null,alert=null;
        for(var o:offers){
            var old=seen.remove(o.key());seen.put(o.key(),o);
            if(old==null||PriceTrend.window(old.seen())!=PriceTrend.window(o.seen()))PriceTrend.add(data,o);
            if(resaleAlerts&&Resale.below(this,o,now)){
                resale=o;
                if(old==null||!old.vendorEligible||now-old.seen>=300)alert=o;
            }
            if(!o.own&&o.unit()<=data.limits.getOrDefault(o.name,-1d)){
                if(match==null||o.unit()<match.unit())match=o;
                if(old!=null&&now-old.seen<300)continue;
                if(deal==null||o.unit()<deal.unit())deal=o;
            }
        }
        PriceTrend.trim(data,now);
        bargain=match!=null;
        banner=match==null?"AH  •  "+offers.size()+" listings read   /   M > Market for history":"AH  •  "+match.name+"   "+price(match.unit())+" each   /   Under watch limit";
        if(resale!=null){
            var hit=alert==null?resale:alert;
            var quote=Resale.valid(this,hit.name,now);
            banner="AH • "+hit.name+" x"+hit.quantity+"   "+Resale.profitLabel(quote,hit)+"   /   "+quote.vendor()+" "+fmt(quote.unit())+" each";
            bargain=true;
            if(alert!=null){notify(banner);dealUntil=until;}
        }else if(deal!=null)notify("AH • "+deal.name+"   "+price(deal.unit())+" each");
        var all=new ArrayList<>(seen.values());data.history=new ArrayList<>(all.subList(Math.max(0,all.size()-3000),all.size()));dirty=true;
    }
    // Identical stacks can change page and ordinal. Any matching sighting
    // prevents a disappearance inference for the entire ambiguous group.
    void compareBrowse(Set<String> found,long started){
        var updated=new ArrayList<Offer>(data.history.size());
        for(var o:data.history){
            updated.add(o.own||o.seen>=started||found.contains(o.signature())?o:o.missed());
        }
        data.history=updated;dirty=true;
    }
    void forget(String name){
        pendingGoals.remove(name);
        if(data.quests.remove(name)!=null){dirty=true;if(!toast.startsWith("AH"))until=0;}
    }
    // Only accept a named, matching quest with an explicit block count. Never
    // attribute an anonymous progress bar, chat message or lifetime pickaxe total.
    static final Pattern LIVE=Pattern.compile("(?i)^([a-z][a-z '&-]{1,48}?)\\s+(?:level|lv\\.?)\\s*(\\d+)(?:\\s*/\\s*100)?\\s+(?:required )?mutation quest\\s+(?:blocks mined\\s+)?([0-9][0-9,]{0,8})\\s*/\\s*([0-9][0-9,]{0,8})(?:\\s+blocks mined)?$");
    boolean live(String line,long now){
        if(data.quests.isEmpty()||line.length()>512||!line.contains("/"))return false;
        String clean=String.join(" ",fields(line)).replaceAll("[\\s:•|]+"," ").strip();
        if(!clean.toLowerCase(Locale.ROOT).contains("blocks mined"))return false;
        var m=LIVE.matcher(clean);if(!m.matches())return false;
        for(var entry:data.quests.entrySet()){
            var q=entry.getValue();
            if(!q.name.equalsIgnoreCase(m.group(1))||!m.group(2).equals(""+q.level)||number(m.group(4))!=q.goal)continue;
            int value=(int)number(m.group(3));
            if(value<=q.progress||value>q.goal||now<q.synced)return false;
            pendingGoals.remove(q.name);
            entry.setValue(q.read(value,now));dirty=true;
            if(value==q.goal)notify(q.name+" • Block goal met");
            return true;
        }
        return false;
    }
    void mined(){
        String done=null,almost=null;int goals=0,near=0;
        for(var entry:data.quests.entrySet()){
            var q=entry.getValue();if(q.ready())continue;
            var n=q.step();entry.setValue(n);dirty=true;
            if(n.ready()){pendingGoals.add(q.name);done=q.name;goals++;}
            else if(q.total()<Math.ceil(q.goal*.9)&&n.total()>=Math.ceil(q.goal*.9)){almost=q.name;near++;}
        }
        if(goals>0)notify((goals==1?done:goals+" upgrades")+" • Estimated goal reached, awaiting confirmation");
        else if(near>0)notify((near==1?almost:near+" upgrades")+" • About 90% mined");
    }
    void limit(String name,double amount){
        if(amount>0&&Double.isFinite(amount))data.limits.put(name,amount);else data.limits.remove(name);
        dirty=true;
    }
    static String age(long when){return age(when,System.currentTimeMillis()/1000);}
    static String age(long when,long now){
        long sec=Math.max(0,now-when);
        return sec<60?"now":sec<3600?sec/60+"m ago":sec<86400?sec/3600+"h ago":sec/86400+"d ago";
    }
}

