package wayfinder;

import java.util.Locale;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.world.BossEvent;

/** Only aggregate counters for the current world. Never retain server messages. */
final class MiningStats {
    // XP before the NEXT prestige, including filling the last letter. minebounds.com/wiki/ranks
    private static final int[] XP={69999,107037,148940,196211,249398,309099,375968,418522,447977,
        479505,513246,549366,588026,629408,673699,721111,771858,826177,884320,946548,1013160,
        1084458,1160772,1242465,1329897,1423490,1523666,1630889,1745657,1868505,1999999};
    static int goal(int p){return p<0||p>=40?0:XP[Math.min(p,30)];}
    static int cost(int p){return p<=0||p>=40?0:Math.min(120000,4000*p+(p<16?1000:0));}
    private static final String NUMBER="([0-9]{1,9}(?:,[0-9]{3}){0,2}(?:\\.[0-9]{1,3})?)";
    private static final Pattern TOTAL=Pattern.compile("^(?:•\\s*)?Total XP:\\s*"+NUMBER+"$");
    private static final Pattern NEXT=Pattern.compile("^(?:•\\s*)?XP to next rank:\\s*"+NUMBER+"$");
    static final String READY="Ready to prestige";
    // The rank can change format independently of the wallet at the XP cap.
    private static final Pattern RANK=Pattern.compile("^([0-9]{1,2})-([A-Z])$");
    private static final String BAL="([0-9]{1,9}(?:\\.[0-9]{1,3})?[KMBT]?)";
    // Exiles changes the spacing glyphs as each currency's display width changes.
    private static final String GAP="[\\ue000-\\ue0ff]{1,4}";
    private static final Pattern WALLET=Pattern.compile("^"+BAL+GAP+BAL+GAP);
    private static final Pattern BAL_HEADER=Pattern.compile("^Balances \\(([A-Za-z0-9_]{1,16})\\)$");
    private static final Pattern BAL_GEMS=Pattern.compile("^\u2022\\s*\ua45b\\s*((?:[0-9]{1,3}(?:,[0-9]{3}){1,4}|[0-9]{1,15})(?:\\.[0-9]{1,3})?[KMBT]?)$");
    private static final java.lang.reflect.Field EVENTS=events();
    private static java.lang.reflect.Field events(){
        try{
            var f=BossHealthOverlay.class.getDeclaredField("events");
            return f.trySetAccessible()?f:null;
        }catch(ReflectiveOperationException|RuntimeException unsupported){return null;}
    }
    private static final long MIN_SAMPLE_MS=15000,AUTO_MS=60000;
    static long now(){return System.nanoTime()/1_000_000L;}
    private static final int[] WINDOWS={0,5,10,15,30,60};
    private int window=1;
    void loadWindow(Prefs prefs){table=null;window=prefs.num("statsWindow",1,WINDOWS.length);}
    void cycleWindow(Prefs prefs){
        table=null;window=window%WINDOWS.length+1;
        prefs.set("statsWindow",window);
    }
    String windowLabel(){return window==1?"Session":WINDOWS[window-1]+" min";}
    // Keep one hour locally even in Session mode so switching windows needs no new server reads.
    private final class History {
        final TreeMap<Long,Double> samples=new TreeMap<>();
        void record(long t,double value){
            samples.put(t,value);
            while(samples.firstKey()<t-3603000)samples.pollFirstEntry();
        }
        double hourly(long start,long end,double delta,double total){
            if(window!=1){
                // Allow 3s of jitter around the boundary for minute-spaced XP checks.
                var base=samples.ceilingEntry(end-WINDOWS[window-1]*60000L-3000);
                if(base==null)return -1;
                start=base.getKey();
                delta=total-base.getValue();
            }
            return end-start<MIN_SAMPLE_MS?-1:delta*3600000/(end-start);
        }
    }
    private final History xpHistory=new History();
    final class Wallet {
        private final History history=new History();
        double balance=-1,gains;
        long start,last;
        void sample(double value,long t){
            if(balance<0)start=t;
            else if(value>balance)gains+=value-balance;
            balance=value;last=t;
            history.record(t,gains);
        }
        void clear(){balance=-1;gains=0;start=last=0;history.samples.clear();}
        boolean stale(long t){return balance<0||t-last>3000;}
        double hourly(long t){return stale(t)?-1:history.hourly(start,last,gains,gains);}
        String pace(long t){
            if(stale(t))return "Waiting for HUD";
            double rate=hourly(t);
            return rate<0?"--":small(rate);
        }
    }
    // Never alternate rounded boss-bar samples with command replies in one series.
    final Wallet gems=new Wallet(),shards=new Wallet(),bal=new Wallet();
    private long balUntil,balRequested;
    boolean balPending,balMined;
    Wallet gemSource(){return bal.balance>=0?bal:gems;}
    String gemPace(long t){return bal.balance<0?gems.pace(t):bal.pace(bal.last);}
    String lastBalance(){return bal.balance<0?"Run /bal":fmt(bal.balance);}
    int prestige=-1;
    String rank="?";
    long seen,firstAt,sampled,infoUntil,requested,deadline;
    double xp=-1,next=-1,first=-1;
    boolean automatic,mined,pending;
    private boolean confirmedReady,receivedTotal;
    boolean ready(){return prestige!=40&&(confirmedReady||goal(prestige)>0&&xp>=goal(prestige));}
    boolean visible(long t){return ready()||prestige==40||(prestige>=0||gems.balance>=0)&&t-seen<=5000;}
    double progress(){return ready()||prestige==40?1:goal(prestige)>0&&xp>=0?Math.min(1,xp/goal(prestige)):0;}
    String status="";
    void clear(){
        prestige=-1;rank="?";seen=0;automatic=pending=false;requested=balRequested=0;
        reset();
    }
    void reset(){
        resetXp();gems.clear();shards.clear();bal.clear();
        balUntil=0;balPending=balMined=false;
    }
    private void resetXp(){
        confirmedReady=receivedTotal=pending=mined=false;
        table=null;firstAt=sampled=infoUntil=0;xp=next=first=-1;
        xpHistory.samples.clear();status="";
    }
    static double balance(String value){
        double mult=switch(value.charAt(value.length()-1)){
            case 'K'->1e3;case 'M'->1e6;case 'B'->1e9;case 'T'->1e12;default->1;
        };
        return Double.parseDouble(mult==1?value:value.substring(0,value.length()-1))*mult;
    }
    boolean hud(String text,long t){
        int a=text.indexOf('\uefcc'),b=text.indexOf('\uefcd',a+1);
        if(b<0)return false;
        int start=b+1;
        while(start<text.length()&&text.charAt(start)>='\ue000'&&text.charAt(start)<='\uf8ff')start++;
        var wallet=WALLET.matcher(text).region(start,text.length());
        boolean balances=wallet.lookingAt();
        boolean identified=false;
        if(a>=0&&b-a<=48){
            StringBuilder label=new StringBuilder();
            for(int i=a+1;i<b;i++){
                char c=text.charAt(i);
                if(c<'\ue000'||c>'\uf8ff')label.append(c);
            }
            var r=RANK.matcher(label);
            if(r.matches()){
                int p=Integer.parseInt(r.group(1));
                if(p>40)return false;
                // Prestige restarts XP. Wallet gains still belong to this world session.
                if((prestige>=0&&p!=prestige)||(prestige<0&&confirmedReady&&xp!=goal(p)))resetXp();
                if(!rank.equals(r.group(2)))next=-1;
                prestige=p;rank=r.group(2);identified=true;
            }
        }
        // Require the wallet icon and both delimited amounts even if the
        // mining label is missing. Never guess balances from plain numbers.
        if(!identified&&!balances)return false;
        if(!identified){rank="?";next=-1;}
        if(balances){
            gems.sample(balance(wallet.group(1)),t);
            shards.sample(balance(wallet.group(2)),t);
        }
        table=null;seen=t;
        return true;
    }
    void message(String message,long t){message(message,t,"");}
    void message(String message,long t,String player){
        if(message.length()>1024)return;
        if(balUntil<t&&infoUntil<t&&!message.contains("XP Info")&&!message.contains("Balances ("))return;
        for(String line:message.split("\\R",16)){
            String s=line.strip();
            if(s.startsWith("Balances (")){
                var header=BAL_HEADER.matcher(s);
                balUntil=header.matches()&&header.group(1).equalsIgnoreCase(player)?t+3500:0;
                continue;
            }
            if(balUntil!=0&&t<=balUntil&&!s.isEmpty()){
                balUntil=0;
                var amount=BAL_GEMS.matcher(s);
                if(amount.matches()){
                    double value=balance(amount.group(1).replace(",",""));
                    if(value<=9_007_199_254_740_991L){
                        bal.sample(value,t);balPending=balMined=false;table=null;
                        if(status.contains("/bal"))status="";
                    }
                    continue;
                }
            }
            if(s.equals("XP Info")){infoUntil=t+3500;receivedTotal=false;continue;}
            if(infoUntil==0||t>infoUntil)continue;
            var total=TOTAL.matcher(s);
            var remaining=NEXT.matcher(s);
            if(total.matches()){
                double amount=Double.parseDouble(total.group(1).replace(",",""));
                if(amount>100000000)continue;
                if(first<0||amount<xp){first=amount;firstAt=t;xpHistory.samples.clear();}
                xpHistory.record(t,amount);
                receivedTotal=true;confirmedReady=false;
                table=null;sampled=t;xp=amount;next=-1;pending=false;status="";
            }else if(receivedTotal&&(s.equals(READY)||s.equals("\u2022 "+READY))){
                // At login the rank field may already be replaced. Only
                // infer prestige for an exact, unique XP cap (30+ share one).
                if(prestige<0)for(int p=0;p<XP.length-1;p++){
                    if(xp==XP[p]){prestige=p;break;}
                }
                confirmedReady=prestige!=40;table=null;next=-1;infoUntil=0;
            }else if(remaining.matches()&&receivedTotal){
                table=null;next=Double.parseDouble(remaining.group(1).replace(",",""));infoUntil=0;
            }
        }
    }
    double gained(){return first<0?-1:Math.max(0,xp-first);}
    double rate(){return first<0?-1:xpHistory.hourly(firstAt,sampled,gained(),xp);}
    double remaining(){return ready()?0:goal(prestige)>0&&xp>=0?Math.max(0,goal(prestige)-xp):-1;}
    String eta(){
        if(prestige==40)return "Max prestige";
        if(remaining()<0)return "--";
        if(ready())return READY;
        if(rate()<=0)return "--";
        double seconds=3600*remaining()/rate();
        return seconds>=86400*365?"> 1 year":duration((long)Math.ceil(seconds));
    }
    static String duration(long seconds){
        long m=seconds/60,h=m/60;
        if(h>=24)return h/24+"d "+h%24+"h";
        if(h>=1)return h+"h "+m%60+"m";
        return m+"m "+seconds%60+"s";
    }
    static String fmt(double value){
        if(value<0)return "--";
        return String.format(Locale.US,"%,.2f",value).replaceFirst("\\.00$","");
    }
    static String small(double value){
        if(value<0)return "--";
        if(value<10000)return fmt(value);
        double div=value<1e6?1e3:value<1e9?1e6:value<1e12?1e9:1e12;
        return String.format(Locale.US,"%.2f",value/div)+(div==1e3?"K":div==1e6?"M":div==1e9?"B":"T");
    }
    // Format the settings table once per reading. The wallet can also go
    // stale when the rank overlay disappears and no further readings arrive.
    record Table(String rank,String badge,List<String> totals,List<String> rates,String cost,
                 boolean staleShards,boolean staleGems){}
    private Table table;
    Table table(long t){
        boolean staleShards=shards.stale(t),staleGems=gems.stale(t);
        if(table!=null&&table.staleShards==staleShards&&table.staleGems==staleGems)return table;
        int goal=goal(prestige);
        String title=prestige<0?(ready()||gems.balance>=0?"Mining stats":"Waiting for Exiles"):
            "P"+prestige+(ready()||rank.equals("?")?"":"  /  Rank "+rank);
        String badge=prestige==40?"Max prestige":ready()?READY:prestige<0?"":"P"+(prestige+1)+" XP ETA   "+eta();
        String fee=prestige>=0&&prestige<40?"P"+(prestige+1)+" also needs "+fmt(cost(prestige))+" gems. ":"";
        var totals=List.of(fmt(xp),fmt(next),fmt(gained()),
            shards.balance<0?"--":small(shards.gains),gemSource().balance<0?"--":small(gemSource().gains));
        var rates=List.of(goal>0?fmt(goal):"--",fmt(remaining()),small(rate()),shards.pace(t),gemPace(t));
        table=new Table(title,badge,totals,rates,fee,staleShards,staleGems);
        return table;
    }
    private long autoWait(long t){
        long sinceRequest=requested==0?AUTO_MS:t-requested;
        long sinceReading=xp<0?AUTO_MS:t-sampled;
        return Math.max(0,AUTO_MS-Math.min(sinceRequest,sinceReading));
    }
    boolean due(long t){
        // Get a baseline before the first block. Further reads require mining activity.
        return automatic&&!pending&&!balPending&&(xp<0||mined)&&(prestige>=0||gems.balance>=0)&&t-seen<2500&&prestige<40
            &&remaining()!=0&&autoWait(t)==0;
    }
    boolean balanceDue(long t){
        return automatic&&!pending&&!balPending&&(bal.balance<0||balMined)
            &&(prestige>=0||gems.balance>=0)&&t-seen<2500
            &&(requested==0||t-requested>=2000)
            &&(balRequested==0||t-balRequested>=AUTO_MS)&&(bal.balance<0||t-bal.last>=AUTO_MS);
    }
    String hint(long t){
        if(pending)return "Reading XP...";
        if(prestige==40)return "Max prestige";
        if(ready())return READY;
        if(automatic){
            if(xp>=0&&!mined)return "Mine to refresh";
            long wait=autoWait(t);
            return wait==0?"Auto queued":"Auto in "+((wait+999)/1000)+"s";
        }
        if(xp<0)return "Run /xpinfo";
        long wait=MIN_SAMPLE_MS-(t-firstAt);
        if(wait>0)return "/xpinfo in "+((wait+999)/1000)+"s";
        return rate()<0?"Run /xpinfo again":"Manual";
    }
    void request(Wayfinder wf,long t){request(wf,t,false);}
    void request(Wayfinder wf,long t,boolean wallet){
        var mc=Minecraft.getInstance();
        if(!wf.prefs.on("statsEnabled")||!wf.active||wf.world!=mc.level||mc.player==null||mc.getConnection()==null)return;
        long previous=wallet?balRequested:requested;
        if(pending||balPending||previous!=0&&t-previous<5000)return;
        if(!ready()&&((prestige<0&&gems.balance<0)||t-seen>3000)){status="Waiting for the Exiles rank HUD";return;}
        if(wf.auctions.running||wf.sync.busy()){status="Wait for the current check to finish";return;}
        if(wallet){
            balRequested=t;balPending=true;status="Reading /bal...";
            mc.getConnection().sendCommand("bal");
            return;
        }
        requested=t;deadline=t+8000;pending=true;mined=false;status="Reading /xpinfo...";
        mc.getConnection().sendCommand("xpinfo");
    }
    void tick(Wayfinder wf,Minecraft mc){
        long t=now();
        if(EVENTS!=null)try{
            if(EVENTS.get(mc.gui.hud.getBossOverlay()) instanceof Map<?,?> bars){
                int n=0;
                for(Object bar:bars.values()){
                    if(++n>48)break;
                    if(bar instanceof BossEvent b&&hud(b.getName().getString(2048),t))break;
                }
            }
        }catch(IllegalAccessException|RuntimeException unsupported){status="HUD unavailable";}
        if(pending&&t>=deadline){
            pending=automatic=false;status="No XP reply. Try /xpinfo manually.";
        }
        if(balPending&&t-balRequested>=8000){
            balPending=automatic=false;status="No /bal reply. Try /bal manually.";
        }
        if(automatic&&mc.gui.screen()==null&&!wf.sync.busy()&&!wf.auctions.running){
            if(due(t)&&(balRequested==0||t-balRequested>=2000))request(wf,t);
            else if(balanceDue(t))request(wf,t,true);
        }
    }
}
