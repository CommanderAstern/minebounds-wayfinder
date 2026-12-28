package wayfinder;
import java.nio.file.*;
import net.minecraft.network.chat.*;
import net.minecraft.server.dialog.body.*;
import net.minecraft.resources.Identifier;
import java.util.Optional;
import java.util.List;
final class JournalTest {
    static void check(boolean yes){if(!yes)throw new AssertionError();}
    static HoverEvent.ShowItem itemTitle(String title){
        var patch=net.minecraft.core.component.DataComponentPatch.builder()
            .set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,Component.literal(title)).build();
        return new HoverEvent.ShowItem(new net.minecraft.world.item.ItemStackTemplate(net.minecraft.world.item.Items.PAPER,patch));
    }
    static void run()throws Exception{
        check(Book.all.size()==61&&Book.all.stream().mapToInt(e->e.mutations().size()).sum()==305);
        check(Book.all.stream().filter(e->e.name().equals("Black Hole")).findFirst().orElseThrow().cost(40,44)==39200);
        Path tmp=Files.createTempDirectory("wayfinder-test");
        Path path=tmp.resolve("journal.json");
        var j=new Journal(path);
        String quest="ᴀʀᴄʜᴀᴇᴏʟᴏɢɪꜱᴛ\nᴘʀᴇꜱᴇᴛ 2\ue123ʟᴇᴠᴇʟ 86 / 100\n19,250\nɴᴇxᴛ ʟᴇᴠᴇʟ\n52.1%\n51.7% →\nshard bonus\nʀᴇǫᴜɪʀᴇᴅ ᴍᴜᴛᴀᴛɪᴏɴ ǫᴜᴇꜱᴛ\n699/700\nʙʟᴏᴄᴋꜱ ᴍɪɴᴇᴅ";
        j.observe("Mutation level 1/5\n1/1 slots",10);check(j.data.quests.isEmpty());
        j.observe(quest,20);check("51.7%  >  52.1%".equals(j.data.quests.get("Archaeologist").stats().get("Shard bonus")));check(j.data.quests.get("Archaeologist").cost()==19250&&j.data.quests.get("Archaeologist").progress()==699);
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var tag=new net.minecraft.nbt.CompoundTag();
        tag.putString("id","test");
        var click=new ClickEvent.Custom(Identifier.parse("paper:click_callback"),Optional.of(tag));
        var budget=new int[]{4};
        var menuText=new java.util.ArrayList<String>();
        DialogText.append(menuText,Component.literal("test"),8,budget);
        try{DialogText.append(menuText,Component.literal("x"),8,budget);throw new AssertionError();}
        catch(IllegalArgumentException expected){check(menuText.size()==1);}
        var nested=Component.literal("x").append(Component.literal("Modify").withStyle(s->s.withClickEvent(click)));
        var message=new PlainMessage(nested,200);
        var item=new ItemBody(null,Optional.of(message),false,false,16,16);
        var empty=new ItemBody(null,Optional.empty(),false,false,16,16);
        var messages=DialogText.messages(List.of(item,empty));
        check(messages.equals(List.of(nested))&&messages.getFirst().getString().equals("xModify"));
        check(messages.equals(DialogText.messages(List.of(message))));
        j.mined();j.mined();check(j.data.quests.get("Archaeologist").ready()&&j.data.quests.get("Archaeologist").local()==1&&!j.data.quests.get("Archaeologist").confirmed()&&!j.toast.isBlank());
        j.observe(quest.replace("699/700","700/700"),30);check(j.data.quests.get("Archaeologist").local()==0&&j.data.quests.get("Archaeologist").confirmed());
        String other=quest.replace("ᴀʀᴄʜᴀᴇᴏʟᴏɢɪꜱᴛ","Black Hole").replace("699/700","8/10").replace("86 / 100","50 / 100");
        j.observe(other,31);j.mined();
        check(j.data.quests.size()==2&&j.data.quests.get("Black Hole").total()==9);
        check(j.data.quests.get("Archaeologist").ready()&&j.data.quests.get("Archaeologist").stats().size()==1);
        j.observe(quest.replace("699/700","698/700"),32);j.mined();
        check(j.data.quests.get("Black Hole").ready()&&j.data.quests.get("Archaeologist").total()==699);
        check(!j.live("Blocks mined 700/700",33)&&!j.live("Archaeologist Lv 85 Mutation Quest 700/700 blocks mined",33));
        check(!j.live("Archaeologist Lv 86 Mutation Quest 700/800 blocks mined",33));
        check(j.live("Archaeologist Lv 86 Mutation Quest 700/700 blocks mined",33));
        check(j.data.quests.get("Archaeologist").local()==0&&j.data.quests.get("Black Hole").local()==2);
        var last=new Journal(tmp.resolve("final-level.json"));
        String finalQuest=quest.replace("86 / 100","99 / 100").replace("699/700","749/750");
        last.observe(finalQuest,40);last.observe(other,40);last.mined();
        check(last.hudCount()==2&&last.data.quests.get("Archaeologist").ready()&&!last.data.quests.get("Archaeologist").confirmed());
        last.observe(finalQuest.replace("749/750","750/750"),41);
        check(last.hudCount()==1&&last.data.quests.size()==2&&!last.data.quests.get("Archaeologist").showBar());
        check(last.data.quests.get("Black Hole").showBar());
        last.flush(Runnable::run);last=new Journal(last.file);
        check(last.hudCount()==1&&last.data.quests.size()==2);
        for(String unrelated:List.of("Level 100 / 100","Archaeologist\nMutation level: 5/5",
            "Archaeologist\nLevel 99 / 100\nNext level\nLevel 100 / 100",
            "Archaeologist\nBlack Hole\nLevel 100/100","BROWSE\nMY LISTINGS\nSELL\nArchaeologist\nLevel 100/100")){
            last.observe(unrelated,42);check(last.data.quests.size()==2);
        }
        last.observe("ᴛɪᴇʀ ɪ\ue123ᴀʀᴄʜᴀᴇᴏʟᴏɢɪꜱᴛ\nʟᴇᴠᴇʟ 100 / 100",43);
        check(last.data.quests.size()==1&&last.data.quests.containsKey("Black Hole")&&last.dirty);
        last.mined();check(last.data.quests.get("Black Hole").ready()&&!last.data.quests.get("Black Hole").confirmed());
        last.observe("Black Hole\nLevel: MAX",44);
        check(last.hudCount()==0);
        last.flush(Runnable::run);check(new Journal(last.file).data.quests.isEmpty());
        Files.delete(last.file);
        last.observe(quest,45);check(last.hudCount()==1);
        var labels=new UpgradeLayout.Labels();
        int[] measured={0};
        var font=new net.minecraft.client.StringSplitter((cp,style)->{measured[0]++;return 5.5f;});
        var firstCard=new Journal.Quest("Archaeologist",89,1200,3000,1500,0,0,java.util.Map.of());
        labels.update(firstCard,"",169,10,font);
        check(labels.title.equals("Archaeologist")&&labels.levels.equals("89 > 90")&&labels.levelWidth==39);
        check(labels.progress.equals("1,200 / 3,000"));
        int calls=measured[0];
        labels.update(firstCard,"",169,10,font);
        check(measured[0]==calls);
        var mined=firstCard.step();
        labels.update(mined,"Estimated",169,10,font);
        check(labels.progress.equals("1,201 / 3,000  Estimated"));
        labels.update(mined,"",169,10,font);
        check(labels.progress.equals("1,201 / 3,000"));
        labels.update(mined,"",66,10,font);
        check(labels.title.equals("Arc")&&labels.progress.length()==11);
        var nextCard=new Journal.Quest("Black Hole",90,1201,4000,1500,0,0,java.util.Map.of());
        labels.update(nextCard,"",169,10,font);
        check(labels.title.equals("Black Hole")&&labels.levels.equals("90 > 91")&&labels.progress.equals("1,201 / 4,000"));
        labels.update(nextCard,"",169,11,new net.minecraft.client.StringSplitter((cp,style)->10));
        check(labels.levelWidth==70&&labels.title.equals("Black Hol"));
        var layout=UpgradeLayout.create(1280,680,3,3,0);check(layout.top()==7+layout.width()&&layout.rows()==3);
        for(int height:new int[]{180,240,360,680})for(int count=1;count<=61;count++){
            var seen=new java.util.BitSet();
            for(int tick=0;tick<61;tick++){
                var view=UpgradeLayout.create(400,height,count,3,tick*6);
                check(view.first()<count&&view.top()>=7&&view.top()+36*view.rows()+(count>view.rows()?15:0)+18<=height-58);
                seen.set(view.first(),Math.min(count,view.first()+view.rows()));
            }
            check(seen.cardinality()==count);
        }
        String ah="BROWSE\nMY LISTINGS 1...\nSELL\n1/300\n30,000\ue122Pet Kibble x30\nb\ue0ffy User - just now\n30,000\nPet Kibble x30\nby User - just now";
        j.limit("Pet Kibble",1000);j.observe(ah,60);
        check(j.data.history.size()==2&&j.data.history.getFirst().unit()==1000&&j.bargain&&j.toast.startsWith("AH"));
        check(j.data.history.getLast().listedBy().equals("User"));
        j.observe(ah.replace("just now","4m ago"),300);check(j.data.history.size()==2);
        String own="BROWSE\nMY LISTINGS 1...\nSELL\nYour listings: 2 of 15 slots used\n10,000\nPet Kibble x5\nListed 3h ago - click to take back";
        j.observe(own,310);check(j.data.history.size()==3&&j.data.history.getLast().own()&&!j.bargain);
        j.observe(own.replace("Listed","Sold"),320);check(j.data.history.getLast().state().equals("sold"));
        j.observe(own.replace("Listed","Removed"),325);check(j.data.history.getLast().state().equals("removed"));
        j.observe(ah,330);check(j.data.history.getFirst().state().equals("removed"));
        var compare=new Journal(null);
        compare.observe(ah,100);compare.observe(own.replace("Listed","Sold:"),101);
        var fresh=new Journal.Offer("Other",1,100,3,1,false,"seen",200);
        for(int i=0;i<2;i++){
            compare.recordOffers(List.of(fresh),200);
            compare.compareBrowse(java.util.Set.of(fresh.signature()),200);
            check(compare.data.history.getFirst().state().equals(i==0?"missed":"missing"));
            check(compare.data.history.getFirst().seen()==100&&compare.data.history.get(2).state().equals("sold"));
        }
        compare.observe(ah,300);check(!compare.data.history.getLast().absent());
        // Looking at only part of the market cannot prove that a different listing disappeared.
        compare.observe("BROWSE\nMY LISTINGS\nSELL\nNEWEST\n1/2\n100\nOther\nby Player - just now",310);
        compare.observe("BROWSE\nMY LISTINGS\nSELL\nNEWEST\n2/2",315);
        check(compare.data.history.stream().noneMatch(Journal.Offer::absent));
        j.flush(Runnable::run);
        var restored=new Journal(path);
        check(restored.data.history.getLast().listedBy().equals("User")&&restored.data.history.getFirst().listedBy().isEmpty());
        check(restored.data.quests.equals(j.data.quests)&&!restored.data.quests.isEmpty());check(restored.data.history.size()==3&&restored.data.limits.get("Pet Kibble")==1000&&restored.data.quests.get("Archaeologist").level()==86);
        restored.observe(ah,700000);check(restored.data.history.size()==2);
        restored.forget("Black Hole");check(restored.data.quests.size()==1);
        Files.writeString(path,"{\"quest\":{\"name\":\"Archaeologist\",\"level\":95,\"progress\":485,\"goal\":750,\"cost\":20350,\"synced\":1,\"local\":0},\"stats\":{\"Shard bonus\":\"value\"}}");
        var old=new Journal(path);check(old.data.quests.size()==1&&old.dirty);old.flush(Runnable::run);
        var imported=new Journal(path).data.quests.get("Archaeologist");
        check(imported.progress()==485&&imported.goal()==750&&imported.stats().containsKey("Shard bonus"));
        for(String bad:List.of("{\"history\":[null]}","{\"limits\":{\"x\":null}}","{\"prices\":{\"0\":null}}","{\"quests\":{\"x\":null}}")){
            Files.writeString(path,bad);
            var broken=new Journal(path);
            check(!broken.issue.isEmpty()&&broken.data.history.isEmpty());
            broken.dirty=true;broken.flush(Runnable::run);check(Files.readString(path).equals(bad));
        }
        // Cross the encoder and character buffer boundaries with escaped and
        // multibyte text, then fail a second write after the buffer has drained.
        Files.delete(path);
        var large=new Journal(path);
        var text="\ud83d\udd25\u26cf\ue124".repeat(7000)+"\n\"<ore>";
        large.data.quests.put("Test",new Journal.Quest("Test",1,0,1,0,0,0,java.util.Map.of("data",text)));
        large.dirty=true;large.flush(Runnable::run);
        check(large.issue.isEmpty()&&new Journal(path).data.quests.equals(large.data.quests));
        String original=Files.readString(path);
        check(original.equals(Journal.JSON.toJson(large.data)));
        large.data.limits.put("invalid",Double.NaN);
        large.dirty=true;large.flush(Runnable::run);
        check(!large.issue.isEmpty()&&Files.readString(path).equals(original));
        Files.delete(path);Files.delete(tmp);
        System.out.println("Visible upgrades, local estimate, price alerts, item stacks, duplicates, status, retention, save/load and calculator passed.");
    }
}

