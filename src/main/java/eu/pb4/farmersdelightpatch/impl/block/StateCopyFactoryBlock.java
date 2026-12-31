package eu.pb4.farmersdelightpatch.impl.block;

import eu.pb4.factorytools.api.block.FactoryBlock;
import eu.pb4.factorytools.api.block.model.generic.BlockStateModel;
import eu.pb4.factorytools.api.virtualentity.BlockModel;
import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider;
import eu.pb4.polymer.blocks.api.PolymerTexturedBlock;
import eu.pb4.polymer.virtualentity.api.ElementHolder;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.function.BiFunction;

public record StateCopyFactoryBlock(Block clientBlock,
                                    BiFunction<BlockState, BlockPos, BlockModel> modelFunction)
        implements FactoryBlock, PolymerTexturedBlock, PolymerSafeBreakParticles {
    public static final StateCopyFactoryBlock SIGN = new StateCopyFactoryBlock(Blocks.BIRCH_SIGN, BlockStateModel::longRange);
    public static final StateCopyFactoryBlock WALL_SIGN = new StateCopyFactoryBlock(Blocks.BIRCH_WALL_SIGN, BlockStateModel::longRange);
    public static final StateCopyFactoryBlock HANGING_SIGN = new StateCopyFactoryBlock(Blocks.BIRCH_HANGING_SIGN, BlockStateModel::longRange);
    public static final StateCopyFactoryBlock HANGING_WALL_SIGN = new StateCopyFactoryBlock(Blocks.BIRCH_WALL_HANGING_SIGN, BlockStateModel::longRange);
    public static final StateCopyFactoryBlock SIGN_DARK = new StateCopyFactoryBlock(Blocks.DARK_OAK_SIGN, BlockStateModel::longRange);
    public static final StateCopyFactoryBlock WALL_SIGN_DARK = new StateCopyFactoryBlock(Blocks.DARK_OAK_WALL_SIGN, BlockStateModel::longRange);
    public static final StateCopyFactoryBlock HANGING_SIGN_DARK = new StateCopyFactoryBlock(Blocks.DARK_OAK_HANGING_SIGN, BlockStateModel::longRange);
    public static final StateCopyFactoryBlock HANGING_WALL_SIGN_DARK = new StateCopyFactoryBlock(Blocks.DARK_OAK_WALL_HANGING_SIGN, BlockStateModel::longRange);

    @Override
    public BlockState getPolymerBlockState(BlockState state, PacketContext context) {
        if (ClientVisualProfileProvider.hasNativeBlockCompatibility(state, context)) {
            return state;
        }
        if (ClientVisualProfileProvider.usesPolymerPack(context)) {
            BlockState modelState = ClientBlockModelCarrierRegistry.get(state);
            if (modelState != null) {
                return modelState;
            }
        }
        return clientBlock.defaultBlockState().withPropertiesOf(state);
    }

    private boolean usesModelCarrier(BlockState state, ServerPlayer player) {
        return !ClientVisualProfileProvider.hasNativeBlockCompatibility(state, player)
                && ClientVisualProfileProvider.usesPolymerPack(player)
                && ClientBlockModelCarrierRegistry.get(state) != null;
    }

    @Override
    public boolean handleMiningOnServer(ItemStack tool, BlockState state, BlockPos pos, ServerPlayer player) {
        // The PLANT pool is deliberately non-solid. Letting the vanilla client
        // predict mining would make these signs disappear almost immediately.
        // Keep the server's real sign hardness and send its staged break overlay.
        return usesModelCarrier(state, player);
    }

    @Override
    public boolean showCustomMiningStageMarker(BlockState state, BlockPos pos, ServerPlayer player) {
        return usesModelCarrier(state, player);
    }

    @Override
    public BlockState getPolymerBreakEventBlockState(BlockState state, PacketContext context) {
        if (!ClientVisualProfileProvider.hasNativeBlockCompatibility(state, context)
                && ClientVisualProfileProvider.usesPolymerPack(context)
                && ClientBlockModelCarrierRegistry.get(state) != null) {
            // Use a vanilla sign as the particle state instead of the invisible /
            // plant-like carrier reserved for the custom model.
            return clientBlock.defaultBlockState().withPropertiesOf(state);
        }
        return getPolymerBlockState(state, context);
    }

    @Override
    public @Nullable ElementHolder createElementHolder(ServerLevel world, BlockPos pos, BlockState initialBlockState) {
        return this.modelFunction.apply(initialBlockState, pos);
    }
}
