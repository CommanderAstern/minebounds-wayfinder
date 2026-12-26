package wayfinder;

import java.util.Map;
import net.minecraft.client.StringSplitter;
import net.minecraft.network.chat.Style;
import java.util.stream.Collectors;

record UpgradeLayout(int width,int top,int first,int rows) {
    static final Map<String,Book.Enchant> icons=Book.all.stream().collect(Collectors.toMap(Book.Enchant::name,e->e));
    static final String[] positions={"Top","One row","One width","Lower"};
    // A visible slot can change quests when pages rotate. Keep the heading
    // while mining, and remeasure at least once per second for font changes.
    static final class Labels {
        private String name,state;
        private int level,room,total,goal;
        private long measured;
        String title,levels,progress;
        int levelWidth;
        void update(Journal.Quest q,String status,int space,long second,StringSplitter font){
            boolean resize=room!=space||measured!=second;
            if(resize||level!=q.level()||!q.name().equals(name)){
                level=q.level();name=q.name();
                levels=level+" > "+(level+1);
                levelWidth=(int)Math.ceil(font.stringWidth(levels));
                title=font.plainHeadByWidth(name,space-levelWidth-9,Style.EMPTY);
            }
            if(resize||total!=q.total()||goal!=q.goal()||!status.equals(state)){
                total=q.total();goal=q.goal();state=status;
                String line=state.isEmpty()?q.count():q.count()+"  "+state;
                progress=font.plainHeadByWidth(line,space-4,Style.EMPTY);
            }
            measured=second;room=space;
        }
    }
    static UpgradeLayout create(int w,int h,int size,int position,long second){
        int width=Math.min(196,w/3+12);
        int offset=switch(position){case 1->0;case 2->36;case 4->width+54;default->width;};
        // Reserve a line for notifications and the lower HUD. Scale down the gap
        // on short windows so the booster area and a pair of cards both fit.
        int limit=h-58-18;
        int top=Math.max(7,Math.min(7+offset,limit-36*Math.min(2,size)-(size>2?15:0)));
        int rows=Math.max(1,(limit-top)/36);
        if(size>rows)rows=Math.max(1,(limit-top-15)/36);
        int pages=Math.max(1,(size+rows-1)/rows);
        return new UpgradeLayout(width,top,(int)(second/6%pages)*rows,Math.min(size,rows));
    }
}
