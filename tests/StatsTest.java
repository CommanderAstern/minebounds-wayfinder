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
        s.message("Player: Total XP: 500",1001);
        s.message("• Total XP: 100",1001);
        check(s.xp<0,"ignore unrelated chat");
        s.message("XP Info",1001);
        s.message("• Total XP: 364,752.20",1002);
        s.message("• XP to next rank: 7,089.80",1003);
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
        s.clear();check(!s.automatic&&s.shards.balance<0&&s.prestige<0,"world reset");
        System.out.println("Session stats, wallet rounding, XP goal, rates, resets and cooldown passed.");
    }
}
