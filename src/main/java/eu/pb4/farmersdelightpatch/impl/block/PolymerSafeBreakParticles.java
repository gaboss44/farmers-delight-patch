package eu.pb4.farmersdelightpatch.impl.block;

import eu.pb4.factorytools.api.block.FactoryBlock;
import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Uses Minecraft's ordinary client-predicted breaking when the selected
 * vanilla carrier matches the source block's destroy hardness and vanilla
 * mining tags. Only mismatched carriers use FactoryTools' server-authoritative
 * crack stage. The mapped BlockState also supplies the vanilla break particles.
 */
public interface PolymerSafeBreakParticles extends FactoryBlock {
    /**
     * Uses FactoryTools' server-authoritative stage only when the selected baked
     * carrier has different hardness or vanilla mining tags from the FD state.
     * Exact matches retain ordinary client-predicted breaking.
     */
    static boolean requiresServerMining(BlockState state, BlockState mappedState, ServerPlayer player) {
        if (ClientVisualProfileProvider.hasNativeBlockCompatibility(state, player)) {
            return false;
        }
        return ClientBlockModelCarrierRegistry.requiresServerMining(state, mappedState);
    }

    default boolean requiresServerMining(BlockState state, ServerPlayer player) {
        return requiresServerMining(state,
                getPolymerBlockState(state, player.connection.getPacketContext()), player);
    }

    @Override
    default boolean handleMiningOnServer(ItemStack tool, BlockState serverState, BlockPos pos, ServerPlayer player) {
        return requiresServerMining(serverState, player);
    }

    @Override
    default boolean showCustomMiningStageMarker(BlockState state, BlockPos pos, ServerPlayer player) {
        return requiresServerMining(state, player);
    }

    @Override
    default BlockState getPolymerBreakEventBlockState(BlockState state, PacketContext context) {
        return getPolymerBlockState(state, context);
    }
}
