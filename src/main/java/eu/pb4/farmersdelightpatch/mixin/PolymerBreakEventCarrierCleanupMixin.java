package eu.pb4.farmersdelightpatch.mixin;

import eu.pb4.farmersdelightpatch.impl.block.PolymerBreakEventCarrierGuard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Ensures the one-shot carrier marker cannot leak beyond a packet write,
 * including when another custom BlockMapper bypasses Polymer's blocks mapper.
 */
@Mixin(targets = "net.minecraft.network.protocol.game.ClientboundLevelEventPacket")
public abstract class PolymerBreakEventCarrierCleanupMixin {
    @Inject(method = "write", at = @At("RETURN"))
    private void farmersdelightpatch$clearBreakEventCarrier(CallbackInfo ci) {
        PolymerBreakEventCarrierGuard.clear();
    }
}
