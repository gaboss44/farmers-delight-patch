package eu.pb4.farmersdelightpatch.mixin;

import com.mojang.authlib.GameProfile;
import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider;
import net.minecraft.network.protocol.common.ServerboundResourcePackPacket;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Captures Polymer AutoHost's resource-pack response during login/configuration.
 *
 * AutoHost sends the main Polymer pack before a ServerPlayer exists. At this
 * point the listener only has a GameProfile, so the regular play-phase
 * ResourcePackStatusMixin cannot associate the response with a player.
 */
@Mixin(ServerConfigurationPacketListenerImpl.class)
public abstract class ResourcePackConfigurationStatusMixin {
    @Shadow
    protected abstract GameProfile playerProfile();

    @Inject(method = "handleResourcePackResponse", at = @At("HEAD"))
    private void farmersdelightpatch$trackConfigurationPackStatus(
            ServerboundResourcePackPacket packet,
            CallbackInfo ci
    ) {
        GameProfile profile = this.playerProfile();
        if (profile != null && profile.id() != null) {
            ClientVisualProfileProvider.onConfigurationResourcePackResponse(profile.id(), packet);
        }
    }
}
