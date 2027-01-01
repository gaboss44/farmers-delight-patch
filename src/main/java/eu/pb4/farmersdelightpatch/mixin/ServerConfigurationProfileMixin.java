package eu.pb4.farmersdelightpatch.mixin;

import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider;
import net.minecraft.network.Connection;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Freezes the effective visual profile after every CONFIGURATION task has
 * completed, while Polymer's resource-pack status still belongs to the
 * configuration connection.
 */
@Mixin(ServerConfigurationPacketListenerImpl.class)
public abstract class ServerConfigurationProfileMixin extends ServerCommonPacketListenerImpl {
    @Shadow @Final protected MinecraftServer server;

    protected ServerConfigurationProfileMixin(MinecraftServer server, Connection connection,
                                               CommonListenerCookie clientData) {
        super(server, connection, clientData);
    }

    @Inject(method = "handleConfigurationFinished", at = @At("HEAD"))
    private void farmersdelightpatch$resolveVisualProfile(CallbackInfo ci) {
        ClientVisualProfileProvider.resolveDuringConfiguration(
                (ServerConfigurationPacketListenerImpl) (Object) this,
                this.server
        );
    }
}
