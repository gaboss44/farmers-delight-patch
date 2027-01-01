package eu.pb4.farmersdelightpatch.impl.block;

import eu.pb4.factorytools.api.block.model.generic.BlockStateModel;
import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider;
import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider.VisualProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Virtual model fallback for FD states that could not obtain a baked Polymer
 * carrier, or for LOCAL_ASSETS clients that use the vanilla physical carrier.
 *
 * <p>When a pack client already has a baked BlockState carrier, that state
 * renders the FD model directly and this display is suppressed. Vanilla clients
 * without assets never receive a display using an unknown FD item model.</p>
 */
public final class PackFallbackBlockStateModel extends BlockStateModel {
    private PackFallbackBlockStateModel(BlockState state, BlockPos pos, float viewRange) {
        super(state, pos, viewRange);
    }

    public static PackFallbackBlockStateModel longRange(BlockState state, BlockPos pos) {
        return new PackFallbackBlockStateModel(state, pos, 100.0f);
    }

    public static PackFallbackBlockStateModel midRange(BlockState state, BlockPos pos) {
        return new PackFallbackBlockStateModel(state, pos, 3.0f);
    }

    public static PackFallbackBlockStateModel shortRange(BlockState state, BlockPos pos) {
        return new PackFallbackBlockStateModel(state, pos, 1.1f);
    }

    @Override
    public boolean startWatching(ServerGamePacketListenerImpl player) {
        VisualProfile profile = ClientVisualProfileProvider.getVisualProfile(player.getPlayer());
        if (profile != VisualProfile.POLYMER_PACK && profile != VisualProfile.LOCAL_ASSETS) {
            return false;
        }

        if (profile == VisualProfile.POLYMER_PACK
                && ClientBlockModelCarrierRegistry.hasCompleteBakedMapping(blockState().getBlock())) {
            // The client-visible carrier already contains the baked FD model.
            return false;
        }

        return super.startWatching(player);
    }
}
