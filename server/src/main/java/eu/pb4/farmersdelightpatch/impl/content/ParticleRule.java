package eu.pb4.farmersdelightpatch.impl.content;

import eu.pb4.polymer.core.api.other.PolymerParticleType;
import eu.pb4.farmersdelightpatch.impl.profile.ClientProfileNegotiation.ClientContentProfile;
import eu.pb4.farmersdelightpatch.impl.profile.ClientProfileNegotiation.ResourceCategory;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;

public final class ParticleRule extends ResourceRule<SimpleParticleType> implements PolymerParticleType<SimpleParticleType> {
    private final ParticleOptions fallback;

    private ParticleRule(SimpleParticleType type, ParticleOptions fallback) {
        super(type, BuiltInRegistries.PARTICLE_TYPE.getKey(type), ResourceCategory.PARTICLE);
        this.fallback = fallback;
    }

    public static ParticleRule register(SimpleParticleType type, ParticleOptions fallback) {
        ParticleRule rule = new ParticleRule(type, fallback);
        PolymerParticleType.setOverlay(type, rule);
        AdaptiveContentRegistry.register(rule);
        return rule;
    }

    public ParticleOptions fallback() { return this.fallback; }

    @Override
    public ParticleOptions getPolymerParticleReplacement(SimpleParticleType options, PacketContext context) {
        return this.resolveFor(context) == ClientContentProfile.NATIVE ? options : this.fallback;
    }

    @Override
    public boolean canSyncRawToClient(PacketContext context) {
        return this.resolveFor(context) == ClientContentProfile.NATIVE;
    }
}
