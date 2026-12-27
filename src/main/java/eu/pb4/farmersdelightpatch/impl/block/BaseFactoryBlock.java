package eu.pb4.farmersdelightpatch.impl.block;

import eu.pb4.factorytools.api.block.FactoryBlock;
import eu.pb4.factorytools.api.block.model.generic.BSMMParticleBlock;
import eu.pb4.factorytools.api.block.model.generic.BlockStateModel;
import eu.pb4.factorytools.api.virtualentity.BlockModel;
import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider;
import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider.VisualProfile;
import eu.pb4.farmersdelightpatch.impl.config.VisualResourceConfig;
import eu.pb4.polymer.blocks.api.BlockModelType;
import eu.pb4.polymer.blocks.api.PolymerBlockResourceUtils;
import eu.pb4.polymer.blocks.api.PolymerTexturedBlock;
import eu.pb4.polymer.virtualentity.api.ElementHolder;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import org.jetbrains.annotations.Nullable;

import java.util.function.BiFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public record BaseFactoryBlock(BlockState clientState, BlockState vanillaState, boolean tick,
                               BiFunction<BlockState, BlockPos, BlockModel> modelFunction)
        implements FactoryBlock, PolymerTexturedBlock, BSMMParticleBlock {
    public static final BaseFactoryBlock BARRIER = new BaseFactoryBlock(
            Blocks.BARRIER.defaultBlockState(), Blocks.COBBLESTONE.defaultBlockState(),
            false, BlockStateModel::longRange);
    public static final BaseFactoryBlock TOP_TRAPDOOR = new BaseFactoryBlock(
            PolymerBlockResourceUtils.requestEmpty(BlockModelType.TRAPDOOR_TOP),
            Blocks.OAK_TRAPDOOR.defaultBlockState(), false, BlockStateModel::longRange);
    public static final BaseFactoryBlock BOTTOM_TRAPDOOR = new BaseFactoryBlock(
            PolymerBlockResourceUtils.requestEmpty(BlockModelType.TRAPDOOR_BOTTOM),
            Blocks.OAK_TRAPDOOR.defaultBlockState(), false, BlockStateModel::longRange);
    public static final BaseFactoryBlock VINE = new BaseFactoryBlock(
            PolymerBlockResourceUtils.requestEmpty(BlockModelType.VINES),
            Blocks.VINE.defaultBlockState(), false, BlockStateModel::midRange);
    public static final BaseFactoryBlock SAPLING = new BaseFactoryBlock(
            PolymerBlockResourceUtils.requestEmpty(BlockModelType.PLANT),
            Blocks.OAK_SAPLING.defaultBlockState(), false, BlockStateModel::midRange);
    public static final BaseFactoryBlock KELP = new BaseFactoryBlock(
            PolymerBlockResourceUtils.requestEmpty(BlockModelType.KELP),
            Blocks.KELP.defaultBlockState(), false, BlockStateModel::midRange);
    public static final BaseFactoryBlock TRIPWIRE = new BaseFactoryBlock(
            PolymerBlockResourceUtils.requestEmpty(BlockModelType.TRIPWIRE),
            Blocks.TRIPWIRE.defaultBlockState(), false, BlockStateModel::midRange);
    public static final BaseFactoryBlock TRIPWIRE_FLAT = new BaseFactoryBlock(
            PolymerBlockResourceUtils.requestEmpty(BlockModelType.TRIPWIRE_FLAT),
            Blocks.TRIPWIRE.defaultBlockState(), false, BlockStateModel::midRange);

    @Override
    public BlockState getPolymerBlockState(BlockState state, PacketContext context) {
        VisualProfile profile = ClientVisualProfileProvider.getVisualProfile(context);
        if (ClientVisualProfileProvider.hasNativeBlockCompatibility(context) && !state.hasBlockEntity()) {
            return state;
        }
        if (profile == VisualProfile.NATIVE || profile == VisualProfile.LOCAL_ASSETS) {
            return vanillaState.withPropertiesOf(state);
        }

        Identifier id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        boolean pack = profile == VisualProfile.POLYMER_PACK;
        boolean modelEnabled = VisualResourceConfig.isBlockModelEnabled(id, profile, pack);
        BlockState base = pack && modelEnabled ? clientState : vanillaState;
        return VisualResourceConfig.blockReplacement(id, profile, state, base);
    }

    @Override
    public BlockState getPolymerBreakEventBlockState(BlockState state, PacketContext context) {
        // Break particles must use the same client-safe state as the visible block.
        return getPolymerBlockState(state, context);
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
