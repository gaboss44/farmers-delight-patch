package eu.pb4.farmersdelightpatch.mixin;

import eu.pb4.farmersdelightpatch.impl.compat.VisualProfileConnection;
import eu.pb4.farmersdelightpatch.impl.compat.VisualProfileSession;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * Stores the already-negotiated profile on the play connection itself.
 *
 * Only a namespaced field and accessors are added; no vanilla or Polymer
 * packet methods are modified.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerVisualProfileMixin implements VisualProfileConnection {
    @Unique
    private VisualProfileSession farmersDelightPatch$visualProfileSession;

    @Override
    public VisualProfileSession farmersDelightPatch$getVisualProfileSession() {
        return this.farmersDelightPatch$visualProfileSession;
    }

    @Override
    public void farmersDelightPatch$setVisualProfileSession(VisualProfileSession session) {
        this.farmersDelightPatch$visualProfileSession = session;
    }
}
