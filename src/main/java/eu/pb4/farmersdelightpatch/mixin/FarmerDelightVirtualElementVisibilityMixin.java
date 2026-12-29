package eu.pb4.farmersdelightpatch.mixin;

import eu.pb4.factorytools.api.block.model.generic.BlockStateModel;
import eu.pb4.factorytools.api.virtualentity.BlockModel;
import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider;
import eu.pb4.polymer.virtualentity.api.ElementHolder;
import eu.pb4.polymer.virtualentity.api.attachment.BlockAwareAttachment;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * FactoryTools virtual entities may decorate mod blocks (for example, items
 * displayed on a cutting board), but must never be the block's base geometry.
 * Static geometry is always delivered as a real mapped BlockState.
 */
@Mixin(ElementHolder.class)
public abstract class FarmerDelightVirtualElementVisibilityMixin {
    @Inject(
            method = "startWatching(Lnet/minecraft/server/network/ServerGamePacketListenerImpl;)Z",
            at = @At("HEAD"),
            cancellable = true
    )
    private void farmersdelightpatch$filterBaseModels(
            ServerGamePacketListenerImpl listener,
            CallbackInfoReturnable<Boolean> cir
    ) {
        if (!((Object) this instanceof BlockModel)) {
            return;
        }

        ElementHolder holder = (ElementHolder) (Object) this;
        if (!(holder.getAttachment() instanceof BlockAwareAttachment attachment)) {
            return;
        }
        var id = BuiltInRegistries.BLOCK.getKey(attachment.getBlockState().getBlock());
        if (id == null || !id.getNamespace().equals("farmersdelight")) {
            return;
        }

        // BlockStateModel renders the base block as ItemDisplays. It is always
        // suppressed; polymer-pack clients already receive the model in a
        // vanilla BlockState and packless clients receive a vanilla analogue.
        if (holder instanceof BlockStateModel) {
            cir.setReturnValue(false);
            return;
        }

        // The remaining BlockModel holders are decoration only. Native block-
        // entity clients render their own contents and must not receive duplicates.
        if (ClientVisualProfileProvider.hasNativeBlockCompatibility(
                attachment.getBlockState(), listener.getPlayer())) {
            cir.setReturnValue(false);
        }
    }
}
