package wayfinder;

import java.util.*;
import java.util.regex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.*;
import net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket;
import net.minecraft.server.dialog.*;
import net.minecraft.server.dialog.body.PlainMessage;

// Only handle an expected Browse response. Never store a server callback between scans.
final class Auctions {
    static Auctions instance;
    final Wayfinder wf;
    // Page progress and parsed offers are independent. A page with unsupported
    // listing text is a gap, not the end of a 300+ page browse.
    static final class Pass {
        int page,total,count,gaps;
        long started;
        boolean reliable=true;
        final Set<String> found=new HashSet<>();
        int expected(){return page+1;}
        boolean complete(){return page>0&&page==total;}
        boolean accepts(Page p){return p!=null&&p.index==expected()&&!complete()&&(!p.filtered||page==0);}
        void record(Page p,List<Journal.Offer> rows,Journal journal,long second){
            if(!accepts(p)||p.filtered)throw new IllegalArgumentException("Not an expected public page");
            if(page==0)started=second;
            // MineBounds Browse currently shows five offers per full page.
            if(rows.isEmpty()||rows.size()>5||p.index<p.pages&&rows.size()!=5)reliable=false;
            for(var o:rows)found.add(o.signature());
            page=p.index;total=p.pages;count+=rows.size();
            if(rows.isEmpty())gaps++;
            else journal.recordOffers(rows,second);
        }
        boolean compare(Journal journal){
            if(!complete()||!reliable||gaps>0)return false;
            journal.compareBrowse(found,started);
            return true;
        }
        String summary(){return count+" asks"+(gaps==0?"":" • "+gaps+" unread");}
    }
    Pass pass=new Pass();
    int failures;
    int seeking;
    // -1 awaits a fresh Browse, positive values verify the walk back to the checkpoint.
    int resumeNext,reopens;
    boolean paused;
    long drainUntil;
    boolean listening(long now){return running&&waiting||now<drainUntil;}
    void drain(long now){if(waiting)drainUntil=now+5000;}
    String progress(){return (resumeNext!=0?"AH resuming  ":"AH  ")+pass.page+" / "+pass.total+"   •   "+pass.summary();}
    long deadline, due, finished;
    boolean waiting, clearing, running, manual, sending, failed;
    ClickEvent.Custom next;
    String status="Idle";
    Auctions(Wayfinder wf){this.wf=wf;instance=this;}
    // Opt in for the current world only. A saved setting from an older build
    // must not initiate any server commands when Minecraft starts.
    boolean automatic;
    // A refresh reads one server response. Only an explicit full scan can follow
    // navigation controls or reset a search. Capture the mode when the pass starts.
    boolean single=true;
    boolean refresh(){return wf==null||wf.prefs==null||!wf.prefs.on("ahAllPages");}
    void changeMode(){
        cancel();wf.prefs.toggle("ahAllPages");pass=new Pass();failed=false;
    }
    String action(){return running||manual?"Stop":refresh()?"Refresh":"Scan all";}
    String hint(){return refresh()?"Read one /ah response without paging or clearing filters":"Full scans clear your AH search";}
    static boolean snapshot(List<String> fields){
        return Journal.browse(fields)&&!Journal.personal(fields);
    }
    static final int[] DELAYS={600,1800,2500,3000,5000};
    static final int[] INTERVALS={10,15,30,60};
    int option(String key,int[] values){
        return wf==null||wf.prefs==null?0:wf.prefs.num(key,1,values.length)-1;
    }
    int interval(){return INTERVALS[option("ahInterval",INTERVALS)];}
    int delay(){return DELAYS[option("ahPageDelay",DELAYS)];}
    void cycleInterval(){
        wf.prefs.set("ahInterval",(option("ahInterval",INTERVALS)+1)%INTERVALS.length+1);
        if(enabled()&&!manual&&!running&&status.equals("Complete"))due=finished*1000+interval()*60_000L;
    }
    void cycleDelay(){
        wf.prefs.set("ahPageDelay",(option("ahPageDelay",DELAYS)+1)%DELAYS.length+1);
        timingChanged();
    }
    void timingChanged(){
        if(running&&!waiting&&next!=null)due=deadline-9000+delay();
    }
    void cancel(){drain(System.currentTimeMillis());automatic=false;halt("Stopped");}

