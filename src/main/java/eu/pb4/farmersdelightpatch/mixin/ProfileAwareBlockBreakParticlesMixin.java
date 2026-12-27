package eu.pb4.farmersdelightpatch.mixin;

import eu.pb4.farmersdelightpatch.impl.block.BreakParticleStateRegistry;
import eu.pb4.farmersdelightpatch.impl.block.PolymerSafeBreakParticles;
import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider;
import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider.VisualProfile;
import eu.pb4.farmersdelightpatch.impl.config.VisualResourceConfig;
import eu.pb4.polymer.core.api.block.PolymerBlockUtils;
import eu.pb4.polymer.core.api.utils.PolymerSyncedObject;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Replaces FactoryTools' global break-particle broadcast with one representation
 * per viewer. Native clients keep their locally predicted particles; Polymer-pack
 * clients receive a particle-only vanilla host state bound to the FD block model.
 */
@Mixin(value = Block.class, priority = 700)
public abstract class ProfileAwareBlockBreakParticlesMixin {
    @Inject(method = "spawnDestroyByEntityParticles", at = @At("HEAD"), cancellable = true)
    private void farmersdelightpatch$sendProfileAwareBreakParticles(
            Level level, Entity entity, BlockPos pos, BlockState state, CallbackInfo ci
    ) {
        var blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (!"farmersdelight".equals(blockId.getNamespace())) {
            return;
        }

        if (!(PolymerSyncedObject.getSyncedObject(BuiltInRegistries.BLOCK, state.getBlock())
                instanceof PolymerSafeBreakParticles)) {
            return;
        }

        // Leave the client invocation to vanilla: it is the single predicted
        // particle source for a verified native Farmer's Delight client.
        if (level.isClientSide() || !(level instanceof ServerLevel serverLevel)) {
            return;
        }

        var sounds = state.getSounds(level);
        sounds.breakSound().ifPresent(sound -> level.playSound(
                null, pos, sound, SoundSource.BLOCKS,
                (sounds.volume() + 1.0F) / 2.0F, sounds.pitch() * 0.8F
        ));

        if (!state.isAir() && state.shouldSpawnTerrainParticles()) {
            var shape = state.getShape(level, pos);
            Map<ServerPlayer, ParticleOptions> particles = new IdentityHashMap<>();

            for (ServerPlayer player : serverLevel.players()) {
                // Native viewers already render the local prediction against the
                // actual FD state, so a server particle packet would be duplicate.
                VisualProfile profile = ClientVisualProfileProvider.getVisualProfile(player);
                if (profile == VisualProfile.NATIVE || profile == VisualProfile.LOCAL_ASSETS) {
                    // A companion client already predicts the particle against its
                    // local view (native block or vanilla-safe proxy). Sending a
                    // second server particle is visibly delayed and duplicates it.
                    continue;
                }

                var context = player.connection.getPacketContext();
                BlockState particleState = PolymerBlockUtils.getPolymerBlockState(state, context);

                if (profile == VisualProfile.POLYMER_PACK
                        && VisualResourceConfig.isBlockModelEnabled(blockId, profile, true)) {
                    BlockState modelState = BreakParticleStateRegistry.get(state.getBlock());
                    if (modelState != null) {
                        particleState = VisualResourceConfig.blockReplacement(blockId, profile, state, modelState);
                    }
                }

                particles.put(player, new BlockParticleOption(ParticleTypes.BLOCK, particleState));
            }

            shape.forAllBoxes((minX, minY, minZ, maxX, maxY, maxZ) -> {
                double width = Math.min(1.0, maxX - minX);
                double height = Math.min(1.0, maxY - minY);
                double depth = Math.min(1.0, maxZ - minZ);
                int xSteps = Math.max(2, Mth.ceil(width / 0.25));
                int ySteps = Math.max(2, Mth.ceil(height / 0.25));
                int zSteps = Math.max(2, Mth.ceil(depth / 0.25));

                for (int xIndex = 0; xIndex < xSteps; xIndex++) {
                    for (int yIndex = 0; yIndex < ySteps; yIndex++) {
                        for (int zIndex = 0; zIndex < zSteps; zIndex++) {
                            double relativeX = ((double) xIndex + 0.5) / (double) xSteps;
                            double relativeY = ((double) yIndex + 0.5) / (double) ySteps;
                            double relativeZ = ((double) zIndex + 0.5) / (double) zSteps;
                            double x = relativeX * width + minX;
                            double y = relativeY * height + minY;
                            double z = relativeZ * depth + minZ;

                            relativeX -= 0.5;
                            relativeY -= 0.5;
                            relativeZ -= 0.5;
                            relativeX += (Math.random() * 2.0 - 1.0) * 0.4000000059604645;
                            relativeY += (Math.random() * 2.0 - 1.0) * 0.4000000059604645;
                            relativeZ += (Math.random() * 2.0 - 1.0) * 0.4000000059604645;

                            double speed = (Math.random() + Math.random() + 1.0) * 0.15000000596046448;
                            double length = Math.sqrt(relativeX * relativeX + relativeY * relativeY + relativeZ * relativeZ);
                            double velocityX = relativeX / length * speed * 0.4000000059604645;
                            double velocityY = relativeY / length * speed * 0.4000000059604645 + 0.10000000149011612;
                            double velocityZ = relativeZ / length * speed * 0.4000000059604645;

                            double worldX = (double) pos.getX() + x;
                            double worldY = (double) pos.getY() + y;
                            double worldZ = (double) pos.getZ() + z;

                            particles.forEach((player, particle) -> serverLevel.sendParticles(
                                    player, particle, false, false,
                                    worldX, worldY, worldZ, 0,
                                    velocityX, velocityY, velocityZ, 1
                            ));
                        }
                    }
                }
            });
        }

        // Cancel FactoryTools' unscoped server broadcast and prevent native duplicates.
        ci.cancel();
    }
}
