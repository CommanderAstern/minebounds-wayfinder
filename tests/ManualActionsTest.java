package wayfinder;

import java.lang.classfile.ClassFile;
import java.lang.classfile.instruction.InvokeInstruction;
import java.nio.file.*;
import java.util.*;
import java.util.jar.JarFile;
import net.minecraft.network.chat.*;
import net.minecraft.resources.Identifier;
import net.minecraft.server.dialog.*;
import net.minecraft.server.dialog.body.PlainMessage;
import static wayfinder.Verify.check;

final class ManualActionsTest {
    // Inspect the actual release JAR, including nested classes. A newly added
    // tick, menu parser or other callback must not be able to request a reading.
    static void commands()throws Exception{
        var helpers=Set.of("wayfinder/Menu.openServerMenu","wayfinder/MiningStats.request");
        var blocked=Set.of("send","sendChat","sendUnsignedCommand","sendPacket");
        var buttons=new HashSet<String>();
        var senders=new HashSet<String>();
        var location=Wayfinder.class.getProtectionDomain().getCodeSource().getLocation();
        try(var jar=new JarFile(Path.of(location.toURI()).toFile())){
            check(jar.getEntry("wf-mixins.json")==null,"no dialog or sound interception configuration");
            for(var file:Collections.list(jar.entries())){
                if(!file.getName().endsWith(".class"))continue;
                check(!file.getName().startsWith("wayfinder/mixin/"),"no dialog or sound interceptors");
                try(var stream=jar.getInputStream(file)){
                    var model=ClassFile.of().parse(stream.readAllBytes());
                    for(var method:model.methods()){
                        if(method.code().isEmpty())continue;
                        String caller=model.thisClass().asInternalName()+"."+method.methodName().stringValue();
                        for(var instruction:method.code().get())if(instruction instanceof InvokeInstruction call){
                            String name=call.name().stringValue(),target=call.owner().asInternalName()+"."+name;
                            check(!blocked.contains(name)
                                &&!target.contains("ServerboundCustomClickActionPacket"),"unexpected network action in "+caller);
                            if(name.equals("sendCommand"))senders.add(caller);
                            if(helpers.contains(target)&&!target.equals(caller)){
                                check(caller.startsWith("wayfinder/Menu.lambda$"),"non-button command request in "+caller);
                                buttons.add(target);
                            }
                        }
                    }
                }
            }
        }
        check(senders.equals(helpers)&&buttons.equals(helpers),"only the two manual command handlers may send commands");
    }

    // Menu controls are present in real dialogs. A manual visit only reads
    // visible rows, regardless of search terms, sort order or page number.
    static void visit(Journal journal,String header,int total,long time){
        var click=new ClickEvent.Custom(Identifier.parse("paper:click_callback"),Optional.empty());
        var next=Component.literal("Next page").withStyle(s->s.withClickEvent(click)
            .withHoverEvent(new HoverEvent.ShowText(Component.literal("1\nHidden\nby Alex - just now"))));
        var body=Component.literal(total+"\nSewer Key x2\nby Alex - just now\n").append(next);
        var common=new CommonDialogData(Component.literal("BROWSE\nMY LISTINGS\nSELL\n"+header),
            Optional.empty(),false,false,null,List.of(new PlainMessage(body,200)),List.of());
        var dialog=new NoticeDialog(common,null);
        journal.observe(String.join("\n",DialogText.lines(dialog)),time);
        check(next.getStyle().getClickEvent()==click,"the original dialog keeps its player control");
    }

    static void upgrade()throws Exception{
        var folder=Files.createTempDirectory("wf-manual");
        var settings=folder.resolve("settings.properties");
        try{
            Files.writeString(settings,"autoAuction=true\nahAllPages=true\nahScanMode=DEEP\nahInterval=1\nvendorProfit=2000\n");
            var prefs=new Prefs(folder);
            check(prefs.issue.isEmpty()&&prefs.vendorProfit()==2000,"keep the player's existing alert threshold");
            for(var key:List.of("autoAuction","ahAllPages","ahScanMode","ahInterval"))
                check(!prefs.values.containsKey(key),"retired preference still active "+key);
        }finally{
            Files.deleteIfExists(settings);
            Files.deleteIfExists(folder.resolve("timers.tsv"));
            Files.delete(folder);
        }
    }
    static void run()throws Exception{
        commands();
        upgrade();
        var j=new Journal(null);
        j.limit("Sewer Key",10000);
        visit(j,"Sewer Key\nx\nCHEAPEST\n7/9",19800,100);
        check(j.data.history.size()==1&&j.data.history.getFirst().unit()==9900&&j.bargain,"only the visible stack triggers the watch");
        visit(j,"PRICIEST\n37/470",32000,105);
        visit(j,"NEWEST\n1/471",19800,110);
        check(j.data.history.size()==2&&j.data.history.getLast().seen()==110,"out-of-order visits refresh existing offers");
        check(j.data.history.stream().noneMatch(Journal.Offer::absent),"manual browsing cannot establish a disappearance");
        check(j.data.history.stream().allMatch(o->o.name().equals("Sewer Key")),"hover text cannot create offers");
        System.out.println("Manual command boundaries and visible auction dialogs passed.");
    }
}
