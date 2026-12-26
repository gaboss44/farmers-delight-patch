package eu.pb4.farmersdelightpatch.mixin;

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
 * FactoryTools block models use virtual item-display entities for their
 * resource-pack-backed appearance. Do not spawn those elements for players
 * who have not successfully loaded this patch's main resource pack.
 *
 * The actual block state is sent separately through PolymerBlock and uses
 * the matching vanilla fallback for these players.
 */
@Mixin(ElementHolder.class)
public abstract class FarmerDelightVirtualElementVisibilityMixin {
    @Inject(
            method = "startWatching(Lnet/minecraft/server/network/ServerGamePacketListenerImpl;)Z",
            at = @At("HEAD"),
            cancellable = true
    )
    private void farmersdelightpatch$hideModelsWithoutPack(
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

        if (ClientVisualProfileProvider.getVisualProfile(listener.getPlayer())
                != ClientVisualProfileProvider.VisualProfile.POLYMER_PACK) {
            cir.setReturnValue(false);
        }
    }
}
