package eu.pb4.farmersdelightpatch.mixin;

import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider;
import net.minecraft.network.protocol.common.ServerboundResourcePackPacket;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Captures the exact response action for Polymer's main resource pack.
 *
 * Polymer's public resource-pack state callback exposes only a boolean and
 * treats ACCEPTED, DOWNLOADED, and SUCCESSFULLY_LOADED as the same state.
 */
@Mixin(ServerCommonPacketListenerImpl.class)
public abstract class ResourcePackStatusMixin {
    @Inject(method = "handleResourcePackResponse", at = @At("TAIL"))
    private void farmersdelightpatch$trackResourcePackStatus(ServerboundResourcePackPacket packet, CallbackInfo ci) {
        ClientVisualProfileProvider.onResourcePackResponse(
                (ServerCommonPacketListenerImpl) (Object) this,
                packet
        );
    }
}
