package eu.pb4.farmersdelightpatch.impl.block;

import eu.pb4.factorytools.api.block.model.generic.BlockStateModel;
import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider;
import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider.VisualProfile;
import eu.pb4.polymer.blocks.api.PolymerTexturedBlock;
import eu.pb4.polymer.virtualentity.api.ElementHolder;
import eu.pb4.polymer.virtualentity.api.elements.ItemDisplayElement;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

/**
 * Maps Farmer's Delight Straw Bed to a real vanilla bed state.
 *
 * <p>For Polymer-pack clients, the normal Polymer bed-state pool supplies a
 * reserved state whose generated blockstate variant points directly to the
 * Farmer's Delight Straw Bed model. This keeps the actual client blockstate a
 * bed, so outline, collision, client-predicted crack stages and destroy speed
 * use the vanilla bed implementation (0.2F, matching Straw Bed).</p>
 *
 * <p>The reserved states are allocated by ClientBlockModelCarrierRegistry;
 * this adapter never rewrites global red-bed variants. A local-assets
 * companion client without the server pack uses a small visual display from
 * its own Farmer's Delight model assets, while the physical carrier remains a
 * vanilla red bed.</p>
 */
public final class StrawBedFactoryBlock implements PolymerTexturedBlock, PolymerSafeBreakParticles {
    public static final StrawBedFactoryBlock INSTANCE = new StrawBedFactoryBlock();

    private StrawBedFactoryBlock() {
    }

    @Override
    public BlockState getPolymerBlockState(BlockState state, PacketContext context) {
        if (ClientVisualProfileProvider.hasNativeBlockCompatibility(state, context)) {
            return state;
        }

        if (ClientVisualProfileProvider.usesPolymerPack(context)) {
            BlockState modelCarrier = ClientBlockModelCarrierRegistry.get(state);
            if (modelCarrier != null) {
                // The reserved bed state has the source model directly in its
                // resource-pack blockstate variant; no display entity is needed.
                return modelCarrier;
            }
        }

        return vanillaCarrierState(state);
    }

    @Override
    public BlockState getPolymerBreakEventBlockState(BlockState state, PacketContext context) {
        if (ClientVisualProfileProvider.hasNativeBlockCompatibility(state, context)) {
            return state;
        }

        if (ClientVisualProfileProvider.usesPolymerPack(context)) {
            BlockState particleCarrier = ClientBlockModelCarrierRegistry.get(state);
            if (particleCarrier != null) {
                // Preserve the reserved model state through Polymer's final
                // block mapper so the vanilla destruction event uses the
                // Straw Bed particle sprite from the same model.
                return PolymerBreakEventCarrierGuard.mark(particleCarrier);
            }
        }

        return vanillaCarrierState(state);
    }

    /**
     * Corresponding unoccupied red-bed carrier for clients without either
     * server-pack models or compatible local Farmer's Delight assets.
     */
    public static BlockState vanillaCarrierState(BlockState sourceState) {
        return Blocks.BED.red().defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING,
                        sourceState.getValue(HorizontalDirectionalBlock.FACING))
                .setValue(BedBlock.PART, sourceState.getValue(BedBlock.PART));
    }

    @Override
    public @Nullable ElementHolder createElementHolder(ServerLevel world, BlockPos pos,
                                                        BlockState initialBlockState) {
        // This callback can run from LevelChunk's constructor before the
        // chunk is registered in the ServerLevel. Use the block state supplied
        // by the chunk scan instead of looking the same position up in the world.
        return new LocalAssetsStrawBedModel(initialBlockState, pos);
    }

    private static final class LocalAssetsStrawBedModel extends BlockStateModel {
        private LocalAssetsStrawBedModel(BlockState state, BlockPos pos) {
            super(state, pos, 100.0f);
        }

        @Override
        public boolean startWatching(ServerGamePacketListenerImpl player) {
            // Pack clients already receive the direct Polymer blockstate model.
            // This display is only for an exact-version companion whose registry
            // layout mismatches and therefore needs the local model bridge.
            VisualProfile profile = ClientVisualProfileProvider.getVisualProfile(player.getPlayer());
            if (profile == VisualProfile.LOCAL_ASSETS) {
                return super.startWatching(player);
            }
            if (profile == VisualProfile.POLYMER_PACK
                    && ClientBlockModelCarrierRegistry.get(blockState()) == null) {
                return super.startWatching(player);
            }
            return false;
        }

        @Override
        protected void setupElement(ItemDisplayElement element, int index, BlockPos pos) {
            element.setScale(new Vector3f(1.01f));
            element.setViewRange(100.0f);
        }
    }
}
