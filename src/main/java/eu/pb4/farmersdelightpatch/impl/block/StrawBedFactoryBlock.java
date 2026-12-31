package eu.pb4.farmersdelightpatch.impl.block;

import eu.pb4.factorytools.api.block.model.generic.BlockStateModel;
import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider;
import eu.pb4.farmersdelightpatch.impl.block.PolymerBreakEventCarrierGuard;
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
 * Represents Farmer's Delight Straw Bed with an actual vanilla red-bed state.
 *
 * <p>The placed world state remains an unoccupied red bed for every non-native
 * client. This preserves the bed's own outline, collision, interaction family,
 * and 0.2F destroy strength. Pack clients receive a per-block visual model from
 * the original Farmer's Delight blockstate through a virtual item display.
 * No global red-bed blockstate variant is changed.</p>
 *
 * <p>A Polymer-reserved bed state is used only for the ordinary vanilla block
 * destruction event. Its blockstate model supplies the Farmer's Delight
 * particle texture without altering real red beds or sending custom particle
 * or mining-progress packets.</p>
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
                // Polymer's outer BlockExtBlockMapper normally remaps reserved
                // carrier states to their fallback state. Preserve this one only
                // for the native block-destruction event currently being written.
                return PolymerBreakEventCarrierGuard.mark(particleCarrier);
            }
            eu.pb4.farmersdelightpatch.impl.FarmersDelightPolymerPatch.LOGGER.warn(
                    "No reserved Straw Bed particle carrier was allocated for {}; using vanilla red-bed particles",
                    state);
        }

        return vanillaCarrierState(state);
    }

    /**
     * Builds the corresponding vanilla red-bed state while preserving
     * orientation and head/foot part. The carrier remains unoccupied so vanilla
     * clients can predict ordinary bed interaction normally.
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
        BlockState sourceState = world.getBlockState(pos);
        if (sourceState.getBlock() != initialBlockState.getBlock()) {
            sourceState = initialBlockState;
        }
        return new PackOnlyStrawBedModel(sourceState, pos);
    }

    private static final class PackOnlyStrawBedModel extends BlockStateModel {
        private PackOnlyStrawBedModel(BlockState state, BlockPos pos) {
            super(state, pos, 100.0f);
        }

        @Override
        public boolean startWatching(ServerGamePacketListenerImpl player) {
            if (!ClientVisualProfileProvider.usesPolymerPack(player.getPlayer())
                    || ClientVisualProfileProvider.hasNativeBlockCompatibility(player.getPlayer())) {
                return false;
            }
            return super.startWatching(player);
        }

        @Override
        protected void setupElement(ItemDisplayElement element, int index, BlockPos pos) {
            // Keep the original two-part straw-bed model aligned with the red-bed
            // carrier while avoiding z-fighting at the carrier's visible surface.
            element.setScale(new Vector3f(1.01f));
            element.setViewRange(100.0f);
        }
    }
}
