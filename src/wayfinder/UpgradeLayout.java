package wayfinder;

import java.util.Map;
import java.util.stream.Collectors;

record UpgradeLayout(int width,int top,int first,int rows) {
    static final Map<String,Book.Enchant> icons=Book.all.stream().collect(Collectors.toMap(Book.Enchant::name,e->e));
    static final String[] positions={"Top","One row","One width","Lower"};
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
