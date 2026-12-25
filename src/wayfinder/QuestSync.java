package wayfinder;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.*;
import net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket;
import net.minecraft.server.dialog.Dialog;
import net.minecraft.resources.Identifier;

// Learn only a direct /enchants -> enchant -> Modify -> Upgrades walkthrough.
// Keep visual signatures in memory. Each request must supply fresh, unique controls.
final class QuestSync {
    record Button(String span,String hover){}
    record Route(List<Button> buttons,int level,int goal){}
    final Wayfinder wf;
    QuestSync(Wayfinder wf){this.wf=wf;}
    final Map<String,Route> routes=new LinkedHashMap<>();
    final List<Button> trail=new ArrayList<>();
    Map<ClickEvent.Custom,Button> offered=Map.of();
    long learnUntil,due,deadline,nextAllowed;
    boolean automatic,sending,waiting;
    String target="",status="Open /enchants > enchant > Modify > Upgrades once per session";
    int step;
    ClickEvent.Custom next;
    // The server sends a page sound just after each accepted navigation response,
    // including the last one, when the check has already stopped.
    private static final Identifier PAGE_SOUND=Identifier.parse("minebounds:enchant_ui_page");
    private long pageSoundUntil;
    void expectPageSound(int responseStep,long now){
        pageSoundUntil=responseStep>0?now+500:0;
    }
    boolean consumePageSound(Identifier id,long now){
        if(now>=pageSoundUntil||!PAGE_SOUND.equals(id))return false;
        pageSoundUntil=0;
        System.out.println("[Wayfinder] Suppressed background enchant page sound");
        return true;
    }
    boolean busy(){return !target.isEmpty();}
    void clearLesson(){learnUntil=0;offered=Map.of();trail.clear();}
    void reset(){
        clearLesson();routes.clear();automatic=false;nextAllowed=0;
        stop("Open /enchants > enchant > Modify > Upgrades once per session");
    }
    void stop(String reason){
        pageSoundUntil=0;target="";next=null;waiting=false;step=0;status=reason;
    }
    void cancel(){automatic=false;clearLesson();stop("Stopped");}
    void error(String reason){
        automatic=false;stop(reason);
        System.out.println("[Wayfinder] Quest sync stopped • "+reason);
        wf.journal.notify(reason);
    }
    void command(String cmd){
        if(sending)return;
        pageSoundUntil=0;
        if(busy())stop("Manual command took priority");
        clearLesson();
        if(cmd.matches("(?i)/?enchants"))learnUntil=System.currentTimeMillis()+90000;
    }
    // Enchant icons share a glyph. The stable identity is the item's title,
    // not the lore (which can change) or the server's one-use callback ID.
    static String hoverTitle(HoverEvent hover){
        if(hover instanceof HoverEvent.ShowText text)return text.value().getString(4096);
        if(hover instanceof HoverEvent.ShowItem item){
            var title=item.item().components().get(DataComponentMap.EMPTY,DataComponents.CUSTOM_NAME);
            if(title==null)title=item.item().components().get(DataComponentMap.EMPTY,DataComponents.ITEM_NAME);
            if(title!=null)return MutationReader.clean(title.getString(256));
        }
        return "";
    }
    static Map<ClickEvent.Custom,Button> controls(Dialog dialog){
        return controls(DialogText.messages(dialog.common().body()));
    }
    static Map<ClickEvent.Custom,Button> controls(List<Component> messages){
        var out=new LinkedHashMap<ClickEvent.Custom,Button>();
        for(var msg:messages)
            msg.visitUnbounded((style,text)->{
                if(style.getClickEvent() instanceof ClickEvent.Custom c&&c.id().toString().equals("paper:click_callback")
                    &&c.payload().orElse(null) instanceof net.minecraft.nbt.CompoundTag tag&&tag.keySet().equals(Set.of("id"))){
                    String hover=hoverTitle(style.getHoverEvent());
                    Button prev=out.get(c);
                    String span=(prev==null?"":prev.span)+text;
                    if(span.length()>4096||prev==null&&out.size()>=256)throw new IllegalArgumentException();
                    out.put(c,new Button(span,prev!=null&&hover.isEmpty()?prev.hover:hover));
                }
                return Optional.empty();
            },Style.EMPTY);
        return out;
    }
    static <K> K unique(Map<K,Button> choices,Button wanted){
        K selected=null;
        for(var pair:choices.entrySet())if(pair.getValue().equals(wanted)){
            if(selected!=null)return null;
            selected=pair.getKey();
        }
        return selected;
    }
    static boolean matchesName(Button b,String name){
        String s=MutationReader.clean(b.hover).toLowerCase(Locale.ROOT);
        return java.util.regex.Pattern.compile("(?<![a-z])"+java.util.regex.Pattern.quote(name.toLowerCase(Locale.ROOT))+"(?![a-z])").matcher(s).find();
    }
    static boolean safe(List<Button> buttons,Journal.Quest q){
        if(buttons.size()!=3||q==null||q.progress()>q.goal()||!matchesName(buttons.getFirst(),q.name()))return false;
        if(new HashSet<>(buttons).size()!=3)return false;
        if(!MutationReader.clean(buttons.get(1).span).equalsIgnoreCase("Modify")
            ||!MutationReader.clean(buttons.get(2).span).equalsIgnoreCase("Upgrades"))return false;
        for(Button b:buttons){
            if(b.span.isBlank()&&b.hover.isBlank())return false;
            String action=MutationReader.clean(b.span+" "+b.hover).toLowerCase(Locale.ROOT);
            if(action.matches(".*\\b(?:deselect|unequip|equip|purchase|confirm|buy|reset|mutate|upgrade)\\b.*"))return false;
        }
        return true;
    }
    void clicked(ServerboundCustomClickActionPacket packet){
        if(learnUntil==0)return;
        var c=new ClickEvent.Custom(packet.id(),packet.payload());
        Button b=offered.get(c);
        if(System.currentTimeMillis()>learnUntil||b==null||unique(offered,b)==null||trail.size()>=3){
            System.out.println("[Wayfinder] Enchant control unavailable or ambiguous");clearLesson();return;
        }
        trail.add(b);offered=Map.of();
    }
    void learn(Dialog d,long now){
        if(now>learnUntil){clearLesson();return;}
        if(trail.size()<3){offered=controls(d);System.out.println("[Wayfinder] Enchant path step "+(trail.size()+1)+" • "+offered.size()+" controls");return;}
        var fields=Journal.fields(String.join("\n",DialogText.lines(d)));
        String maxed=Journal.maxedEnchant(fields);
        if(maxed!=null&&matchesName(trail.getFirst(),maxed)){
            routes.remove(maxed);
            status=maxed+" • Max level";
            clearLesson();return;
        }
        var q=Journal.quest(fields,now/1000);
        if(safe(trail,q)){
            routes.put(q.name(),new Route(List.copyOf(trail),q.level(),q.goal()));
            status="Ready • "+q.name();
            System.out.println("[Wayfinder] Learned three quest menu controls • "+q.name());
        }else {status="Could not verify the three menu controls";System.out.println("[Wayfinder] Quest lesson rejected • quest="+(q!=null)+" name="+(q!=null&&matchesName(trail.getFirst(),q.name()))+" distinct="+new HashSet<>(trail).size());}
        clearLesson();
    }
    static boolean valid(Route route,Journal.Quest q){
        return route!=null&&q!=null&&q.level()==route.level&&q.goal()==route.goal&&q.progress()<=q.goal();
    }
    boolean ready(Journal.Quest q){return q!=null&&valid(routes.get(q.name()),q);}
    boolean canCheck(Journal.Quest q){return ready(q)&&!q.confirmed();}
    String pending(Journal j,long now){
        if(!automatic||busy()||now<nextAllowed||j.pendingGoals.isEmpty())return null;
        for(String name:j.pendingGoals){
            var q=j.data.quests.get(name);
            if(canCheck(q)&&q.ready())return name;
        }
        return null;
    }
    String state(Journal.Quest q){
        if(q.confirmed())return "Goal met";
        if(target.equals(q.name()))return "Checking…";
        if(!q.ready())return "";
        return automatic&&ready(q)&&wf.journal.pendingGoals.contains(q.name())?"Queued":"Check Upgrades";
    }
    void start(String name){
        if(busy())return;
        if(!ready(wf.journal.data.quests.get(name))){status="Open /enchants > "+name+" > Modify > Upgrades first";return;}
        if(wf.journal.data.quests.get(name).confirmed()){status="Goal already confirmed";return;}
        wf.journal.pendingGoals.remove(name);
        clearLesson();target=name;step=0;waiting=false;next=null;due=0;
        status=wf.auctions.running?"Waiting for AH":"Queued • "+name;
    }
    void toggle(){
        if(automatic){cancel();return;}
        automatic=true;status="Auto • one check when a local estimate reaches 100%";
    }
    void tick(Minecraft mc){
        long now=System.currentTimeMillis();
        if(learnUntil>0&&now>learnUntil)clearLesson();
        if(waiting&&now>deadline){error("Quest menu timed out");return;}
        if(mc.getConnection()==null||mc.player==null||!mc.player.isAlive()||mc.gui.overlay()!=null)return;
        if(mc.gui.screen()!=null&&!(mc.gui.screen() instanceof Menu))return;
        if(wf.auctions.running||wf.auctions.listening(now))return;
        if(learnUntil==0&&!wf.auctions.manual){
            String name=pending(wf.journal,now);
            if(name!=null)start(name);
        }
        if(!busy()||waiting||now<due)return;
        var current=wf.journal.data.quests.get(target);
        if(!canCheck(current)){stop(current!=null&&current.confirmed()?"Goal met":"Check Upgrades again");return;}
        var conn=mc.getConnection();
        if(step==0){
            var tree=conn.commandSuggestions();
            if(tree==null||tree.parse("enchants",conn.getSuggestionsProvider()).parseResults().getContext().getNodes().isEmpty()){
                error("Enchants command unavailable");return;
            }
            // A short cooldown only spaces out distinct goal events, never polls.
            nextAllowed=now+30000;
            status="Checking • "+target;deadline=now+8000;waiting=sending=true;
            try{conn.sendCommand("enchants");}finally{sending=false;}
        }else{
            if(next==null||now>deadline){error("Quest menu expired");return;}
            var action=next;next=null;
            waiting=true;deadline=now+8000;
            conn.send(new ServerboundCustomClickActionPacket(action.id(),action.payload()));
        }
    }
    boolean accept(Dialog dialog){
        long now=System.currentTimeMillis();
        if(learnUntil!=0){
            try{learn(dialog,now);}catch(RuntimeException e){clearLesson();}
            return false;
        }
        if(!busy()||!waiting)return false;
        int responseStep=step;
        boolean hidden=acceptBackground(dialog,now);
        if(hidden)expectPageSound(responseStep,System.currentTimeMillis());
        return hidden;
    }
    private boolean acceptBackground(Dialog dialog,long now){
        try{
            var route=routes.get(target);
            var current=wf.journal.data.quests.get(target);
            if(now>deadline||!valid(route,current)){stop("Check Upgrades again");return false;}
            if(step==3){
                String raw=String.join("\n",DialogText.lines(dialog));
                var fields=Journal.fields(raw);
                if(target.equals(Journal.maxedEnchant(fields))){
                    wf.journal.forget(target);
                    routes.remove(target);
                    stop(target+" • Max level");return true;
                }
                var q=Journal.quest(fields,now/1000);
                if(!valid(route,q)||!target.equals(q.name())){error("Quest changed • open Upgrades again");return false;}
                if(current.confirmed()){stop("Goal met");return true;}
                wf.journal.observe(raw,now/1000);
                wf.journal.banner="";
                String result=target+" • "+q.count()+(q.confirmed()?" • Goal met":" • "+Book.fmt(q.goal()-q.progress())+" left");
                System.out.println("[Wayfinder] Quest sync • "+result);
                stop(result);return true;
            }
            var choices=controls(dialog);
            next=unique(choices,route.buttons.get(step));
            if(current.confirmed()){boolean ours=next!=null;stop("Goal met");return ours;}
            if(next==null){
                System.out.println("[Wayfinder] Quest menu mismatch at step "+(step+1)+" • "+choices.size()+" controls");
                error("Menu changed • open Upgrades again");return false;
            }
            step++;waiting=false;due=now+750;deadline=now+8000;
            return true;
        }catch(RuntimeException e){error("Unsupported quest menu");return false;}
    }
}
