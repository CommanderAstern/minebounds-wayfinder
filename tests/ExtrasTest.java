package wayfinder;
import java.util.*;
import java.nio.file.*;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;

final class ExtrasTest {
    private static void settingsLayout(){
        var icons=new HashSet<String>();
        for(var page:Menu.SettingPage.ALL)
            Verify.check(icons.add(page.icon)&&!page.hint.isBlank(),"distinct settings icon and help");
        for(int span:new int[]{298,320,406,443,444,560,800,1149})for(int height:new int[]{177,200,215,216,260,360,600}){
            var ui=new Menu.SettingsGrid(11,52,span,height);
            int right=ui.left()+span,bottom=ui.top()+height;
            int half=ui.half(),row=ui.row(8);
            Verify.check(ui.contentX()+2*half+2<=right&&ui.contentY()+8*row+15<=bottom&&row>=17,"settings body");
            for(int i=0;i<Menu.SettingPage.ALL.length;i++){
                int end=ui.navX(i)+ui.navWidth(i),base=ui.navY(i)+ui.navHeight();
                Verify.check(end<=right&&base<=bottom&&ui.navWidth(i)>=18&&ui.navHeight()>=16,"selector bounds");
                Verify.check(end<=ui.contentX()||base<=ui.contentY(),"settings and navigation separate");
                if(i>0)Verify.check(ui.navX(i)>=ui.navX(i-1)+ui.navWidth(i-1)||
                        ui.navY(i)>=ui.navY(i-1)+ui.navHeight(),"distinct category hit boxes");
            }
            int input=ui.contentY()+4*row;
            Verify.check(ui.profitX()>ui.contentX()+half&&ui.profitX()+half-90<=ui.contentX()+2*half-78&&
                ui.profitY()>=input&&ui.profitY()+11<=input+row-2,"profit field clear of actions");
        }
    }
    static void run()throws Exception{
        settingsLayout();
        Verify.check(Auctions.matches("ɴᴇxᴛ ᴘᴀɢᴇ\nPage 2 of 319",false,2),"next page");
        Verify.check(Auctions.matches("ᴄʟᴇᴀʀ ꜱᴇᴀʀᴄʜ\nreset",true,1),"clear search");
        Verify.check(!Auctions.matches("Buy\nPage 2 of 319",false,2)&&!Auctions.matches("Next page\nPage 3 of 319",false,2),"bad links");
        var page=Auctions.page(Journal.fields("BROWSE\nMY LISTINGS 1...\nSELL\nexperience\nx\nNEWEST\n1/9"));
        Verify.check(page.filtered()&&page.pages()==9&&page.index()==1,"filter detection");
        Verify.check(Auctions.page(Journal.fields("BROWSE\nMY LISTINGS 1...\nSELL\nYour listings\n1/9"))==null,"ignore personal");
        Verify.check(Auctions.snapshot(Journal.fields("Browse\nmy listings\nSell\nNEWEST\n47 / 291")),"non-first single page");
        Verify.check(!Auctions.snapshot(Journal.fields("Browse\nMY LISTINGS\nSELL\nYour listings\n1/2")),"own offers pass through");
        Verify.check(!Auctions.snapshot(Journal.fields("BROWSE\nSELL\nAnother menu")),"unrelated server dialogs");
        Verify.check(Auctions.infer(List.of("Next page\nPage 2 of 317")).index()==1,"first from next");
        Verify.check(Auctions.infer(List.of("Previous page\nPage 3 of 4")).index()==4,"last from previous");
        Verify.check(Auctions.infer(List.of("Next page\nPage 2 of 3","Previous page\nPage 1 of 3"))==null,"conflicting links");
        Verify.check(Auctions.infer(List.of("Buy item\nPage 2 of 3"))==null,"no listing interaction");
        Verify.check(Auctions.matches("Previous page\nPage 2 of 12","previous page",2),"resume on later page");
        var scan=new Auctions(null);
        scan.running=scan.waiting=true;
        scan.cancel();
        Verify.check(scan.listening(System.currentTimeMillis())&&!scan.running,"discard late reply after stop");
        scan.interrupt();Verify.check(!scan.listening(System.currentTimeMillis()),"manual auction command wins");
        scan.toggle();scan.reset();
        Verify.check(!scan.enabled()&&!scan.manual&&!scan.running&&!scan.listening(0),"reset clears opt-in and pending work");
        var pass=new Auctions.Pass();
        var history=new Journal(null);
        for(int n=1;n<=317;n++){
            var lines=new StringBuilder("BROWSE\nMY LISTINGS 1...\nSELL\nNEWEST\n"+n+"/317\n");
            if(n!=63)for(int i=1;i<=5;i++){
                lines.append(100*n+i).append("\nExample ×2\nby Player ").append(n%2==0?"—":"-").append(" 3h ago\n");
            }
            var fields=Journal.fields(lines.toString());
            var pageData=Auctions.page(fields);
            Verify.check(pass.accepts(pageData)&&pass.expected()==n,"order");
            pass.record(pageData,Journal.offers(fields,n),history,n);
            Verify.check(!pass.accepts(pageData)&&pass.complete()==(n==317),"duplicates and last page");
        }
        Verify.check(pass.gaps==1&&pass.count==1580&&history.data.history.size()==1580&&history.data.history.getLast().unit()==15852.5,"skip unknown page without invented asks");
        Verify.check(!new Auctions.Pass().accepts(new Auctions.Page(3,317,false)),"refuse unexpected jump");
        System.out.println("317 simulated AH pages, one unread and 1,580 parsed asks passed.");
        var entries=new ArrayList<List<String>>();
        entries.add(List.of("ᴛɪᴇʀ ɪ\ue123ᴀʀᴄʜᴀᴇᴏʟᴏɢɪꜱᴛ"," | ᴍᴜᴛᴀᴛɪᴏɴ ʟᴇᴠᴇʟ: 1/5"));
        for(var m:Book.all.stream().filter(e->e.name().equals("Archaeologist")).findFirst().get().mutations())
            entries.add(List.of(m.name(),m.effect(),"ꜱʟᴏᴛꜱ:\ue114"+m.cost(),m.name().equals("Enriched")?"Equipped":""));
        var result=MutationReader.parse(entries,30);
        Verify.check(result!=null&&result.loadout().used()==1&&result.loadout().traits().size()==5,"loadout");
        entries.removeLast();Verify.check(MutationReader.parse(entries,31)==null,"partial");
        Verify.check(Book.all.stream().map(Book.Enchant::icon).distinct().count()==61,"icons");
        for(var e:Book.all){
            Verify.check(e.icon()>=0&&e.icon()<61&&e.prices().length==100,"book bounds");
            for(int l=1;l<=100;l++){
                Verify.check(e.cost(l,l)==0&&e.cost(l,100)>=0,"cumulative cost");
                for(var stat:e.stats())Verify.check(stat.at(l)!=null,"stat");
            }
        }
        var dir=Files.createTempDirectory("wf-surface");
        var map=new DetailMap(dir);
        map.load(new Atlas.Ground());
        Verify.check(map.base!=null,"grid load");
        var pixels=map.render(new DetailMap.Key(-2,1,true));
        Verify.check(Arrays.stream(pixels).distinct().count()>1500,"HD coverage");
        for(boolean medium:new boolean[]{true,false})for(boolean tilted:new boolean[]{true,false}){
            var k=new DetailMap.Key(0,0,tilted,medium);
            int[] light=map.render(k,DetailMap.LIGHT_PX);
            Verify.check(light.length*4==pixels.length,"low power tile budget");
            Verify.check(Arrays.stream(light).distinct().limit(501).count()>500,"low power coverage");
        }
        Verify.check(DetailMap.color(DetailMap.pack(120,0xabcdef))==0xaacdef,"pack");
        Files.delete(dir);
        System.out.println("Auction controls, mutation cards, icons and HD terrain passed.");
    }
    public static void main(String[] args)throws Exception{
        var map=new DetailMap(Path.of(args[0]));map.load(new Atlas.Ground());
        var t=System.nanoTime();var img=new BufferedImage(DetailMap.PX*2,DetailMap.PX,BufferedImage.TYPE_INT_RGB);
        for(int n=0;n<2;n++)img.setRGB(n*DetailMap.PX,0,DetailMap.PX,DetailMap.PX,map.render(new DetailMap.Key(-3+n,1,true)),0,DetailMap.PX);
        System.out.println(map.chunks.size()+" local chunks, two tiles "+(System.nanoTime()-t)/1000000+"ms");
        ImageIO.write(img,"png",Path.of("detail-test.png").toFile());
    }
}
