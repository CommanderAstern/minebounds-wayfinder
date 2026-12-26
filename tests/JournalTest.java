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
        var link=new Auctions.Control("Next page\nPage 2 of 317",click);
        check(Auctions.navigation(List.of(link),"next page",2)==click);
        check(Auctions.navigation(List.of(link,new Auctions.Control("Buy",click)),"next page",2)==null);
        check(!Auctions.matches("Next page\nPage 2 of 317\nConfirm purchase",false,2));
        var nested=Component.literal("x").append(Component.literal("Modify").withStyle(s->s.withClickEvent(click)));
        var message=new PlainMessage(nested,200);
        var item=new ItemBody(null,Optional.of(message),false,false,16,16);
        var empty=new ItemBody(null,Optional.empty(),false,false,16,16);
        var buttons=QuestSync.controls(DialogText.messages(List.of(item,empty)));
        check(buttons.size()==1&&buttons.get(click).span().equals("Modify"));
        check(buttons.equals(QuestSync.controls(DialogText.messages(List.of(message)))));
        var altTag=new net.minecraft.nbt.CompoundTag();
        altTag.putString("id","second");
        var altClick=new ClickEvent.Custom(click.id(),Optional.of(altTag));
        var scan=new Auctions(null);
        scan.running=true;scan.single=false;scan.next=click;
        scan.pass.page=50;scan.pass.total=432;scan.pass.count=250;
        scan.scheduleNext(1000);
        check(scan.due==1600&&scan.deadline==10000);
        check(scan.reopen()&&scan.next==null&&scan.resumeNext==-1);
        var forward=new Auctions.Control("Next page\nPage 51 of 433",altClick);
        check(!scan.resume(new Auctions.Page(50,433,false),List.of(forward)));
        check(scan.next==altClick&&scan.pass.count==250&&scan.resumeNext==51);
        check(scan.resume(new Auctions.Page(51,433,false),List.of())&&scan.resumeNext==0);
        check(scan.reopen()&&!scan.resume(new Auctions.Page(1,317,false),List.of(link)));
        check(scan.resumeNext==2&&scan.next==click&&scan.pass.page==50);
        check(!scan.resume(new Auctions.Page(3,317,false),List.of())&&scan.failed&&!scan.running&&scan.next==null);
        check(scan.reopen()&&!scan.resume(new Auctions.Page(50,433,true),List.of(forward))&&scan.next==null);
        check(scan.reopen()&&!scan.resume(new Auctions.Page(52,433,false),List.of())&&scan.next==null);
        check(scan.reopen()&&scan.reopen()&&scan.reopen()&&!scan.reopen()&&scan.resumeNext==0);
        scan.reopen();scan.cancel();check(scan.resumeNext==0&&scan.reopens==0&&!scan.running);
        var icon=Component.literal("\ue133").withStyle(s->s.withClickEvent(click).withHoverEvent(itemTitle("ᴛɪᴇʀ ɪ\ue123ᴀʀᴄʜᴀᴇᴏʟᴏɢɪꜱᴛ")));
        var otherIcon=Component.literal("\ue133").withStyle(s->s.withClickEvent(altClick).withHoverEvent(itemTitle("Tier I Black Hole")));
        var grid=new PlainMessage(Component.empty().append(icon).append(otherIcon),200);
        var gridBody=new ItemBody(null,Optional.of(grid),false,false,16,16);
        var choices=QuestSync.controls(DialogText.messages(List.of(gridBody)));
        check(choices.size()==2&&QuestSync.unique(choices,choices.get(click)).equals(click));
        check(QuestSync.matchesName(choices.get(click),"Archaeologist"));
        var sounds=new QuestSync(null);
        var pageSound=Identifier.parse("minebounds:enchant_ui_page");
        check(!sounds.consumePageSound(pageSound,100));
        sounds.expectPageSound(0,100);
        check(!sounds.consumePageSound(pageSound,101));
        for(int step=1;step<=3;step++){
            long now=step*1000;
            if(step==3)sounds.stop("Done");
            sounds.expectPageSound(step,now);
            check(!sounds.consumePageSound(Identifier.parse("minecraft:ui.button.click"),now));
            check(!sounds.consumePageSound(Identifier.parse("minebounds:alert"),now));
            check(sounds.consumePageSound(pageSound,now+42));
            check(!sounds.consumePageSound(pageSound,now+43));
        }
        sounds.expectPageSound(2,4000);check(!sounds.consumePageSound(pageSound,4500));
        sounds.expectPageSound(2,5000);sounds.command("enchants");check(!sounds.consumePageSound(pageSound,5001));
        sounds.expectPageSound(2,6000);sounds.cancel();check(!sounds.consumePageSound(pageSound,6001));
        sounds.expectPageSound(2,7000);sounds.reset();check(!sounds.consumePageSound(pageSound,7001));
        var select=new QuestSync.Button("icon","Archaeologist   Tier I   Click to select");
        var modify=new QuestSync.Button("Modify","");
        var viewButton=new QuestSync.Button("Upgrades","");
        var route=java.util.List.of(select,modify,viewButton);
        var tracked=j.data.quests.get("Archaeologist");
        check(QuestSync.safe(route,tracked));
        var modifyLabel=new QuestSync.Button("\ue832ᴍᴏᴅɪꜰʏ\ue833","Paper");
        var upgradesLabel=new QuestSync.Button("\ue832ᴜᴘɢʀᴀᴅᴇꜱ\ue833","Paper");
        check(QuestSync.safe(List.of(choices.get(click),modifyLabel,upgradesLabel),tracked));
        check(!QuestSync.safe(List.of(choices.get(altClick),modifyLabel,upgradesLabel),tracked));
        check(!QuestSync.safe(List.of(choices.get(click),modifyLabel,new QuestSync.Button("Mutations","Paper")),tracked));
        check(!QuestSync.safe(java.util.List.of(select,modify,new QuestSync.Button("Upgrade","")),tracked));
        check(!QuestSync.safe(java.util.List.of(select,modify,modify),tracked));
        check(QuestSync.unique(java.util.Map.of(1,modify,2,modify),modify)==null);
        check(QuestSync.unique(java.util.Map.of(1,viewButton,2,modify),modify)==2);
        check(!QuestSync.valid(new QuestSync.Route(route,85,700),tracked));
        check(!QuestSync.valid(new QuestSync.Route(route,86,701),tracked));
        j.mined();j.mined();check(j.data.quests.get("Archaeologist").ready()&&j.data.quests.get("Archaeologist").local()==1&&j.toast.contains("confirm"));
        j.observe(quest.replace("699/700","700/700"),30);check(j.pendingGoals.isEmpty()&&j.data.quests.get("Archaeologist").local()==0&&j.data.quests.get("Archaeologist").confirmed());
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
        check(last.hudCount()==2&&last.pendingGoals.contains("Archaeologist"));
        last.observe(finalQuest.replace("749/750","750/750"),41);
        check(last.hudCount()==1&&last.data.quests.size()==2&&!last.data.quests.get("Archaeologist").showBar());
        check(last.data.quests.get("Black Hole").showBar()&&last.pendingGoals.isEmpty());
        last.flush(Runnable::run);last=new Journal(last.file);
        check(last.hudCount()==1&&last.data.quests.size()==2);
        for(String unrelated:List.of("Level 100 / 100","Archaeologist\nMutation level: 5/5",
            "Archaeologist\nLevel 99 / 100\nNext level\nLevel 100 / 100",
            "Archaeologist\nBlack Hole\nLevel 100/100","BROWSE\nMY LISTINGS\nSELL\nArchaeologist\nLevel 100/100")){
            last.observe(unrelated,42);check(last.data.quests.size()==2);
        }
        last.observe("ᴛɪᴇʀ ɪ\ue123ᴀʀᴄʜᴀᴇᴏʟᴏɢɪꜱᴛ\nʟᴇᴠᴇʟ 100 / 100",43);
        check(last.data.quests.size()==1&&last.data.quests.containsKey("Black Hole")&&last.dirty);
        last.mined();check(last.pendingGoals.contains("Black Hole"));
        last.observe("Black Hole\nLevel: MAX",44);
        check(last.pendingGoals.isEmpty()&&last.hudCount()==0);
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
        labels.update(mined,"Checking",169,10,font);
        check(labels.progress.equals("1,201 / 3,000  Checking"));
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
            var pass=new Auctions.Pass();
            pass.record(new Auctions.Page(1,1,false),java.util.List.of(fresh),compare,200);
            check(pass.compare(compare));
            check(compare.data.history.getFirst().state().equals(i==0?"missed":"missing"));
            check(compare.data.history.getFirst().seen()==100&&compare.data.history.get(2).state().equals("sold"));
        }
        compare.observe(ah,300);check(!compare.data.history.getLast().absent());
        var partial=new Auctions.Pass();
        partial.record(new Auctions.Page(1,2,false),java.util.List.of(fresh),compare,310);
        check(!partial.compare(compare));
        partial.record(new Auctions.Page(2,2,false),java.util.List.of(),compare,315);
        check(!partial.compare(compare)&&compare.data.history.stream().noneMatch(Journal.Offer::absent));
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
        System.out.println("Quest sync, local estimate, price alerts, item stacks, duplicates, status, retention, save/load and calculator passed.");
    }
}

