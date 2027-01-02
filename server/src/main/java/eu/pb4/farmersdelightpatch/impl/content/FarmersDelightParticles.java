package eu.pb4.farmersdelightpatch.impl.content;

import net.minecraft.core.particles.ParticleTypes;
import vectorwing.farmersdelight.common.registry.ModParticleTypes;

/** Direct typed rules for Farmer's Delight particle types. */
public final class FarmersDelightParticles {
    private FarmersDelightParticles() {}

    public static final ParticleRule STAR =
            ParticleRule.register(ModParticleTypes.STAR.get(), ParticleTypes.FIREWORK);
    public static final ParticleRule STEAM =
            ParticleRule.register(ModParticleTypes.STEAM.get(), ParticleTypes.POOF);
    public static final ParticleRule SPARKLE =
            ParticleRule.register(ModParticleTypes.SPARKLE.get(), ParticleTypes.POOF);

    public static void initialize() {}
}
