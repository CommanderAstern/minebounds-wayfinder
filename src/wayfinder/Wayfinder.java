package wayfinder;
import static wayfinder.Theme.palette;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.*;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import java.nio.file.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import wayfinder.Atlas.*;
import net.fabricmc.fabric.api.event.player.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.BlockHitResult;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import wayfinder.Walk.*;
import net.minecraft.client.KeyMapping;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.world.level.chunk.status.ChunkStatus;
public final class Wayfinder implements ClientModInitializer {
    private final Executor client;
    public Wayfinder(){this(command->Minecraft.getInstance().execute(command));}
    Wayfinder(Executor client){this.client=client;}

    private void registerPins(){
        UseEntityCallback.EVENT.register((player,level,hand,target,hit)->{
            onPlushieUse(player,level,hand,target,hit);
            return InteractionResult.PASS;
        });
        UseBlockCallback.EVENT.register((player,level,hand,hit)->{
            onPlushieUse(player,level,hand,null,hit);
            return InteractionResult.PASS;
        });
        UseItemCallback.EVENT.register((player,level,hand)->{
            HitResult hit=Minecraft.getInstance().hitResult;
            if(hit!=null&&hit.getType()==HitResult.Type.MISS)onPlushieUse(player,level,hand,null,hit);
            return InteractionResult.PASS;
        });
    }
    private void onPlushieUse(net.minecraft.world.entity.player.Player player,net.minecraft.world.level.Level level,
                              InteractionHand hand,Entity entity,HitResult hit){
        var mc=Minecraft.getInstance();
        if(mc.level!=level||mc.player!=player||hand!=InteractionHand.MAIN_HAND||!prefs.on("click")||
           !active||mc.gui.screen()!=null||player.isSpectator()||(lastHide!=0&&System.nanoTime()-lastHide<400_000_000L))return;
        if(!prefs.on("markers")||(!prefs.on("nearby")&&dest==null&&arrivedSkull==null))return;
        var eye=player.getEyePosition();
        double reach=Math.min(6,player.blockInteractionRange());
        if(Math.hypot(eye.x-21.5,eye.z-320.5)>327)return;
        var direction=player.getViewVector(1).normalize();
        if(hit!=null&&hit.getType()!=HitResult.Type.MISS)reach=Math.min(reach,eye.distanceTo(hit.getLocation())+.015);
        // A different entity (e.g. a player or NPC) intercepts the click.
        if(entity!=null&&!(entity instanceof Interaction||entity instanceof Display.ItemDisplay||
           entity instanceof net.minecraft.world.entity.decoration.ArmorStand||entity instanceof net.minecraft.world.entity.decoration.ItemFrame))return;
        Place chosen=null;
        double first=Double.POSITIVE_INFINITY;
        for(var place:skulls){
            if(hidden(place)||found(place)||(!prefs.on("nearby")&&dest!=place&&arrivedSkull!=place))continue;
            var pos=place.p();
            var pin=new Plushies.Pin((int)Math.floor(pos.x()),(int)pos.y(),(int)Math.floor(pos.z()));
            if(eye.distanceToSqr(pos.x(),pos.y()+.5,pos.z())>42)continue;
            if(entity!=null&&!entity.blockPosition().equals(new BlockPos(pin.x(),pin.y(),pin.z())))continue;
            double distance=entity!=null?0:Plushies.alongRay(eye,direction,reach,pin);
            if(hit instanceof BlockHitResult block&&hit.getType()==HitResult.Type.BLOCK&&
               block.getBlockPos().equals(new BlockPos(pin.x(),pin.y(),pin.z())))distance=0;
            if(distance<first&&plushies.loadedAt(mc,pin)){
                first=distance;chosen=place;
            }
        }
        if(chosen!=null){
            lastHide=System.nanoTime();
            boolean follow=(chosen==dest||chosen==arrivedSkull)&&prefs.on("advance");
            if(chosen==arrivedSkull)arrivedSkull=null;
            mark(chosen);
            tell(chosen.name()+" hidden locally. Restore in Map > Collectibles.");
            if(follow)nearest();
        }
    }
    // After a failed short approach, only use a genuine detour on the same
    // surface. A straight estimate or a roof over a tunnel cannot help here.
    static boolean usefulDetour(List<Point> route,Point start,Point goal){
        if(route.isEmpty()||Math.abs(route.getFirst().y()-start.y())>6||Math.abs(route.getLast().y()-goal.y())>6)return false;
        for(var point:route)if(start.dist(point)>Walk.DIRECT)return true;
        return false;
    }
    private void plan(Point p){
        if(task!=null)task.cancel(true);
        int id=++generation;Point goal=dest.p();planned=age;global=List.of();cursor=0;detour=false;
        boolean fallback=p.dist(goal)<=Walk.DIRECT;
        task=worker.submit(()->{
            Ground g=survey.ground();if(id!=generation)return;
            if(g==null){client.execute(()->{if(id==generation)status="Local only";});return;}
            var route=g.route(p,goal);boolean rough=g.approximate;
            if(fallback&&!usefulDetour(route,p,goal))return;
            if(id==generation&&!Thread.currentThread().isInterrupted())client.execute(()->{
                if(id==generation){
                    global=route;cursor=0;detour=fallback;
                    // A surface estimate guides the next handoff. An in-flight
                    // search may already have found a usable local passage.
                    if(!route.isEmpty()&&search==null)localAge=-200;
                    roughRoute=rough;
                    status=route.isEmpty()?"Local only":rough?"Approx.":"Surface";
                    if(route.isEmpty()&&p.dist(goal)>120&&!advised){
                        advised=true;tell("No continuous surface route. Follow the bearing to find an entrance.");
                    }
                }
            });
        });
    }
    private double alignSurface(Point p){
        double near=Double.POSITIVE_INFINITY;
        int limit=Math.min(global.size(),cursor+34);
        for(int i=cursor;i<limit;i++){
            double d=p.dist(global.get(i));
            if(d<near){near=d;cursor=i;}
        }
        return near;
    }
    private Point aim(Point p){
        var goal=dest.p();
        double near=alignSurface(p);
        // A nearby pin can still be across a wall whose gate is outside
        // the local search radius. Keep the atlas until a final leg succeeds.
        if(p.dist(goal)>Walk.DIRECT&&!global.isEmpty()&&near>13&&age-planned>70){origin=p;plan(p);}
        Point next=Walk.waypoint(p,goal,global,cursor,detour);
        if(next.equals(goal))status="Local";
        else if(!global.isEmpty())status=roughRoute?"Approx.":"Surface";
        return next;
    }
    Cell cell(int x,int y,int z){
        var chunk=world.getChunkSource().getChunk(x>>4,z>>4,ChunkStatus.FULL,false);
        if(chunk==null)return Cell.BLOCKED;
        if(world.isOutsideBuildHeight(y))return Cell.AIR;
        BlockPos pos=new BlockPos(x,y,z);
        return classify(chunk.getBlockState(pos),world,pos);
    }
    static Cell classify(net.minecraft.world.level.block.state.BlockState s,net.minecraft.world.level.BlockGetter world,BlockPos pos){
        var b=s.getBlock();
        if(b==Blocks.LADDER)return Cell.LADDER;
        if((b==Blocks.WATER||b==Blocks.SEAGRASS)&&s.getFluidState().isSource())return Cell.WATER;
        if(!s.getFluidState().isEmpty()||b==Blocks.CACTUS||b==Blocks.FIRE||b==Blocks.SOUL_FIRE||
           b==Blocks.POWDER_SNOW||b==Blocks.WITHER_ROSE||b==Blocks.SWEET_BERRY_BUSH||b==Blocks.MAGMA_BLOCK||
           b==Blocks.CAMPFIRE||b==Blocks.SOUL_CAMPFIRE||b==Blocks.POINTED_DRIPSTONE||b==Blocks.COBWEB)return Cell.BLOCKED;
        var shape=s.getCollisionShape(world,pos);
        if(shape.isEmpty())return Cell.AIR;
        double height=shape.max(Direction.Axis.Y);
        if(height>1.001||shape.min(Direction.Axis.X)>.2||shape.max(Direction.Axis.X)<.8||
           shape.min(Direction.Axis.Z)>.2||shape.max(Direction.Axis.Z)<.8)return Cell.BLOCKED;
        if(height>=.85)return Cell.FLOOR;
        if(Math.abs(height-.5)<.01)return Cell.HALF;
        if(height<=.125)return Cell.COVER;
        return Cell.BLOCKED;
    }
    final Atlas atlas=new Atlas();
    final Routes routes=new Routes(atlas);
    final PackArt art=new PackArt();
    final MapIndex index=new MapIndex(atlas,routes);
    Routes.Trip queued;
    Future<?> previewTask;
    int previewId;
    void cancelPreview(){
        ++previewId;
        if(previewTask!=null)previewTask.cancel(true);
        previewTask=null;
    }
    void preview(Point from,Place to,java.util.function.Consumer<Routes.Preview> show){
        cancelPreview();int request=previewId;
        previewTask=worker.submit(()->{
            var result=routes.preview(from,to,survey.ground());
            if(!Thread.currentThread().isInterrupted())Minecraft.getInstance().execute(()->{
                if(request==previewId)show.accept(result);
            });
        });
    }
    void begin(Routes.Trip trip){
        if(trip==null||!active||hidden(trip.to()))return;
        if(trip.needsStart(here(Minecraft.getInstance()))){
            start(trip.from());queued=trip;
            tell("First "+Routes.shortName(dest)+", then "+trip.to().name()+". Use /wf skip to go directly.");
        }else launch(trip);
    }
    void launch(Routes.Trip trip){
        if(trip==null)return;
        start(trip.to());
        if(Routes.mob(trip.to()))tell(trip.to().name()+" • "+trip.to().role()+" • "+trip.to().type()+" • mapped spawn area");
    }
    final List<Place> skulls=atlas.all.values().stream().filter(p->p.layer().equals("skull")).toList();
    boolean advised;
    // Keep click-to-collect and Auto next available after the trail disappears.
    Place arrivedSkull;
    final Marker marker=new Marker();
    final EchoMine echo=new EchoMine();
    final Plushies plushies=new Plushies();
    final ExecutorService worker=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"Wayfinder map");t.setDaemon(true);return t;});
    Prefs prefs;
    final MiningStats stats=new MiningStats();
    HudLayout layout;
    final Auctions auctions=new Auctions(this);
    final MutationReader mutations=new MutationReader();
    final QuestSync sync=new QuestSync(this);
    public static void menuClick(net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket action){
        var a=Auctions.instance;
        if(a!=null&&a.wf.active&&Minecraft.getInstance().isSameThread())a.wf.sync.clicked(action);
    }
    public static boolean quietQuestSound(net.minecraft.network.protocol.game.ClientboundSoundPacket packet){
        // Packet handlers also run on the network thread before Minecraft schedules playback.
        if(!Minecraft.getInstance().isSameThread())return false;
        var a=Auctions.instance;
        return a!=null&&a.wf.active&&a.wf.sync.consumePageSound(packet.getSound().value().location(),System.currentTimeMillis());
    }
    public static boolean scanResponse(net.minecraft.server.dialog.Dialog d){
        var a=Auctions.instance;
        if(a==null||!a.wf.active||a.wf.journal==null)return false;
        if(a.listening(System.currentTimeMillis())&&a.accept(d))return true;
        return a.wf.sync.accept(d);
    }
    Journal journal;
    Object lastScreen;
    void sampleMenu(Minecraft mc){
        var screen=mc.gui.screen();
        if(lastScreen==screen)return;
        lastScreen=screen;journal.banner="";
        if(screen instanceof net.minecraft.client.gui.screens.dialog.DialogScreen<?> d){
            try{
                var dialog=DialogText.value(d);
                var raw=String.join("\n",DialogText.lines(dialog));
                long now=System.currentTimeMillis()/1000;
                var fields=Journal.fields(raw);
                journal.observe(fields,now,Resale.dialog(this,dialog,Journal.browse(fields),now));
                mutations.dialog(d,journal);
            }catch(ReflectiveOperationException|RuntimeException ex){prefs.issue="Could not read this server menu";}
        }
    }
    // The MineBounds pack maps U+A8EB to ranks/member.png. Only consider
    // the badge before the player head and sender, never the message body.
    static final java.util.regex.Pattern MEMBER=java.util.regex.Pattern.compile(
        "(?i)^[^:\\r\\n\\[\\]]{0,64}(?:\\ua8eb|\\[member\\]|\\bmember)\\s+(?:\\[[^\\]\\r\\n]{1,40} head\\]\\s*)?[^:\\r\\n]{1,60}:");
    static boolean memberChat(String text){return MEMBER.matcher(text.replaceAll("§.","")).find();}
    boolean muted(net.minecraft.network.chat.Component message){
        return active&&prefs.on("rankaOnly")&&memberChat(message.getString(180));
    }
    private final List<UpgradeLayout.Labels> upgradeLabels=new ArrayList<>();
    void journalHud(GuiGraphicsExtractor g,Minecraft mc){
        boolean visible=prefs.on("mutationHud");
        boolean demo=journal.demoUntil>second;
        String message=demo?journal.demo:journal.toast;
        boolean toast=demo||journal.until>=second&&(message.startsWith("AH")||visible);
        int count=visible?journal.hudCount():0;
        if(count==0&&!toast)return;
        var box=UpgradeLayout.create(g.guiWidth(),g.guiHeight(),count,prefs.num("questOffset",3,4),second);
        int len=toast?Math.min(g.guiWidth()-16,mc.font.width(message)+12):0;
        layout.position(g.guiWidth(),g.guiHeight(),box,count,len);
        int a=layout.quests.x,b=layout.quests.y,width=box.width(),i=0;
        for(var q:journal.data.quests.values()){
            if(!q.showBar())continue;
            int slot=i++-box.first();
            if(slot<0)continue;
            if(slot>=box.rows())break;
            int color=q.confirmed()?palette.gold:palette.accent;
            Obsidian.hud(g,a,b,width,32,layout.back(palette.color(0xe50d1924,palette.bg)),color);
            int l=a+6;
            var icon=UpgradeLayout.icons.get(q.name());
            if(icon!=null&&width>=163){Menu.sprite(g,icon,l,b+5,16);l+=21;}
            if(slot==upgradeLabels.size())upgradeLabels.add(new UpgradeLayout.Labels());
            var labels=upgradeLabels.get(slot);
            labels.update(q,sync.state(q),a+width-l,second,mc.font.getSplitter());
            g.text(mc.font,labels.title,l,b+4,palette.text);
            g.text(mc.font,labels.levels,a+width-6-labels.levelWidth,b+4,palette.muted);
            g.text(mc.font,labels.progress,l,b+15,color);
            g.fill(a+6,b+26,a+width-6,b+28,palette.raised);
            g.fill(a+6,b+26,a+6+(int)((width-12)*((double)q.total()/q.goal())),b+28,color);
            b+=36;
        }
        if(count>box.rows()){
            g.fill(a,b,a+width,b+13,layout.back(palette.bg));
            g.text(mc.font,(box.first()+1)+"-"+Math.min(count,box.first()+box.rows())+" / "+count+" upgrades",a+6,b+2,palette.muted);
            b+=15;
        }
        if(toast){
            a=layout.alerts.x;b=layout.alerts.y;
            g.fill(a,b,a+len,b+17,layout.back(palette.color(0xf016473f,palette.selected)));g.text(mc.font,mc.font.plainSubstrByWidth(message,len-10),a+5,b+4,palette.accent);
        }
    }
    Survey survey;
    ClientLevel world;
    Place dest;
    List<Point> global=List.of();
    List<Pos> path=List.of();
    private final Walk.LiveCells liveCells=new Walk.LiveCells();
    final List<Point> localLine=new ArrayList<>();
    final TimerStrip timerStrip=new TimerStrip();
    List<Prefs.Reading> clocks=List.of();
    String status="",notice="";
    int age,planned,cursor,localAge,pending=-1;
    volatile int generation;
    boolean roughRoute,active,held;
    long lastHide,second,until;
    Point origin;
    Walk search;
    boolean localComplete;
    private boolean detour;
    String cue="";
    KeyMapping key;
    CodexView codex;
    private Crafting crafts;
    // The inventory, crafting HUD and map share one lazy load. Only decode
    // bundled data on the worker. Preferences stay on the client thread.
    private CompletableFuture<Codex> mapBook;
    boolean codexFailed(){return mapBook!=null&&mapBook.isCompletedExceptionally();}
    private Codex bookIfReady(){
        if(crafts!=null)return crafts.book;
        if(mapBook==null){
            if(worker.isShutdown())return null;
            mapBook=CompletableFuture.supplyAsync(Codex::new,worker);
        }
        if(!mapBook.isDone()||codexFailed())return null;
        return mapBook.getNow(null);
    }
    Codex.Entry portrait(String name){
        var book=bookIfReady();
        return book==null?null:book.portraits.get(name);
    }
    boolean mobArt(GuiGraphicsExtractor g,Place p,int x,int y,int size){
        if(!Routes.mob(p)&&!p.layer().equals("boss"))return false;
        if(PackArt.render(g,art.mobHead(p.name()),x,y,size))return true;
        var entry=portrait(p.name());
        if(entry==null)return false;
        CodexView.sheetIcon(g,entry,x,y,size);
        return true;
    }
    Crafting crafting(){
        if(crafts==null){
            var book=bookIfReady();
            if(book==null)return null;
            crafts=new Crafting(book,prefs);
            mapBook=null;
        }
        return crafts;
    }
    void drawCrafting(GuiGraphicsExtractor g,boolean preview){
        var ready=crafting();
        if(ready!=null)ready.draw(g,this,preview);
    }
    Future<?> task;
    static Point here(Minecraft mc){var p=mc.player;return new Point(p.getX(),p.getY(),p.getZ());}
    static void tell(String s){
        var mc=Minecraft.getInstance();
        if(mc.player!=null)mc.player.sendSystemMessage(Component.literal("§bWayfinder §8/ §f"+s));
    }
    boolean found(Place p){return MapIndex.found(prefs,p);}
    boolean hidden(Place p){return !MapIndex.visible(prefs,p);}
    void checkTarget(){
        if(dest!=null&&hidden(dest)||queued!=null&&hidden(queued.to()))stop();
    }
    void mark(Place p){MapIndex.check(prefs,p);checkTarget();}
    void eye(Place p){MapIndex.eye(prefs,p);checkTarget();}
    void stop(){
        queued=null;advised=false;roughRoute=false;arrivedSkull=null;generation++;if(task!=null)task.cancel(true);
        localComplete=false;detour=false;cue="";task=null;global=List.of();path=List.of();localLine.clear();dest=null;search=null;cursor=0;status="";
    }
    void start(Place p){
        if(!active||p==null){tell("Join MineBounds to navigate.");return;}
        if(hidden(p)){tell(p.name()+" is hidden. Use the eye in Map > Collectibles.");return;}
        stop();dest=p;origin=here(Minecraft.getInstance());localAge=-200;
        boolean nearby=origin.dist(p.p())<=Walk.DIRECT;
        status=nearby?"Local":"Planning";
        if(!nearby)plan(origin);
        if(Deadlands.pit(p))tell("Deadlands • PvP active • Prestige 5 • Check the pit screen for current blocks. "+Deadlands.rotation(System.currentTimeMillis()/1000));
        tell(p.label()+"  "+p.p().coords()+(p.type().equals("Unverified")?"  •  Unverified lead":""));
    }
    void nearest(){
        var pos=here(Minecraft.getInstance());
        skulls.stream().filter(p->!hidden(p)&&!found(p)).min(Comparator.comparingDouble(p->pos.dist(p.p())))
            .ifPresentOrElse(this::start,()->tell("No visible uncollected skulls. Check Map > Collectibles."));
    }
    int command(String kind,String q){
        if(!active){tell("Join MineBounds first.");return 0;}
        switch(kind){
            case "menu" -> pending=0;
            case "codex" -> {
                if(!Codex.enabled(prefs)){tell("Enable Codex under Settings > Codex first.");return 0;}
                pending=10;
            }
            case "alerts" -> pending=4;
            case "calc" -> pending=7;
            case "track" -> pending=8;
            case "stats" -> pending=11;
            case "ah" -> pending=9;
            case "routes" -> pending=0;
            case "route" -> {
                var trip=routes.parse(q,here(Minecraft.getInstance()));
                if(trip==null)tell("Use /wf route A to B or /wf route A to mob Crystal Elk. Browse options in /wf routes.");
                else begin(trip);
            }
            case "mob" -> {
                var to=routes.resolveMob(q,here(Minecraft.getInstance()));
                if(to==null)tell("Choose a specific mob in Map > Places.");
                else begin(new Routes.Trip(null,to));
            }
            case "skip" -> {if(queued==null)tell("No starting mine pending.");else launch(queued);}
            case "stop" -> {stop();tell("Route cleared.");}
            case "next" -> nearest();

            case "skull" -> {
                var p=atlas.all.get(q.strip().toUpperCase(Locale.ROOT));
                if(p==null||!p.layer().equals(kind))tell("Unknown pin. Try /wf skull W25.");
                else start(p);
            }
            default -> {
                var results=atlas.lookup(kind,q,here(Minecraft.getInstance()));
                if(results.isEmpty())tell("No match. Open /wf to search the map.");
                else start(results.getFirst());
            }
        }
        return 1;
    }
    @Override public void onInitializeClient(){
        prefs=new Prefs(FabricLoader.getInstance().getConfigDir().resolve("wayfinder"));
        Theme.load(prefs);
        stats.loadWindow(prefs);
        layout=new HudLayout(this);
        net.fabricmc.fabric.api.event.client.player.ClientPlayerBlockBreakEvents.AFTER.register((level,player,pos,state)->{
            if(active&&world==level&&journal!=null&&player==Minecraft.getInstance().player&&(player.getMainHandItem().is(net.minecraft.tags.ItemTags.PICKAXES)||state.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_PICKAXE))){
                journal.mined();
                if(prefs.on("statsEnabled"))stats.mined=stats.balMined=true;
            }
        });
        net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.ALLOW_GAME.register((message,overlay)->overlay||!muted(message));
        net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.ALLOW_CHAT.register((message,signed,sender,params,time)->!muted(message));
        net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.GAME.register((message,overlay)->{
            if(!overlay&&active){
                echo.message(message.getString(513),EchoMine.now());
                if(prefs.on("statsEnabled")&&Minecraft.getInstance().player!=null)
                    stats.message(message.getString(1025),MiningStats.now(),Minecraft.getInstance().player.getGameProfile().name());
            }
            if(overlay&&active&&journal!=null&&!journal.data.quests.isEmpty())
                journal.live(message.getString(513),System.currentTimeMillis()/1000);
        });
        survey=new Survey(prefs.folder,worker);
        key=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.mb_wayfinder.open",com.mojang.blaze3d.platform.InputConstants.KEY_M,KeyMapping.Category.MISC));
        ClientCommandRegistrationCallback.EVENT.register((dispatcher,ctx)->{
            var root=literal("wf").executes(c->command("menu",""));
            for(String k:List.of("stop","codex","alerts","next","routes","skip","calc","track","ah","stats"))root.then(literal(k).executes(c->command(k,"")));
            for(String k:List.of("route","skull","mine","find","block","mob","flight"))
                root.then(literal(k).then(argument("name",StringArgumentType.greedyString()).executes(c->command(k,StringArgumentType.getString(c,"name")))));
            dispatcher.register(root);
        });
        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((mc,screen,width,height)->{
            if(active&&Codex.enabled(prefs)&&(screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen||screen instanceof CodexView.Library)){
                if(codex==null)codex=new CodexView(this);
                codex.attach(screen);
            }
            if(screen instanceof net.minecraft.client.gui.screens.dialog.DialogScreen<?>)
                net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.afterExtract(screen).register((s,g)->{
                    if(!active||journal==null||lastScreen!=s||journal.banner.isEmpty())return;
                    if(!prefs.on("mutationHud")&&!journal.banner.startsWith("AH"))return;
                    int w=g.guiWidth(),h=g.guiHeight();
                    String msg=mc.font.plainSubstrByWidth(journal.banner,w-30);
                    int half=mc.font.width(msg)/2+8;
                    g.fill(w/2-half,h-24,w/2+half,h-6,layout.back(palette.bg));
                    g.fill(w/2-half,h-8,w/2+half,h-6,journal.bargain?palette.gold:palette.accent);
                    g.centeredText(mc.font,msg,w/2,h-19,journal.bargain?palette.gold:palette.accent);
                });
        });
        net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents.COMMAND.register(cmd->{
            if(!active)return;
            if(cmd.matches("(?i)/?(ah|auction|auctionhouse|enchants)( .*)?"))auctions.interrupt();
            sync.command(cmd);
        });
        registerPins();
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT,Identifier.fromNamespaceAndPath("mb_wayfinder","navigation"),this::render);
        ClientLifecycleEvents.CLIENT_STOPPING.register(mc->{
            cancelPreview();stop();worker.execute(survey::flush);if(journal!=null)journal.flush(worker);worker.shutdown();
            try{worker.awaitTermination(1200,TimeUnit.MILLISECONDS);}catch(InterruptedException e){Thread.currentThread().interrupt();}
        });
    }
    void refresh(long now){
        clocks=prefs.clocks(now);
        if(!prefs.on("warnings"))until=0;
        else if(now!=second)for(var r:clocks){
            int lead=60*prefs.num("minutes",5,30);
            boolean open=r.open()&&r.seconds()==(r.mine().duration()==0?60:r.mine().duration());
            if(open||(!r.open()&&r.seconds()<=lead&&r.seconds()+Math.max(1,now-second)>lead)){
                notice=r.mine().name()+(open?" • starting now":" • "+r.text());
                until=now+8;break;
            }
        }
        second=now;
    }
    private void tick(Minecraft mc){
        boolean open=false;while(key.consumeClick())open=true;
        if(world!=mc.level){
            auctions.reset();sync.reset();echo.reset();stats.clear();
            mutations.clear();art.clear();upgradeLabels.clear();
            if(crafts!=null)crafts.clearCounts();
            if(journal!=null&&!worker.isShutdown())journal.flush(worker);
            journal=null;
            lastScreen=null;
            cancelPreview();stop();world=mc.level;active=false;pending=-1;until=0;second=0;held=false;
            if(!worker.isShutdown())worker.execute(survey::flush);
            survey.seen.clear();
        }
        if(survey.detail.ready!=null||!survey.detail.cache.isEmpty())survey.detail.trim(System.nanoTime());
        if(world==null||mc.player==null||worker.isShutdown())return;
        if(!active){
            if(mc.hasSingleplayerServer())return;
            var server=mc.getCurrentServer();
            if(server==null||server.ip==null)return;
            String host=server.ip.split(":",2)[0].toLowerCase(Locale.ROOT).replaceFirst("\\.$","");
            if(!host.equals("minebounds.com")&&!host.endsWith(".minebounds.com"))return;
            active=true;worker.execute(()->Relief.view(true));worker.execute(survey::ground);
        }
        age++;
        if(journal==null)journal=new Journal(prefs.folder.resolve("journal-"+mc.player.getUUID()+".json"));
        journal.resaleAlerts=prefs.on("resaleAlerts");
        journal.vendorMargin=prefs.vendorMargin();
        journal.vendorProfit=prefs.vendorProfit();
        if(age%60==1||lastScreen!=mc.gui.screen()&&mc.gui.screen()!=null)Resale.sample(this,mc);
        if(age%10==1&&prefs.on("statsEnabled"))stats.tick(this,mc);
        sampleMenu(mc);
        if(age%6==0)try{mutations.sample(mc,journal);}
        catch(RuntimeException ex){prefs.issue="Unsupported mutation menu";}
        sync.tick(mc);
        if(!sync.busy()||auctions.running)auctions.tick(mc);
        if(age%60==0)journal.flush(worker);
        long now=System.currentTimeMillis()/1000;
        if(now!=second){if(second==0)second=now-1;refresh(now);}
        if(open)pending=0;
        if(pending>=0&&mc.gui.screen()==null){mc.gui.setScreen(pending==10?new CodexView.Library():new Menu(this,pending));pending=-1;}
        boolean use=mc.options.keyUse.isDown();
        if(use&&!held&&mc.gui.screen()==null&&mc.hitResult!=null&&mc.hitResult.getType()==HitResult.Type.MISS)
            onPlushieUse(mc.player,world,InteractionHand.MAIN_HAND,null,mc.hitResult);
        held=use;
        var pos=mc.player.blockPosition();
        if(age%20==0&&prefs.num("echoMode",1,3)!=3)echo.sample(world,here(mc),EchoMine.now());
        if(age%3==0&&prefs.on("learn"))survey.sample(world,pos.getX()>>4,pos.getZ()>>4);
        if(arrivedSkull!=null&&(hidden(arrivedSkull)||Routes.distance(here(mc),arrivedSkull.p())>6))arrivedSkull=null;
        if(dest==null)return;
        Point p=here(mc);
        if(queued!=null&&Routes.reached(p,queued.from())){
            var trip=queued;launch(trip);return;
        }
        if(Routes.arrived(p,dest)){
            var target=dest;
            stop();
            if(MapIndex.skull(target))arrivedSkull=target;
            return;
        }
        guide(p,this::cell,mc.player.onGround()||mc.player.onClimbable()||mc.player.isInWater());
    }
    // The same tick logic runs against loaded blocks and offline test worlds.
    void guide(Point p,World worldBlocks,boolean supported){
        World blocks=liveCells.begin(worldBlocks);
        Pos at=Walk.standing(blocks,p);
        boolean steady=supported||Walk.ladder(blocks,at);
        if(steady&&!path.isEmpty()){
            boolean atEnd=at.equals(path.getLast());
            var aligned=Walk.follow(blocks,path,at);
            path=localComplete?Walk.maintain(blocks,aligned,12):Walk.checkedPrefix(blocks,aligned,12);
            if(path.isEmpty()||!path.getLast().equals(aligned.getLast())){
                localComplete=false;
                if(search==null||!atEnd)localAge=-200;
                // A changed edge invalidates cached cells. Reaching the end
                // of a temporary prefix can still leave useful work in flight.
                if(!atEnd)search=null;
            }
        }
        // A solved detour may temporarily take us farther from the pin than
        // the surface handoff radius. Stay on it until blocked or off course.
        if(search!=null&&steady&&path.isEmpty()&&Routes.distance(search.start.center(),p)>16){
            search=null;localAge=-200;
        }
        // Keep a usable leg stable. Start the next one before this one runs
        // out, or right away if the live checks cut it short.
        if(!localComplete&&steady&&search==null&&age-localAge>=12&&(path.size()<=13||localAge<0)){
            if(global.isEmpty()&&p.dist(dest.p())>Walk.DIRECT&&age-planned>100&&p.dist(origin)>15){origin=p;plan(p);}
            Point to=aim(p);
            search=Walk.leg(p,to,dest.p(),blocks);localAge=age;
        }
        if(search!=null&&steady){
            long deadline=System.nanoTime()+1_000_000;
            for(int k=0;k<20;k++){
                if(search.advance(blocks,8)){
                    var result=search.path();
                    var aligned=Walk.follow(blocks,result,at);
                    var fresh=Walk.checkedPrefix(blocks,aligned,12);
                    boolean stale=fresh!=aligned||fresh.isEmpty()&&result.size()>1&&!result.getLast().equals(at);
                    boolean solved=!stale&&search.reached&&!search.intermediate;
                    // Rejoin at the player's current position, not where this search
                    // started. A failed shortcut must not replace a usable approach.
                    boolean blocked=!search.intermediate&&!search.reached;
                    boolean retry=blocked&&!detour&&!global.isEmpty()
                        &&alignSurface(p)<=13&&!Walk.waypoint(p,dest.p(),global,cursor,true).equals(dest.p());
                    if(retry)detour=true;
                    // Near starts skip the atlas. Try it once if local search
                    // runs out of reach. Keep the task even on an empty result
                    // so a blocked pin cannot queue another search every tick.
                    if(blocked&&!stale&&global.isEmpty()&&task==null&&survey!=null&&p.dist(dest.p())<=Walk.DIRECT)plan(p);
                    if(!fresh.isEmpty()&&(path.size()<2||solved||!retry&&
                            Routes.distance(fresh.getLast().center(),search.target)<Routes.distance(path.getLast().center(),search.target))){
                        path=fresh;localComplete=solved;
                    }
                    if(solved&&!fresh.isEmpty()){
                        global=List.of();cursor=0;detour=false;
                        if(task!=null){generation++;task.cancel(true);task=null;}
                    }
                    search=null;localAge=stale||retry?-200:age;
                    break;
                }
                if(System.nanoTime()>=deadline)break;
            }
        }
        if(search!=null&&steady&&path.size()<7&&(age==localAge||age%4==0)){
            var preview=search.path();
            // Give moving players a first segment while A* explores a detour.
            if(preview.size()>2&&(search.intermediate||!search.layered||Math.abs(preview.getLast().y()-search.start.y())>=3)){
                var prefix=Walk.checkedPrefix(blocks,Walk.follow(blocks,preview,at),12);
                if(prefix.size()>path.size())path=prefix;
            }
        }
        cue=Walk.instruction(blocks,path);
        if(cue.isEmpty()){
            if(localComplete)cue="Follow the trail";
            else if(path.size()<2&&!global.isEmpty())cue="Surface estimate • checking steps";
            else if(path.size()<2)cue=search==null?"No clear path • bearing only":"Finding a passage…";
            else if(global.isEmpty())cue="Partial trail • checking ahead";
        }
        // The HUD and map read this list on the client thread. Recheck floor
        // heights each tick, reusing the immutable points that still match.
        if(path.size()<2){localLine.clear();return;}
        if(localLine.isEmpty())localLine.add(p);else localLine.set(0,p);
        int j=1;
        for(;j<path.size();j++){
            var next=path.get(j);
            if(!steady&&j<=12&&!Walk.valid(blocks,path.get(j-1),next))break;
            if(j<localLine.size())localLine.set(j,next.surface(blocks,localLine.get(j)));
            else localLine.add(next.surface(blocks));
        }
        if(j<localLine.size())localLine.subList(j,localLine.size()).clear();
    }
    void render(GuiGraphicsExtractor g){
        var mc=Minecraft.getInstance();
        if(!active||mc.player==null||mc.gui.screen()!=null||world!=mc.level)return;
        int w=g.guiWidth(),h=g.guiHeight();
        layout.card(g,false);
        if(Codex.enabled(prefs)&&prefs.values.containsKey(Crafting.KEY))drawCrafting(g,false);
        if(journal!=null)journalHud(g,mc);
        if(auctions.running&&!auctions.single&&auctions.pass.total>0&&prefs.on("ahSummary")){
            String progress=mc.font.plainSubstrByWidth(auctions.progress(),Math.min(190,w-20));
            int end=mc.font.width(progress)+16,top=h-(dest==null?54:84);
            g.fill(5,top,end,top+15,layout.back(palette.bg));
            g.fill(5,top+14,5+(end-5)*auctions.pass.page/auctions.pass.total,top+15,palette.accent);
            g.text(mc.font,progress,10,top+3,palette.accent);
        }
        Point p=here(mc);
        long echoTime=EchoMine.now();
        int echoPosition=echo.visiblePosition(prefs,p,echoTime);
        boolean topEcho=echoPosition==EchoMine.TOP;
        if(prefs.on("markers")){
            marker.guidance(mc,g,localLine,skulls,this,p);
            if(dest!=null)marker.draw(mc,g,p,dest,layout);
        }
        int y=4;
        boolean warning=second<until&&prefs.on("warnings");
        if(prefs.on("timers"))y=timerStrip.draw(g,mc.font,this,topEcho,warning);
        if(warning){
            int half=mc.font.width(notice)/2+5;
            Obsidian.hud(g,w/2-half,y,half*2,14,layout.back(palette.selected),0);
            g.centeredText(mc.font,notice,w/2,y+3,palette.accent);
            y+=15;
        }
        if(dest!=null){
            int size=Math.min(98,Math.min(w/4,h/3));
            if(topEcho)size=Math.min(size,(w-EchoMine.WIDTH)/2-11);
            if(prefs.on("mini")){
                int x=w-size-6,miniTop=6;
                Obsidian.hud(g,x-2,miniTop-2,size+4,size+4,layout.back(palette.color(0xe3091721,palette.bg)),0);
                Chart.mini(g,this,x,miniTop,size,p,dest);
            }
            int occupied=topEcho?EchoMine.panelY(EchoMine.TOP,h,y)+EchoMine.HEIGHT:y;
            int top=TimerStrip.navigationTop(h,occupied);
            int space=Math.min(w-12,255);
            if(prefs.on("mini")&&top<size+10)space=Math.min(space,w-size-16);
            String title=Routes.destination(dest);
            if(Deadlands.pit(dest))title+="  •  "+Deadlands.rotation(second);
            String distance=(long)Math.ceil(Routes.distance(p,dest.p()))+"m";
            int tw=mc.font.width(distance);
            String detail=!cue.isEmpty()?cue:queued==null?status:"Next  •  "+Routes.destination(queued.to());
            Obsidian.hud(g,5,top,space,26,layout.back(palette.color(0xe20d1924,palette.bg)),palette.color(0xff6fe9c3,palette.primary));
            g.text(mc.font,mc.font.plainSubstrByWidth(title,space-tw-14),10,top+4,palette.color(0xffedfafb,palette.text));
            g.text(mc.font,distance,space-tw,top+4,palette.color(0xff71f1c5,palette.accent));
            g.text(mc.font,mc.font.plainSubstrByWidth(detail,space-10),10,top+15,palette.color(0xffa3b9c8,palette.muted));
        }
        if(echoPosition!=0)echo.draw(g,mc,p,echoTime,echoPosition,y,layout);
    }
}

