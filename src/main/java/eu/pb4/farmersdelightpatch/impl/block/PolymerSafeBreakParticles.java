package eu.pb4.farmersdelightpatch.impl.block;

import eu.pb4.factorytools.api.block.CustomBreakingParticleBlock;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Uses block-state break particles instead of FactoryTools' model-derived item particles.
 *
 * Polymer rewrites the embedded BlockState while encoding the particle packet for each
 * recipient, so the particle uses the same profile-specific fallback as the visible block.
 */
public interface PolymerSafeBreakParticles extends CustomBreakingParticleBlock {
    @Override
    default ParticleOptions getBreakingParticle(BlockState blockState) {
        return new BlockParticleOption(ParticleTypes.BLOCK, blockState);
    }
}
