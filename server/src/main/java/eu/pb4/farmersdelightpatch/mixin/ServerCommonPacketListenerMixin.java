package eu.pb4.farmersdelightpatch.mixin;

import eu.pb4.farmersdelightpatch.impl.profile.ClientProfileNegotiation;
import net.minecraft.network.protocol.common.ServerboundResourcePackPacket;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerCommonPacketListenerImpl.class)
public abstract class ServerCommonPacketListenerMixin {
    @Inject(method = "handleResourcePackResponse", at = @At("TAIL"))
    private void farmersdelightpatch$recordConfigurationResourcePackStatus(
            ServerboundResourcePackPacket packet,
            CallbackInfo ci
    ) {
        if ((Object) this instanceof ServerConfigurationPacketListenerImpl listener) {
            ClientProfileNegotiation.recordResourcePackResponse(listener, packet);
        }
    }
}
