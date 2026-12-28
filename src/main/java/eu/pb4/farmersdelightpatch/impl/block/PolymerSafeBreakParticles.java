package eu.pb4.farmersdelightpatch.impl.block;

import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider;
import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider.VisualProfile;
import eu.pb4.farmersdelightpatch.impl.config.VisualResourceConfig;
import eu.pb4.polymer.core.api.block.BlockMapper;
import eu.pb4.polymer.core.api.block.PolymerBlock;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Marker for Farmer's Delight overlays whose break-event state needs a dedicated
 * particle texture while using Minecraft's normal source-aware level event.
 *
 * <p>This deliberately does not implement FactoryTools' CustomBreakingParticleBlock:
 * that hook broadcasts custom particles and a break sound from the server to all
 * viewers, including the player whose client already predicted the break.</p>
 */
public interface PolymerSafeBreakParticles extends PolymerBlock {
    /**
     * Use vanilla's client-side mining clock only when the exact block state
     * delivered through this player's current Polymer mapper produces the same
     * per-tick destroy progress as the authoritative server block.
     *
     * <p>This restores the native crack overlay and WTHIT's progress reporting
     * for safe proxy states (for example, Farmer's Delight crates represented
     * by oak planks), while retaining server-side mining for mismatched proxies.
     */
    @Override
    default boolean handleMiningOnServer(ItemStack tool, BlockState serverState, BlockPos pos, ServerPlayer player) {
        Identifier id = BuiltInRegistries.BLOCK.getKey(serverState.getBlock());
        VisualResourceConfig.MiningSettings settings = VisualResourceConfig.blockMiningSettings(
                id, ClientVisualProfileProvider.getVisualProfile(player)
        );

        return switch (settings.mode()) {
            case SERVER -> true;
            case CLIENT -> false;
            case AUTO -> !hasEquivalentClientMiningProgress(serverState, pos, player, settings.progressTolerance());
        };
    }

    @Override
    default boolean showCustomMiningStageMarker(BlockState state, BlockPos pos, ServerPlayer player) {
        VisualProfile profile = ClientVisualProfileProvider.getVisualProfile(player);
        if (profile == VisualProfile.NATIVE) {
            return !ClientVisualProfileProvider.hasNativeBlockCompatibility(state, player);
        }

        Identifier id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        // The normal client path is fully local. Keep the server crack marker
        // only when an administrator explicitly selects server/auto mining.
        return VisualResourceConfig.blockMiningSettings(id, profile).mode()
                != VisualResourceConfig.MiningMode.CLIENT;
    }

    private boolean hasEquivalentClientMiningProgress(BlockState serverState, BlockPos pos,
                                                       ServerPlayer player, float tolerance) {
        // A vanilla player receives the same vanilla tool stack. Farmer's
        // Delight tools may be represented by inert carriers (for example a
        // stick/trial key), so their client-side mining speed is not equivalent
        // unless the optional companion has verified the relevant item and
        // data-component registry layouts.
        Identifier heldItemId = BuiltInRegistries.ITEM.getKey(player.getMainHandItem().getItem());
        if (!"minecraft".equals(heldItemId.getNamespace())
                && !ClientVisualProfileProvider.hasNativeItemCompatibility(player)) {
            return false;
        }

        try {
            var context = player.connection.getPacketContext();
            BlockState clientState = BlockMapper.getFrom(player).toClientSideState(serverState, context);
            if (clientState == null) {
                return false;
            }

            float serverProgress = serverState.getDestroyProgress(player, player.level(), pos);
            float clientProgress = clientState.getDestroyProgress(player, player.level(), pos);
            return Float.isFinite(serverProgress) && Float.isFinite(clientProgress)
                    && Math.abs(serverProgress - clientProgress) <= tolerance;
        } catch (Throwable exception) {
            // A custom mapper or a resource with unusual state behavior must
            // not disable Polymer's safe server-authoritative mining fallback.
            return false;
        }
    }
    @Override
    default BlockState getPolymerBreakEventBlockState(BlockState state, PacketContext context) {
        VisualProfile profile = ClientVisualProfileProvider.getVisualProfile(context);
        Identifier id = BuiltInRegistries.BLOCK.getKey(state.getBlock());

        if (profile == VisualProfile.POLYMER_PACK
                && VisualResourceConfig.isBlockModelEnabled(id, profile, true)) {
            BlockState modelState = ClientBlockModelCarrierRegistry.get(state);
            if (modelState != null) {
                // Use the exact same native blockstate model for the crack particles.
                return modelState;
            }
        }

        return getPolymerBlockState(state, context);
    }
}
