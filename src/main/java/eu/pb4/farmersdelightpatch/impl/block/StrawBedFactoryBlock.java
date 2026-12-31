package eu.pb4.farmersdelightpatch.impl.block;

import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider;
import eu.pb4.polymer.blocks.api.PolymerTexturedBlock;
import eu.pb4.polymer.virtualentity.api.ElementHolder;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Represents Farmer's Delight Straw Bed with a real vanilla bed state.
 *
 * <p>The pack profile uses a red-bed carrier state whose blockstate model is
 * replaced by the Straw Bed head/foot model. The packless profile uses an
 * ordinary red bed. Both therefore retain the vanilla bed outline, collision,
 * and bed interaction shape instead of inheriting a generic partial-block
 * carrier such as a trapdoor.</p>
 *
 * <p>Farmer's Delight registers Straw Bed with strength 0.2F, matching the
 * vanilla bed carrier. We intentionally keep vanilla client-side mining
 * prediction enabled; the client crack animation and server break timing use
 * the same destroy speed.</p>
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
                return modelCarrier;
            }
        }

        return vanillaCarrierState(state);
    }

    /**
     * Builds the corresponding vanilla red-bed state without changing the
     * orientation, head/foot part, or occupied flag.
     */
    public static BlockState vanillaCarrierState(BlockState sourceState) {
        BlockState carrier = Blocks.BED.red().defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING,
                        sourceState.getValue(HorizontalDirectionalBlock.FACING))
                .setValue(BedBlock.PART, sourceState.getValue(BedBlock.PART));
        if (sourceState.hasProperty(BedBlock.OCCUPIED)) {
            carrier = carrier.setValue(BedBlock.OCCUPIED, sourceState.getValue(BedBlock.OCCUPIED));
        }
        return carrier;
    }

    /**
     * Carrier used by the pack profile. It is intentionally an actual red bed
     * state, so vanilla outline, collision and placement prediction remain bed-like.
     */
    public static BlockState packCarrierState(BlockState sourceState) {
        return vanillaCarrierState(sourceState);
    }

    @Override
    public @Nullable ElementHolder createElementHolder(ServerLevel world, BlockPos pos,
                                                        BlockState initialBlockState) {
        // The Polymer blockstate resource is the complete visual representation.
        // Do not add a second ItemDisplay model over the vanilla bed carrier.
        return null;
    }
}
