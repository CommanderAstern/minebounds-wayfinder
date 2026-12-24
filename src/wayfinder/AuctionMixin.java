package wayfinder.mixin;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.server.dialog.Dialog;
import net.minecraft.core.Holder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientCommonPacketListenerImpl.class)
abstract class AuctionMixin {
    @Inject(method="send(Lnet/minecraft/network/protocol/Packet;)V",at=@At("HEAD"))
    private void wayfinderMenuAction(net.minecraft.network.protocol.Packet<?> packet,CallbackInfo ci){
        if(packet instanceof net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket action)
            wayfinder.Wayfinder.menuClick(action);
    }
    @Inject(method="showDialog(Lnet/minecraft/core/Holder;Lnet/minecraft/client/gui/screens/Screen;)V",at=@At("HEAD"),cancellable=true)
    private void wayfinderBrowse(Holder<Dialog> data,Screen previous,CallbackInfo ci){
        if(wayfinder.Wayfinder.scanResponse(data.value()))ci.cancel();
    }
}
