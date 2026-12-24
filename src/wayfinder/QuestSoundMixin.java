package wayfinder.mixin;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class QuestSoundMixin {
    @Inject(method="handleSoundEvent",at=@At("HEAD"),cancellable=true)
    private void wayfinderQuestSound(ClientboundSoundPacket packet,CallbackInfo ci){
        if(wayfinder.Wayfinder.quietQuestSound(packet))ci.cancel();
    }
}
