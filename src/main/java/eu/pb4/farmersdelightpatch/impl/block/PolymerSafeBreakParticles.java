package eu.pb4.farmersdelightpatch.impl.block;

import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider;
import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider.VisualProfile;
import eu.pb4.farmersdelightpatch.impl.config.VisualResourceConfig;
import eu.pb4.polymer.core.api.block.PolymerBlock;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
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
    @Override
    default BlockState getPolymerBreakEventBlockState(BlockState state, PacketContext context) {
        VisualProfile profile = ClientVisualProfileProvider.getVisualProfile(context);
        Identifier id = BuiltInRegistries.BLOCK.getKey(state.getBlock());

        if (profile == VisualProfile.POLYMER_PACK
                && VisualResourceConfig.isBlockModelEnabled(id, profile, true)) {
            BlockState particleHost = BreakParticleStateRegistry.get(state.getBlock());
            if (particleHost != null) {
                // Polymer serializes the level event for each recipient and then
                // applies its normal block-state mapping to this vanilla host.
                return VisualResourceConfig.blockReplacement(id, profile, state, particleHost);
            }
        }

        return getPolymerBlockState(state, context);
    }
}
