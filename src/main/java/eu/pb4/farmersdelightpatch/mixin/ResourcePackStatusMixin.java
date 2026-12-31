package eu.pb4.farmersdelightpatch.mixin;

import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider;
import net.minecraft.network.protocol.common.ServerboundResourcePackPacket;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Handles the exceptional case where a resource pack is changed after PLAY.
 *
 * Initial resource-pack negotiation is completed by Polymer AutoHost during
 * CONFIGURATION and is read directly from Polymer's Connection state.
 */
@Mixin(ServerCommonPacketListenerImpl.class)
public abstract class ResourcePackStatusMixin {
    @Inject(method = "handleResourcePackResponse", at = @At("TAIL"))
    private void farmersdelightpatch$trackInGameResourcePackStatus(
            ServerboundResourcePackPacket packet,
            CallbackInfo ci
    ) {
        ClientVisualProfileProvider.onResourcePackResponse(
                (ServerCommonPacketListenerImpl) (Object) this,
                packet
        );
    }
}
