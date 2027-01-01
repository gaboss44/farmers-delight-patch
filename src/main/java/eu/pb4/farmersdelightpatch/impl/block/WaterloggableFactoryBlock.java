package eu.pb4.farmersdelightpatch.impl.block;

import eu.pb4.farmersdelightpatch.impl.compat.VanillaProxyFallbacks;

import eu.pb4.factorytools.api.block.FactoryBlock;
import eu.pb4.factorytools.api.virtualentity.BlockModel;
import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider;
import eu.pb4.polymer.blocks.api.BlockModelType;
import eu.pb4.polymer.blocks.api.PolymerTexturedBlock;
import eu.pb4.polymer.virtualentity.api.ElementHolder;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.BarrierBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.function.BiFunction;

public record WaterloggableFactoryBlock(BlockState clientState, BlockState waterloggedClientState,
                                        BlockState vanillaState, BlockState waterloggedVanillaState,
                                        boolean tick,
                                        BiFunction<BlockState, BlockPos, BlockModel> modelFunction)
        implements FactoryBlock, PolymerTexturedBlock, PolymerSafeBreakParticles {
    private static final BlockState VANILLA_TRAPDOOR = Blocks.OAK_TRAPDOOR.defaultBlockState();
    private static final BlockState VANILLA_WATERLOGGED_TRAPDOOR =
            VANILLA_TRAPDOOR.setValue(TrapDoorBlock.WATERLOGGED, true);

    public static final WaterloggableFactoryBlock BARRIER = new WaterloggableFactoryBlock(
            Blocks.BARRIER.defaultBlockState(),
            Blocks.BARRIER.defaultBlockState().setValue(BarrierBlock.WATERLOGGED, true),
            Blocks.COBBLESTONE.defaultBlockState(), Blocks.COBBLESTONE.defaultBlockState(),
            false, PackFallbackBlockStateModel::midRange);
    public static final WaterloggableFactoryBlock TOP_TRAPDOOR = new WaterloggableFactoryBlock(
            PolymerModelStatePool.requestEmpty(BlockModelType.TRAPDOOR_TOP),
            PolymerModelStatePool.requestEmpty(BlockModelType.TRAPDOOR_TOP_WATERLOGGED),
            VANILLA_TRAPDOOR, VANILLA_WATERLOGGED_TRAPDOOR, false, PackFallbackBlockStateModel::midRange);
    public static final WaterloggableFactoryBlock BOTTOM_TRAPDOOR = new WaterloggableFactoryBlock(
            PolymerModelStatePool.requestEmpty(BlockModelType.TRAPDOOR_BOTTOM),
            PolymerModelStatePool.requestEmpty(BlockModelType.TRAPDOOR_BOTTOM_WATERLOGGED),
            VANILLA_TRAPDOOR, VANILLA_WATERLOGGED_TRAPDOOR, false, PackFallbackBlockStateModel::midRange);
    public static final WaterloggableFactoryBlock PLANT = new WaterloggableFactoryBlock(
            PolymerModelStatePool.requestEmpty(BlockModelType.PLANT),
            PolymerModelStatePool.requestEmpty(BlockModelType.KELP),
            Blocks.FERN.defaultBlockState(), Blocks.SEAGRASS.defaultBlockState(), false, PackFallbackBlockStateModel::midRange);
    public static final WaterloggableFactoryBlock CAMPFIRE = new WaterloggableFactoryBlock(
            PolymerModelStatePool.requestEmpty(BlockModelType.CAMPFIRE),
            PolymerModelStatePool.requestEmpty(BlockModelType.CAMPFIRE_WATERLOGGED),
            Blocks.CAMPFIRE.defaultBlockState(), Blocks.CAMPFIRE.defaultBlockState(),
            false, PackFallbackBlockStateModel::midRange);

    @Override
    public BlockState getPolymerBlockState(BlockState state, PacketContext context) {
        boolean waterlogged = state.getFluidState().is(FluidTags.WATER);
        if (ClientVisualProfileProvider.hasNativeBlockCompatibility(state, context)) {
            return state;
        }
        if (ClientVisualProfileProvider.usesPolymerPack(context)) {
            BlockState modelState = ClientBlockModelCarrierRegistry.get(state);
            if (modelState != null) {
                return modelState;
            }
        }
        BlockState fallback = waterlogged ? waterloggedVanillaState : vanillaState;
        return VanillaProxyFallbacks.copyCompatibleProperties(state, fallback);
    }

    @Override
    public @Nullable ElementHolder createElementHolder(ServerLevel world, BlockPos pos, BlockState initialBlockState) {
        return this.modelFunction.apply(initialBlockState, pos);
    }

    @Override
    public boolean tickElementHolder(ServerLevel world, BlockPos pos, BlockState initialBlockState) {
        return this.tick;
    }

    public WaterloggableFactoryBlock withModel(BiFunction<BlockState, BlockPos, BlockModel> modelFunction) {
        return new WaterloggableFactoryBlock(this.clientState, this.waterloggedClientState,
                this.vanillaState, this.waterloggedVanillaState, this.tick, modelFunction);
    }

    public WaterloggableFactoryBlock withTick(boolean tick) {
        return new WaterloggableFactoryBlock(this.clientState, this.waterloggedClientState,
                this.vanillaState, this.waterloggedVanillaState, tick, this.modelFunction);
    }

    public WaterloggableFactoryBlock withVanillaStates(BlockState vanillaState, BlockState waterloggedVanillaState) {
        return new WaterloggableFactoryBlock(this.clientState, this.waterloggedClientState,
                vanillaState, waterloggedVanillaState, this.tick, this.modelFunction);
    }
}