    boolean enabled(){return automatic;}
    void halt(String reason){
        waiting=running=clearing=manual=paused=false;next=null;seeking=resumeNext=reopens=0;
        status=reason;due=System.currentTimeMillis()+interval()*60_000L;
    }
    void interrupt(){
        if(sending)return;
        drainUntil=0;
        if(running||manual)halt("Paused for manual use");
    }
    void reset(){automatic=false;drainUntil=0;halt("Idle");pass=new Pass();failed=false;failures=0;finished=0;due=System.currentTimeMillis()+15000;}
    void start(){if(running||manual)return;halt("Queued");manual=true;due=drainUntil;failed=false;failures=0;}
    void toggle(){
        if(automatic)cancel();else{automatic=true;start();}
    }
    String label(){
        if(manual)return status.equals("Waiting for /ah")?status:"Queued";
        if(running&&single)return "Refreshing one page in the background";
        if(paused)return "Paused for menu • "+pass.page+"/"+pass.total;
        if(resumeNext!=0)return "Resuming page "+pass.expected()+(resumeNext>0?" • returning via "+resumeNext:"");
        if(seeking>0)return "Returning to page 1  •  "+seeking;
        if(running)return (clearing?"Resetting search":pass.page==0?"Requesting listings":"Background scan "+pass.page+"/"+pass.total)+"  •  "+pass.summary();
        long remaining=Math.max(0,(due-System.currentTimeMillis()+999)/1000);
        if(enabled()){
            String when=remaining==0?"Ready":"Next scan in "+Prefs.format((int)remaining);
            return when+(failed?"   /   Scan paused":finished>0?"   /   "+pass.summary():"");
        }
        if(status.equals("Idle")||status.equals("Stopped"))return refresh()?"Paused   /   One page, no clicks":"Paused   /   Full scans clear your AH search";
        if(finished>0&&status.equals("Complete"))return pass.summary()+"  •  "+(single?"One page":pass.page+" pages")+"  •  "+Journal.age(finished);
        return status;
    }
    void fail(String reason){
        halt(reason);failed=true;
        if(enabled()){
            failures=Math.min(failures+1,4);
            int minutes=10*failures;
            due=System.currentTimeMillis()+minutes*60_000L;
            status="Retry in "+minutes+"m • "+reason;
        }
        System.out.println("[Wayfinder] "+reason);
        if(wf!=null&&wf.journal!=null)wf.journal.notify("AH • "+reason);
    }
    void requestBrowse(net.minecraft.client.multiplayer.ClientPacketListener conn,long now){
        deadline=now+9000;waiting=sending=true;
        try{conn.sendCommand("ah");}finally{sending=false;}
    }
    boolean reopen(){
        next=null;seeking=0;clearing=false;
        if(++reopens>3){fail("Could not resume page "+pass.expected());return false;}
        if(pass.page>0)resumeNext=-1;
        System.out.println("[Wayfinder] AH reopening after pause at "+pass.page+"/"+pass.total);
        return true;
    }
    boolean resume(Page p,List<Control> links){
        if(p.filtered||p.pages<pass.expected()||p.index>pass.expected()||resumeNext>0&&p.index!=resumeNext){
            fail("Could not verify resume at page "+pass.expected());return false;
        }
        if(p.index==pass.expected()){resumeNext=0;return true;}
        // The server may remember the last page, or reset to page one. Only
        // follow verified forward links. Never record the same page twice.
        resumeNext=p.index+1;
        next=navigation(links,"next page",resumeNext);
        if(next==null)fail("Page control unavailable after page "+p.index);
        else scheduleNext(System.currentTimeMillis());
        return false;
    }
    void scheduleNext(long now){
        due=now+delay();deadline=now+9000;
    }
    void tick(Minecraft mc){
        long now=System.currentTimeMillis();
        if(!running&&!manual&&!enabled())return;
        if(waiting){if(now>deadline){drain(now);fail("No response");}return;}
        paused=mc.getConnection()==null||mc.player==null||!mc.player.isAlive()||(mc.gui.screen()!=null&&!(mc.gui.screen() instanceof Menu))||mc.gui.overlay()!=null;
        if(paused)return;
        if(now<due)return;
        var conn=mc.getConnection();
        if(!running){
            var tree=conn.commandSuggestions();
            if(tree==null||tree.parse("ah",conn.getSuggestionsProvider()).parseResults().getContext().getNodes().isEmpty()){
                status="Waiting for /ah";due=now+15000;return;
            }
            pass=new Pass();seeking=0;drainUntil=0;single=refresh();running=true;manual=clearing=failed=false;next=null;
            requestBrowse(conn,now);
        }else if(!single&&next!=null){
            if(now>deadline){
                if(reopen())requestBrowse(conn,now);
                return;
            }
            var action=next;next=null;
            deadline=now+9000;waiting=true;
            conn.send(new ServerboundCustomClickActionPacket(action.id(),action.payload()));
        }
    }
    static final Pattern PAGE=Pattern.compile("(?i)(?:page\\s*)?([0-9]{1,4})\\s*(?:/| of )\\s*([0-9]{1,4})");
    record Page(int index,int pages,boolean filtered){}
    static Page page(List<String> f){
        if(!snapshot(f))return null;
        int sell=0;while(sell<f.size()&&!f.get(sell).equalsIgnoreCase("SELL"))sell++;
        for(int i=sell+1;i<Math.min(f.size(),sell+16);i++){
            var m=PAGE.matcher(f.get(i));
            if(!m.matches())continue;
            int n=Integer.parseInt(m.group(1)),max=Integer.parseInt(m.group(2));
            if(n<1||max<n||max>2000)return null;
            return new Page(n,max,f.subList(sell+1,i).stream().anyMatch(s->s.equalsIgnoreCase("x")||s.equals("×")));
        }
        return null;
    }
    static final Pattern UNSAFE=Pattern.compile("(?i)\\b(buy|bid|purchase|sell|claim|confirm|cancel|remove|relist)\\b");
    static boolean matches(String label,boolean reset,int target){
        return matches(label,reset?"clear search":"next page",target);
    }
    static boolean matches(String label,String control,int target){
        var lines=Journal.fields(label);
        if(lines.isEmpty()||!lines.getFirst().equalsIgnoreCase(control))return false;
        if(lines.stream().anyMatch(line->UNSAFE.matcher(line).find()))return false;
        if(control.equals("clear search"))return true;
        if(!Set.of("next page","previous page","first page").contains(control)||lines.size()<2)return false;
        var m=PAGE.matcher(lines.get(1));
        return m.matches()&&Integer.parseInt(m.group(1))==target&&Integer.parseInt(m.group(2))>=target;
    }
    record Control(String title,ClickEvent.Custom action){}
    static List<Control> controls(Dialog dialog){
        var found=new LinkedHashSet<Control>();
        for(var body:dialog.common().body())if(body instanceof PlainMessage msg)
            msg.contents().visitUnbounded((style,span)->{
                if(found.size()>=256)throw new IllegalArgumentException("Too many auction controls");
                if(style.getClickEvent() instanceof ClickEvent.Custom c&&c.id().toString().equals("paper:click_callback")
                  &&c.payload().orElse(null) instanceof net.minecraft.nbt.CompoundTag tag&&tag.keySet().equals(Set.of("id"))
                  &&style.getHoverEvent() instanceof HoverEvent.ShowText hover)
                    found.add(new Control(hover.value().getString(256),c));
                return Optional.empty();
            },Style.EMPTY);
        return List.copyOf(found);
    }
    static ClickEvent.Custom navigation(List<Control> controls,String control,int target){
        var found=new HashSet<ClickEvent.Custom>();
        for(var link:controls)if(matches(link.title,control,target))found.add(link.action);
        if(found.size()!=1)return null;
        var selected=found.iterator().next();
        // Multiple spans may share an action. Never follow conflicting labels.
        for(var link:controls)if(link.action.equals(selected)&&!matches(link.title,control,target))return null;
        return selected;
    }
    // Some layouts split the current counter over text spans. Only infer the
    // page from explicit, consistent previous/next destination labels.
    static Page infer(List<String> labels){
        Page result=null;
        boolean filter=labels.stream().anyMatch(s->matches(s,true,1));
        for(String label:labels){
            var lines=Journal.fields(label);
            if(lines.size()<2)continue;
            int delta=lines.getFirst().equalsIgnoreCase("next page")?-1:lines.getFirst().equalsIgnoreCase("previous page")?1:0;
            if(delta==0)continue;
            var m=PAGE.matcher(lines.get(1));if(!m.matches())continue;
            int target=Integer.parseInt(m.group(1)),max=Integer.parseInt(m.group(2)),current=target+delta;
            var candidate=new Page(current,max,filter);
            if(target<1||target>max||current<1||current>max||max>2000||result!=null&&!candidate.equals(result))return null;
            result=candidate;
        }
        return result;
    }
    void completed(long now){
        finished=now/1000;halt("Complete");failures=0;
        if(wf.prefs.on("ahSummary")&&!wf.journal.bargain&&wf.journal.dealUntil<now/1000)
            wf.journal.notify("AH • "+pass.summary()+(single?" on one page":" across "+pass.page+" pages"));
    }
    boolean accept(Dialog dialog){
        long received=System.currentTimeMillis();
        if(!listening(received)||!wf.active||wf.journal==null)return false;
        boolean background=false;
        try{
            String raw=String.join("\n",DialogText.lines(dialog));
            var f=Journal.fields(raw);
            if(!snapshot(f))return false;
            // Only a recognized Browse reply to a request we issued belongs to us.
            // A parse error must not let that reply take over the player's screen.
            background=true;
            if(!running||!waiting){drainUntil=0;return true;}
            if(received>deadline){fail("Late auction reply");return true;}
            waiting=false;
            if(single){
                long time=System.currentTimeMillis();
                var offers=Journal.offers(f,time/1000);
                Resale.dialog(wf,dialog,raw,time/1000);
                pass.record(new Page(1,1,false),offers,wf.journal,time/1000);
                wf.journal.banner="";
                completed(time);
                System.out.println("[Wayfinder] AH background refresh • "+pass.summary()+" • no page actions");
                return true;
            }
            long now=System.currentTimeMillis();
            var links=controls(dialog);
            Page p=page(f);
            if(p==null)p=infer(links.stream().map(Control::title).toList());
            if(p==null){fail("Could not verify the auction page");return true;}
            if(resumeNext!=0&&!resume(p,links))return true;
            if(p.filtered){
                if(clearing||pass.page!=0){fail("Check /ah search");return true;}
                clearing=true;
                next=navigation(links,"clear search",1);
            }else if(pass.page==0&&p.index>1){
                if(seeking!=0&&p.index>=seeking){fail("Could not return to page 1");return true;}
                seeking=p.index;
                next=navigation(links,"first page",1);
                if(next==null)next=navigation(links,"previous page",p.index-1);
            }else{
                if(!pass.accepts(p)){fail("Expected page "+pass.expected()+", received "+p.index);return true;}
                clearing=false;seeking=0;
                Resale.dialog(wf,dialog,raw,now/1000);
                var offers=Journal.offers(f,now/1000);
                long sellers=f.stream().filter(v->Journal.SELLER.matcher(v).matches()).count();
                if(sellers!=offers.size())pass.reliable=false;
                pass.record(p,offers,wf.journal,now/1000);
                reopens=0;
                if(pass.page<=3||pass.page%25==0||pass.complete()||offers.isEmpty())
                    System.out.println("[Wayfinder] AH "+pass.page+"/"+pass.total+" • "+pass.summary());
                wf.journal.banner="";
                if(pass.complete()){
                    System.out.println("[Wayfinder] AH comparison "+(pass.compare(wf.journal)?"complete":"skipped due to partial data"));
                    completed(now);
                    return true;
                }
                next=navigation(links,"next page",pass.expected());
            }
            if(next==null){fail("Page control unavailable after page "+p.index);return true;}
            scheduleNext(now);return true;
        }catch(RuntimeException e){
            if(background)fail("Page format changed");
            return background;
        }
    }
}
