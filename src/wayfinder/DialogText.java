package wayfinder;
import java.util.*;
import net.minecraft.client.gui.screens.dialog.DialogScreen;
import net.minecraft.server.dialog.*;
import net.minecraft.server.dialog.body.*;
import net.minecraft.network.chat.Component;
public final class DialogText {
    public static List<String> read(DialogScreen<?> screen) throws ReflectiveOperationException {return lines(value(screen));}
    static Dialog value(DialogScreen<?> screen) throws ReflectiveOperationException {
        var field=DialogScreen.class.getDeclaredField("dialog");
        field.setAccessible(true);
        return (Dialog)field.get(screen);
    }
    // Item descriptions are styled messages, including their own click and hover events.
    private static final int MAX_PARTS=512, MAX_TEXT=262144;
    static void append(List<String> out,Component c,int max,int[] budget){
        String value=c.getString(Math.min(max,budget[0])+1);
        if(value.length()>max||value.length()>budget[0]||out.size()>=MAX_PARTS)
            throw new IllegalArgumentException("Oversized menu");
        budget[0]-=value.length();
        out.add(value);
    }
    static List<Component> messages(Iterable<? extends DialogBody> parts){
        var out=new ArrayList<Component>();
        int count=0;
        for(var part:parts){
            if(++count>MAX_PARTS)throw new IllegalArgumentException("Too many menu parts");
            if(part instanceof PlainMessage msg)out.add(msg.contents());
            else if(part instanceof ItemBody item)item.description().ifPresent(msg->out.add(msg.contents()));
        }
        return out;
    }
    static List<String> lines(Dialog d){
        var out=new ArrayList<String>();
        int[] budget={MAX_TEXT};
        append(out,d.common().title(),65536,budget);
        for(var msg:messages(d.common().body()))append(out,msg,65536,budget);
        if(d instanceof MultiActionDialog a)for(var v:a.actions())append(out,v.button().label(),4096,budget);
        if(d instanceof DialogListDialog a)for(var v:a.dialogs())append(out,v.value().common().computeExternalTitle(),4096,budget);
        return out;
    }
}


