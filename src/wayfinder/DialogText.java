package wayfinder;
import java.util.*;
import net.minecraft.client.gui.screens.dialog.DialogScreen;
import net.minecraft.server.dialog.*;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.network.chat.Component;
public final class DialogText {
    public static List<String> read(DialogScreen<?> screen) throws ReflectiveOperationException {return lines(value(screen));}
    static Dialog value(DialogScreen<?> screen) throws ReflectiveOperationException {
        var field=DialogScreen.class.getDeclaredField("dialog");
        field.setAccessible(true);
        return (Dialog)field.get(screen);
    }
    static List<String> lines(Dialog d){
        var out=new ArrayList<String>();
        out.add(d.common().title().getString(65536));
        for(var part:d.common().body())if(part instanceof PlainMessage m)out.add(m.contents().getString(65536));
        else if(part instanceof net.minecraft.server.dialog.body.ItemBody item){item.description().ifPresent(m->out.add(m.contents().getString(65536)));} 
        if(d instanceof MultiActionDialog a)for(var v:a.actions())out.add(v.button().label().getString(4096));
        if(d instanceof DialogListDialog a)for(var v:a.dialogs())out.add(v.value().common().computeExternalTitle().getString(4096));
        return out;
    }
}


