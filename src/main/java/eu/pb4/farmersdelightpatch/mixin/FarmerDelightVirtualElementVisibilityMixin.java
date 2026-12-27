package eu.pb4.farmersdelightpatch.mixin;

import eu.pb4.factorytools.api.virtualentity.BlockModel;
import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider;
import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider.VisualProfile;
import eu.pb4.farmersdelightpatch.impl.config.VisualResourceConfig;
import eu.pb4.polymer.virtualentity.api.ElementHolder;
import eu.pb4.polymer.virtualentity.api.attachment.BlockAwareAttachment;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Per-viewer gate for FactoryTools' virtual block models. The config may elect
 * to show or suppress these display entities independently for each resource
 * and visual profile.
 */
@Mixin(ElementHolder.class)
public abstract class FarmerDelightVirtualElementVisibilityMixin {
    @Inject(
            method = "startWatching(Lnet/minecraft/server/network/ServerGamePacketListenerImpl;)Z",
            at = @At("HEAD"),
            cancellable = true
    )
    private void farmersdelightpatch$filterModelsByVisualProfile(
            ServerGamePacketListenerImpl listener,
            CallbackInfoReturnable<Boolean> cir
    ) {
        if (!((Object) this instanceof BlockModel)) {
            return;
        }

        ElementHolder holder = (ElementHolder) (Object) this;
        if (!(holder.getAttachment() instanceof BlockAwareAttachment blockAttachment)) {
            return;
        }

        var key = BuiltInRegistries.BLOCK.getKey(blockAttachment.getBlockState().getBlock());
        if (!key.getNamespace().equals("farmersdelight")) {
            return;
        }

        VisualProfile profile = ClientVisualProfileProvider.getVisualProfile(listener.getPlayer());
        boolean nativeBlock = ClientVisualProfileProvider.hasNativeBlockCompatibility(
                blockAttachment.getBlockState(), listener.getPlayer());
        if (nativeBlock) {
            // The client has a verified native block state. For block entities,
            // the stronger handshake also guarantees the native type and inventory
            // registries, so its own block-entity renderer can replace this overlay.
            cir.setReturnValue(false);
            return;
        }
        if (profile == VisualProfile.NATIVE || profile == VisualProfile.LOCAL_ASSETS) {
            // Keep the virtual model whenever the native block or block-entity
            // registry layout has not been verified for this viewer.
            return;
        }

        boolean defaultValue = profile == VisualProfile.POLYMER_PACK;
        if (!VisualResourceConfig.isBlockModelEnabled(key, profile, defaultValue)) {
            cir.setReturnValue(false);
        }
    }
}
