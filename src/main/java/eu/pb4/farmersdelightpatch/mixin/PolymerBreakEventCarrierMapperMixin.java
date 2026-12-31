package eu.pb4.farmersdelightpatch.mixin;

import eu.pb4.farmersdelightpatch.impl.block.PolymerBreakEventCarrierGuard;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Prevents Polymer's ordinary reserved-state fallback mapping from replacing
 * a one-shot model carrier used exclusively for a vanilla destruction event.
 */
@Mixin(targets = "eu.pb4.polymer.blocks.impl.BlockExtBlockMapper", remap = false)
public abstract class PolymerBreakEventCarrierMapperMixin {
    @Inject(method = "toClientSideState", at = @At("HEAD"), cancellable = true)
    private void farmersdelightpatch$keepBreakEventCarrier(
            BlockState state,
            PacketContext context,
            CallbackInfoReturnable<BlockState> cir
    ) {
        if (PolymerBreakEventCarrierGuard.consume(state)) {
            cir.setReturnValue(state);
        }
    }
}
