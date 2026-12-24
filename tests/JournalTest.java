package wayfinder;
import java.nio.file.*;
final class JournalTest {
    static void check(boolean yes){if(!yes)throw new AssertionError();}
    static void run()throws Exception{
        check(Book.all.size()==61&&Book.all.stream().mapToInt(e->e.mutations().size()).sum()==305);
        check(Book.all.stream().filter(e->e.name().equals("Black Hole")).findFirst().orElseThrow().cost(40,44)==39200);
        Path tmp=Files.createTempDirectory("wayfinder-test");
        Path path=tmp.resolve("journal.json");
        var j=new Journal(path);
        String quest="ᴀʀᴄʜᴀᴇᴏʟᴏɢɪꜱᴛ\nᴘʀᴇꜱᴇᴛ 2\ue123ʟᴇᴠᴇʟ 86 / 100\n19,250\nɴᴇxᴛ ʟᴇᴠᴇʟ\n52.1%\n51.7% →\nshard bonus\nʀᴇǫᴜɪʀᴇᴅ ᴍᴜᴛᴀᴛɪᴏɴ ǫᴜᴇꜱᴛ\n699/700\nʙʟᴏᴄᴋꜱ ᴍɪɴᴇᴅ";
        j.observe("Mutation level 1/5\n1/1 slots",10);check(j.data.quest==null);
        j.observe(quest,20);check("51.7%  >  52.1%".equals(j.data.stats.get("Shard bonus")));check(j.data.quest.cost()==19250&&j.data.quest.progress()==699);
        j.mined();j.mined();check(j.data.quest.ready()&&j.data.quest.local()==1&&j.toast.contains("confirm"));
        j.observe(quest.replace("699/700","700/700"),30);check(j.data.quest.local()==0&&j.data.quest.ready());
        String ah="BROWSE\nMY LISTINGS 1...\nSELL\n1/300\n30,000\ue122Pet Kibble x30\nb\ue0ffy User - just now\n30,000\nPet Kibble x30\nby User - just now";
        j.limit("Pet Kibble",1000);j.observe(ah,60);
        check(j.data.history.size()==2&&j.data.history.getFirst().unit()==1000&&j.bargain&&j.toast.startsWith("AH"));
        j.observe(ah.replace("just now","4m ago"),300);check(j.data.history.size()==2);
        String own="BROWSE\nMY LISTINGS 1...\nSELL\nYour listings: 2 of 15 slots used\n10,000\nPet Kibble x5\nListed 3h ago - click to take back";
        j.observe(own,310);check(j.data.history.size()==3&&j.data.history.getLast().own()&&!j.bargain);
        j.observe(own.replace("Listed","Sold"),320);check(j.data.history.getLast().state().equals("sold"));
        j.observe(own.replace("Listed","Removed"),325);check(j.data.history.getLast().state().equals("removed"));
        j.observe(ah,330);check(j.data.history.getFirst().state().equals("removed"));
        j.flush(Runnable::run);
        var restored=new Journal(path);
        check(restored.data.stats.equals(j.data.stats)&&!restored.data.stats.isEmpty());check(restored.data.history.size()==3&&restored.data.limits.get("Pet Kibble")==1000&&restored.data.quest.level()==86);
        restored.observe(ah,700000);check(restored.data.history.size()==2);
        Files.delete(path);Files.delete(tmp);
        System.out.println("Quest sync, local estimate, price alerts, item stacks, duplicates, status, retention, save/load and calculator passed.");
    }
}

