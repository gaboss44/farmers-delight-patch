package eu.pb4.farmersdelightpatch.mixin;

import eu.pb4.farmersdelightpatch.impl.compat.BlockActionSwingGuard;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundSwingAnimationPacket;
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
                || !(packet instanceof ClientboundSwingAnimationPacket animation)) {
            return;
        }

        if (animation.entityId() == connection.getPlayer().getId()) {
            ci.cancel();
        }
    }
}
