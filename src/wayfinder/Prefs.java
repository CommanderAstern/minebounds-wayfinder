package wayfinder;
import java.util.*;
import java.nio.file.*;
import java.io.*;
import java.time.Instant;

final class Prefs {
    final Properties values=new Properties();
    final Path folder;
    String issue="";
    List<Mine> mines;
    Prefs(Path folder){
        this.folder=folder;
        try{
            Files.createDirectories(folder);
            Path config=folder.resolve("settings.properties");
            if(Files.exists(config))try(var in=Files.newInputStream(config)){values.load(in);}
            values.remove("mutationReduction");
            values.remove("panel.codex");
            values.remove("panel.gear");
            // The old fastest preset becomes 0.6 s. Keep slower choices unchanged.
            if(values.containsKey("ahDelay")&&!values.containsKey("ahPageDelay")){
                int old=num("ahDelay",1,4);
                values.setProperty("ahPageDelay",Integer.toString(old==1?1:old+1));
            }
            values.remove("ahDelay");
            Path times=folder.resolve("timers.tsv");
            if(!Files.exists(times))try(var src=Prefs.class.getResourceAsStream("/wf-timers.tsv")){Files.copy(src,times);}
            mines=parse(Files.readAllLines(times));
        }catch(Exception e){
            issue="Config error • using wiki timers";
            try(var src=Prefs.class.getResourceAsStream("/wf-timers.tsv")){
                mines=parse(new String(src.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8).lines().toList());
            }catch(Exception ex){mines=List.of();}
        }
    }
    static List<Mine> parse(List<String> lines){
        var list=new ArrayList<Mine>();
        for(String line:lines){
            if(line.isBlank()||line.startsWith("#"))continue;
            String[] v=line.split("\t");
            int cycle=Integer.parseInt(v[2]),duration=Integer.parseInt(v[3]);
            // Existing profiles keep a local copy. Match only old bundled rows
            // so edited schedules and separately saved sync times still apply.
            switch(line){
                case "Lakeside Grotto\t2026-12-21T20:00:00+00:00\t18000\t0" -> duration=1800;
                case "Depths of Despair\t2026-12-22T02:00:00+00:00\t18000\t1800",
                     "Warden's Sanctum\t2026-12-22T06:30:00+00:00\t18000\t1800" -> cycle=32400;
            }
            list.add(new Mine(v[0],Instant.parse(v[1]).getEpochSecond(),cycle,duration));
        }
        if(list.isEmpty())throw new IllegalArgumentException();
        return List.copyOf(list);
    }
    boolean on(String k){return Boolean.parseBoolean(values.getProperty(k,k.startsWith("done.")||k.equals("lowPower")||k.equals("coverage")||k.equals("autoAuction")||k.equals("ahAllPages")||k.equals("rankaOnly")||k.equals("statsEnabled")?"false":"true"));}
    int num(String k,int def,int max){
        String value=values.getProperty(k);
        if(value==null)return Math.clamp(def,1,max);
        try{return Math.clamp(Integer.parseInt(value),1,max);}
        catch(NumberFormatException ex){return def;}
    }
    void toggle(String k){set(k,!on(k));}
    int vendorMargin(){
        try{return Math.clamp(Integer.parseInt(values.getProperty("vendorMargin","0")),0,99);}
        catch(NumberFormatException ex){return 0;}
    }
    static long parseProfit(String input){
        String amount=input.strip();
        if(!amount.matches("[0-9]{1,12}|[0-9]{1,3}(?:,[0-9]{3}){1,3}"))throw new NumberFormatException();
        return Long.parseLong(amount.replace(",",""));
    }
    long vendorProfit(){
        try{return Math.clamp(Long.parseLong(values.getProperty("vendorProfit","0")),0L,999_999_999_999L);}
        catch(NumberFormatException ex){return 0;}
    }
    void set(String k,Object v){
        if(v==null)values.remove(k);else values.setProperty(k,String.valueOf(v));
        try{
            Path tmp=folder.resolve("settings.tmp");
            try(var out=Files.newOutputStream(tmp)){values.store(out,"Wayfinder local preferences");}
            Files.move(tmp,folder.resolve("settings.properties"),StandardCopyOption.REPLACE_EXISTING);
        }catch(IOException e){issue="Settings could not be saved";}
    }
    record Mine(String name,long epoch,int cycle,int duration){
        Mine{if(cycle<60||duration<0||duration>=cycle||name.isBlank())throw new IllegalArgumentException();}
        String key(){return "clock."+name;}
        Reading read(long now){
            long elapsed=Math.floorMod(now-epoch,cycle);
            boolean open=elapsed<(duration==0?60:duration);
            int seconds=(int)(open?(duration==0?60:duration):cycle)-(int)elapsed;
            return new Reading(this,open,seconds,open&&duration==0?"Started":(open?"Open ":"In ")+format(seconds));
        }
    }
    static String format(int secs){
        int h=secs/3600,m=secs/60%60,s=secs%60;
        return (h>0?h+"h ":"")+m+"m"+(h>0?"":" "+s+"s");
    }
    record Reading(Mine mine,boolean open,int seconds,String text){}
    String anchorKey(Mine m){return "opening."+m.name();}
    boolean custom(Mine m){return values.containsKey(anchorKey(m));}
    void align(Mine m,long now){set(anchorKey(m),now);}
    void restore(Mine m){set(anchorKey(m),null);}
    Reading reading(Mine m,long now){
        if(custom(m))try{
            var aligned=new Mine(m.name(),Long.parseLong(values.getProperty(anchorKey(m))),m.cycle(),m.duration());
            return aligned.read(now);
        }catch(NumberFormatException ignored){}
        return m.read(now);
    }
    boolean allTimers(){
        return values.containsKey("timerAll")?on("timerAll"):!values.containsKey("rows");
    }
    int timerCount(){return allTimers()?mines.size():num("rows",2,6);}
    List<Reading> clocks(long now){
        return mines.stream().filter(m->on(m.key())).map(m->reading(m,now))
            .sorted(Comparator.comparing(Reading::open).reversed().thenComparingInt(Reading::seconds)).toList();
    }
}
