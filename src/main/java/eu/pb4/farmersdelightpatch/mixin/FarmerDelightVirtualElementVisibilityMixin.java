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
        if (profile == VisualProfile.NATIVE) {
            // The companion ships item-model bridges for Farmer's Delight block
            // models. Always show these virtual models and never let the server
            // visual config suppress or replace the native-assets presentation.
            return;
        }

        boolean defaultValue = profile == VisualProfile.POLYMER_PACK;
        if (!VisualResourceConfig.isBlockModelEnabled(key, profile, defaultValue)) {
            cir.setReturnValue(false);
        }
    }
}
