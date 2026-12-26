package wayfinder;
import java.nio.file.Files;
import static wayfinder.Verify.check;

final class StatsTest {
    static String hud(int p,String shards){
        return "1.2x\uefcc\ue002"+p+"\uf002-\uf002P\uf070\uefcd\uf0641.7M\ue011"+shards+"\ue0118.52K";
    }
    static void run() throws Exception {
        var dir=Files.createTempDirectory("hud-");
        try{
            var prefs=new Prefs(dir);
            check(!prefs.on("statsEnabled"),"fresh install has stats off");
            prefs.set("statsEnabled",true);
            check(new Prefs(dir).on("statsEnabled"),"explicit opt-in persists");
            prefs.set("statsEnabled",false);
            check(!new Prefs(dir).on("statsEnabled"),"disable persists");
            prefs.set("panel.codex","5419,3649");
            prefs.set("panel.gear","8000,2500");
            var restored=new Prefs(dir);
            check(!restored.values.containsKey("panel.codex")&&!restored.values.containsKey("panel.gear"),"ignore old popup locations");
            var rates=new MiningStats();
            rates.loadWindow(prefs);
            check(rates.windowLabel().equals("Session"),"session default");
            rates.hud(hud(13,"99.6K"),1000);
            rates.message("XP Info\nTotal XP: 365,000",1000);
            String live="\uefcc\ue0021\uf0023\uf002-\uf002Q\uf070\uefcd\uf0641.3M\ue012170K\ue0128.52K\uf074";
            rates.hud(live,301000);
            rates.message("XP Info\nTotal XP: 366,000",301000);
            check(rates.shards.balance==170000&&rates.shards.gains==70400&&rates.gems.balance==1300000,"100K glyph change");
            rates.hud(live.replace("170K","171K").replace("1.3M","1.4M"),601000);
            rates.message("XP Info\nTotal XP: 369,000",601000);
            check(rates.shards.hourly(601000)==428400&&rates.rate()==24000,"session average");
            String sessionEta=rates.eta();
            var summary=rates.table(601000);
            check(summary==rates.table(601100)&&summary.rates().get(3).equals("428.40K"),"reuse stable settings values");
            check(summary.badge().endsWith(sessionEta)&&summary.rank().endsWith("Q"),"current rank and ETA");
            rates.cycleWindow(prefs);
            check(rates.shards.hourly(601000)==12000&&rates.gems.hourly(601000)==1200000,"recent currency averages");
            check(rates.rate()==36000&&!sessionEta.equals(rates.eta())&&rates.gained()==4000&&rates.shards.gains==71400,"ETA changes without losing totals");
            var recent=rates.table(601100);
            check(recent!=summary&&recent.rates().get(3).equals("12.00K")&&recent.badge().endsWith(rates.eta()),"window refreshes table");
            check(recent==rates.table(604000)&&rates.table(604001).rates().get(3).equals("Waiting for HUD"),"stale with no new messages");
            var reopened=new MiningStats();
            reopened.loadWindow(new Prefs(dir));
            check(reopened.windowLabel().equals("5 min"),"window persists");
            rates.hud(live.replace("\ue012","-"),605000);
            check(rates.shards.hourly(605000)<0&&rates.shards.pace(605000).equals("Waiting for HUD"),"no silent decay on unreadable amounts");
            rates.hud(live.replace("170K","172K").replaceFirst("\ue012","\ue010"),606000);
            check(!rates.shards.stale(606000)&&rates.shards.gains==72400,"resume across mixed padding");
            rates.message("XP Info\nTotal XP: 370,000",1001000);
            check(rates.rate()<0,"no XP estimate across a gap longer than the window");
            for(String label:new String[]{"10 min","15 min","30 min","60 min","Session"}){
                rates.cycleWindow(prefs);
                check(rates.windowLabel().equals(label),"cycle "+label);
            }
            rates.cycleWindow(prefs);
            rates.reset();
            rates.message("XP Info\nTotal XP: 370,100",1101000);
            check(rates.rate()<0&&rates.shards.balance<0&&rates.windowLabel().equals("5 min"),"new session clears rolling history only");
            check(HudLayout.savedOpacity(prefs)==50,"50 percent HUD default");
            check(HudLayout.tint(0xe70d1723,50)==0x800d1723&&HudLayout.tint(0xff654321,0)==0x654321
                &&HudLayout.tint(0x00123456,100)==0xff123456,"alpha range preserves color");
            check(HudLayout.sliderValue(-20,10,100)==0&&HudLayout.sliderValue(60,10,100)==50
                &&HudLayout.sliderValue(250,10,100)==100,"slider clamps drag");
            prefs.set("hudOpacity",0);
            check(HudLayout.savedOpacity(new Prefs(dir))==0,"transparent background persists");
            prefs.set("hudOpacity","bad");
            check(HudLayout.savedOpacity(prefs)==50,"bad setting recovery");
            var pos=new PanelPosition(prefs,"stats");
            pos.layout(800,480,220,190,290,145);
            pos.start(300,151);pos.move(107,100);
            check(pos.x==97&&pos.y==94&&pos.contains(100,100),"pointer anchor");
            pos.drop(prefs,-200,900);
            var saved=new PanelPosition(new Prefs(dir),"stats");
            saved.layout(480,270,200,170,140,50);
            check(saved.x==3&&saved.y==97,"drag limits survive resize");
            saved.reset(prefs);saved.layout(480,270,200,170,140,50);
            check(saved.x==140&&saved.y==50&&!saved.custom(),"reset placement");
        }finally{
            Files.deleteIfExists(dir.resolve("settings.properties"));
            Files.deleteIfExists(dir.resolve("timers.tsv"));
            Files.deleteIfExists(dir);
        }

        var units=new MiningStats();
        units.hud(hud(13,"999K"),1000);
        units.hud(hud(13,"1M").replace('\ue011','\ue013'),61000);
        check(units.shards.gains==1000&&units.shards.hourly(61000)==60000,"K to M boundary");
        units.hud(hud(13,"1.23M").replace('\ue011','\ue010'),121000);
        check(units.shards.balance==1230000&&units.shards.gains==231000,"decimal millions");
        units.hud(hud(13,"2.5B").replace("1.7M","1.23T").replace('\ue011','\ue012'),181000);
        check(units.shards.balance==2500000000L&&units.gems.balance==1230000000000L,"B and T wallet suffixes");
        units.hud(hud(13,"3.75T"),241000);
        check(units.shards.balance==3750000000000L,"decimal trillions");
        check(MiningStats.small(1.23e9).equals("1.23B")&&MiningStats.small(units.shards.balance).equals("3.75T"),"compact wallet rates");
        var s=new MiningStats();
        check(!s.automatic&&!s.hud("1.7M 6.58K",1),"requires HUD markers");
        check(s.hud(hud(13,"6.58K"),1000)&&s.prestige==13&&s.rank.equals("P"),"prestige and rank");
        check(s.gems.balance==1700000&&s.shards.balance==6580,"wallet order");
        check(!s.due(1000)&&s.hint(1000).equals("Run /xpinfo"),"manual mode never polls");
        s.automatic=true;
        check(!s.mined&&s.due(1000),"auto starts before mining");
        s.pending=true;
        check(!s.due(1000),"no duplicate request");
        s.automatic=false;
        var before=s.table(1001);
        s.message("Player: Total XP: 500",1001);
        s.message("• Total XP: 100",1001);
        check(s.xp<0,"ignore unrelated chat");
        s.message("XP Info",1001);
        s.message("• Total XP: 364,752.20",1002);
        var partial=s.table(1002);
        check(before!=partial&&partial.totals().get(0).equals("364,752.20")&&partial.totals().get(1).equals("--"),"partial XP reply");
        s.message("• XP to next rank: 7,089.80",1003);
        check(s.table(1003).totals().get(1).equals("7,089.80"),"next rank reply refreshes immediately");
        s.message("Melee Lvl 20 · 25,980/27,233 XP (1,253 to go)",1004);
        check(s.xp==364752.20&&s.next==7089.8&&Math.abs(s.remaining()-264655.8)<.01,"rank versus prestige");
        check(s.eta().equals("--")&&s.rate()<0,"no fabricated rate");
        check(s.hint(15002).equals("/xpinfo in 1s")&&s.hint(16002).equals("Run /xpinfo again"),"manual next step");
        s.hud(hud(13,"6.78K"),61000);
        s.automatic=true;
        check(!s.due(61002)&&s.hint(61002).equals("Mine to refresh"),"no idle polling");
        s.automatic=false;
        check(s.shards.gains==200&&s.shards.hourly(61000)==12000,"session shard rate");
        s.hud(hud(13,"5K"),61001);
        check(s.shards.gains==200,"spending is not earnings");
        s.mined=true;check(!s.due(61002),"manual by default");
        s.automatic=true;
        check(!s.due(61001)&&s.due(61002),"respect mining interval");
        check(s.hint(61001).equals("Auto in 1s"),"auto countdown");
        s.message("XP Info\n• Total XP: 365,752.20\n• XP to next rank: 6,089.80",61002);
        check(s.rate()==60000&&s.gained()==1000&&s.eta().equals("4h 23m"),"two XP endpoints");
        s.message("XP Info\n• Total XP: 629,408",122000);
        check(s.eta().equals("XP ready")&&!s.due(122001),"complete");
        s.hud(hud(14,"5K"),123001);
        check(s.xp<0&&s.rate()<0&&s.next<0,"prestige resets rates");
        check(MiningStats.goal(0)==69999&&MiningStats.goal(39)==1999999&&MiningStats.goal(40)==0,"prestige boundaries");
        check(MiningStats.cost(13)==53000&&MiningStats.cost(16)==64000&&MiningStats.cost(39)==120000,"gem costs");
        check(s.table(123001).badge().startsWith("P15")&&s.table(123001).totals().get(0).equals("--"),"fresh prestige table");
        s.clear();check(s.table(123001).badge().isEmpty()&&s.table(123001).cost().isEmpty(),"clear settings table");
        check(!s.automatic&&s.shards.balance<0&&s.prestige<0,"world reset");
        System.out.println("Session stats, wallet rounding, XP goal, rates, resets and cooldown passed.");
    }
}
