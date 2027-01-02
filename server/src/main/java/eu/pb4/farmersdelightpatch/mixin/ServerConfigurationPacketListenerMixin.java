package eu.pb4.farmersdelightpatch.mixin;

import eu.pb4.farmersdelightpatch.impl.profile.ClientProfileNegotiation;
import net.minecraft.network.protocol.common.ServerboundResourcePackPacket;
import net.minecraft.network.protocol.configuration.ServerboundFinishConfigurationPacket;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerConfigurationPacketListenerImpl.class)
public abstract class ServerConfigurationPacketListenerMixin {
    @Inject(method = "handleResourcePackResponse", at = @At("TAIL"))
    private void farmersdelightpatch$recordResourcePackStatus(
            ServerboundResourcePackPacket packet,
            CallbackInfo ci
    ) {
        ClientProfileNegotiation.recordResourcePackResponse(
                (ServerConfigurationPacketListenerImpl) (Object) this,
                packet
        );
    }

    @Inject(method = "handleConfigurationFinished", at = @At("HEAD"))
    private void farmersdelightpatch$resolveClientProfile(
            ServerboundFinishConfigurationPacket packet,
            CallbackInfo ci
    ) {
        ClientProfileNegotiation.resolveBeforePlay((ServerConfigurationPacketListenerImpl) (Object) this);
    }
}
