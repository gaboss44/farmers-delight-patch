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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.function.BiFunction;

public record BaseFactoryBlock(BlockState clientState, BlockState vanillaState, boolean tick,
                               BiFunction<BlockState, BlockPos, BlockModel> modelFunction)
        implements FactoryBlock, PolymerTexturedBlock, PolymerSafeBreakParticles {
    public static final BaseFactoryBlock BARRIER = new BaseFactoryBlock(
            Blocks.BARRIER.defaultBlockState(), Blocks.COBBLESTONE.defaultBlockState(),
            false, PackFallbackBlockStateModel::longRange);
    public static final BaseFactoryBlock TOP_TRAPDOOR = new BaseFactoryBlock(
            PolymerModelStatePool.requestEmpty(BlockModelType.TRAPDOOR_TOP),
            Blocks.OAK_TRAPDOOR.defaultBlockState(), false, PackFallbackBlockStateModel::longRange);
    public static final BaseFactoryBlock BOTTOM_TRAPDOOR = new BaseFactoryBlock(
            PolymerModelStatePool.requestEmpty(BlockModelType.TRAPDOOR_BOTTOM),
            Blocks.OAK_TRAPDOOR.defaultBlockState(), false, PackFallbackBlockStateModel::longRange);
    public static final BaseFactoryBlock VINE = new BaseFactoryBlock(
            PolymerModelStatePool.requestEmpty(BlockModelType.VINES),
            Blocks.VINE.defaultBlockState(), false, PackFallbackBlockStateModel::midRange);
    public static final BaseFactoryBlock SAPLING = new BaseFactoryBlock(
            PolymerModelStatePool.requestEmpty(BlockModelType.PLANT),
            Blocks.OAK_SAPLING.defaultBlockState(), false, PackFallbackBlockStateModel::midRange);
    public static final BaseFactoryBlock KELP = new BaseFactoryBlock(
            PolymerModelStatePool.requestEmpty(BlockModelType.KELP),
            Blocks.KELP.defaultBlockState(), false, PackFallbackBlockStateModel::midRange);
    public static final BaseFactoryBlock TRIPWIRE = new BaseFactoryBlock(
            PolymerModelStatePool.requestEmpty(BlockModelType.TRIPWIRE),
            Blocks.TRIPWIRE.defaultBlockState(), false, PackFallbackBlockStateModel::midRange);
    public static final BaseFactoryBlock TRIPWIRE_FLAT = new BaseFactoryBlock(
            PolymerModelStatePool.requestEmpty(BlockModelType.TRIPWIRE_FLAT),
            Blocks.TRIPWIRE.defaultBlockState(), false, PackFallbackBlockStateModel::midRange);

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
        return VanillaProxyFallbacks.copyCompatibleProperties(state, vanillaState);
    }

    @Override
    public @Nullable ElementHolder createElementHolder(ServerLevel world, BlockPos pos, BlockState initialBlockState) {
        return this.modelFunction.apply(initialBlockState, pos);
    }

    @Override
    public boolean tickElementHolder(ServerLevel world, BlockPos pos, BlockState initialBlockState) {
        return this.tick;
    }

    public BaseFactoryBlock withModel(BiFunction<BlockState, BlockPos, BlockModel> modelFunction) {
        return new BaseFactoryBlock(this.clientState, this.vanillaState, this.tick, modelFunction);
    }

    public BaseFactoryBlock withTick(boolean tick) {
        return new BaseFactoryBlock(this.clientState, this.vanillaState, tick, this.modelFunction);
    }

    public BaseFactoryBlock withVanillaState(BlockState vanillaState) {
        return new BaseFactoryBlock(this.clientState, vanillaState, this.tick, this.modelFunction);
    }
}
