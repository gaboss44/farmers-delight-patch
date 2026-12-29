package eu.pb4.farmersdelightpatch.impl.block;

import eu.pb4.factorytools.api.block.FactoryBlock;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Uses Minecraft's ordinary client-predicted breaking for every non-native
 * representation. The mapped BlockState also supplies the correct vanilla
 * break particles: its pack model when present, or its ordinary analogue.
 *
 * <p>Do not use FactoryTools' custom breaking-stage entity here. It is a
 * second representation of the break animation and can race the client's
 * native block crack/removal prediction.</p>
 */
public interface PolymerSafeBreakParticles extends FactoryBlock {
    @Override
    default boolean handleMiningOnServer(ItemStack tool, BlockState serverState, BlockPos pos, ServerPlayer player) {
        return false;
    }

    @Override
    default boolean showCustomMiningStageMarker(BlockState state, BlockPos pos, ServerPlayer player) {
        return false;
    }

    @Override
    default BlockState getPolymerBreakEventBlockState(BlockState state, PacketContext context) {
        return getPolymerBlockState(state, context);
    }
}
