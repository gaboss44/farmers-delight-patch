package eu.pb4.farmersdelightpatch.mixin;

import eu.pb4.farmersdelightpatch.impl.compat.BlockActionSwingGuard;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundAnimatePacket;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerPlayerConnection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Suppresses only the server swing echo sent back to the actor. The animation
 * packet sent to every other player is retained.
 */
@Mixin(ServerCommonPacketListenerImpl.class)
public abstract class ServerCommonPacketListenerSwingGuardMixin {
    @Inject(method = "send(Lnet/minecraft/network/protocol/Packet;)V", at = @At("HEAD"), cancellable = true)
    private void farmersdelightpatch$suppressOwnPredictedSwing(Packet<?> packet, CallbackInfo ci) {
        if (!BlockActionSwingGuard.isActive()
                || !(this instanceof ServerPlayerConnection connection)
                || !(packet instanceof ClientboundAnimatePacket animation)) {
            return;
        }

        int action = animation.getAction();
        if (animation.getId() == connection.getPlayer().getId()
                && (action == ClientboundAnimatePacket.SWING_MAIN_HAND
                || action == ClientboundAnimatePacket.SWING_OFF_HAND)) {
            ci.cancel();
        }
    }
}
