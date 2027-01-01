package eu.pb4.farmersdelightpatch.impl.block;

import eu.pb4.factorytools.api.block.FactoryBlock;
import eu.pb4.factorytools.api.virtualentity.BlockModel;
import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider;
import eu.pb4.farmersdelightpatch.impl.compat.VanillaProxyFallbacks;
import eu.pb4.polymer.blocks.api.PolymerTexturedBlock;
import eu.pb4.polymer.virtualentity.api.ElementHolder;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import vectorwing.farmersdelight.common.block.state.CanvasSign;

import java.util.function.BiFunction;

/**
 * Sends a real vanilla spruce sign state for every Farmer's Delight CanvasSign
 * variant. The canvas color is a separate pack-only display layer.
 */
public record CanvasSignFactoryBlock(Block clientBlock,
                                     BiFunction<BlockState, BlockPos, BlockModel> modelFunction)
        implements FactoryBlock, PolymerTexturedBlock, PolymerSafeBreakParticles {
    public static final CanvasSignFactoryBlock SIGN =
            new CanvasSignFactoryBlock(Blocks.SPRUCE_SIGN, CanvasSignModel::new);
    public static final CanvasSignFactoryBlock WALL_SIGN =
            new CanvasSignFactoryBlock(Blocks.SPRUCE_WALL_SIGN, CanvasSignModel::new);
    public static final CanvasSignFactoryBlock HANGING_SIGN =
            new CanvasSignFactoryBlock(Blocks.SPRUCE_HANGING_SIGN, CanvasSignModel::new);
    public static final CanvasSignFactoryBlock HANGING_WALL_SIGN =
            new CanvasSignFactoryBlock(Blocks.SPRUCE_WALL_HANGING_SIGN, CanvasSignModel::new);

    @Override
    public BlockState getPolymerBlockState(BlockState state, PacketContext context) {
        if (ClientVisualProfileProvider.hasNativeBlockCompatibility(state, context)) {
            return state;
        }
        return VanillaProxyFallbacks.copyCompatibleProperties(state, clientBlock.defaultBlockState());
    }

    @Override
    public BlockState getPolymerBreakEventBlockState(BlockState state, PacketContext context) {
        return getPolymerBlockState(state, context);
    }

    @Override
    public @Nullable ElementHolder createElementHolder(ServerLevel world, BlockPos pos,
                                                        BlockState initialBlockState) {
        if (!(initialBlockState.getBlock() instanceof CanvasSign)) {
            return null;
        }
        return this.modelFunction.apply(initialBlockState, pos);
    }

    @Override
    public boolean tickElementHolder(ServerLevel world, BlockPos pos, BlockState initialBlockState) {
        return false;
    }
}
