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
import org.jetbrains.annotations.Nullable;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;

import java.util.function.BiFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.BarrierBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;

public record WaterloggableFactoryBlock(BlockState clientState, BlockState waterloggedClientState,
                                        BlockState vanillaState, BlockState waterloggedVanillaState,
                                        boolean tick,
                                        BiFunction<BlockState, BlockPos, BlockModel> modelFunction)
        implements FactoryBlock, PolymerTexturedBlock, BSMMParticleBlock {
    private static final BlockState VANILLA_TRAPDOOR = Blocks.OAK_TRAPDOOR.defaultBlockState();
    private static final BlockState VANILLA_WATERLOGGED_TRAPDOOR =
            VANILLA_TRAPDOOR.setValue(TrapDoorBlock.WATERLOGGED, true);

    public static final WaterloggableFactoryBlock BARRIER = new WaterloggableFactoryBlock(
            Blocks.BARRIER.defaultBlockState(),
            Blocks.BARRIER.defaultBlockState().setValue(BarrierBlock.WATERLOGGED, true),
            Blocks.COBBLESTONE.defaultBlockState(), Blocks.COBBLESTONE.defaultBlockState(),
            false, BlockStateModel::midRange);

    public static final WaterloggableFactoryBlock TOP_TRAPDOOR = new WaterloggableFactoryBlock(
            PolymerBlockResourceUtils.requestEmpty(BlockModelType.TRAPDOOR_TOP),
            PolymerBlockResourceUtils.requestEmpty(BlockModelType.TRAPDOOR_TOP_WATERLOGGED),
            VANILLA_TRAPDOOR, VANILLA_WATERLOGGED_TRAPDOOR,
            false, BlockStateModel::midRange);

    public static final WaterloggableFactoryBlock BOTTOM_TRAPDOOR = new WaterloggableFactoryBlock(
            PolymerBlockResourceUtils.requestEmpty(BlockModelType.TRAPDOOR_BOTTOM),
            PolymerBlockResourceUtils.requestEmpty(BlockModelType.TRAPDOOR_BOTTOM_WATERLOGGED),
            VANILLA_TRAPDOOR, VANILLA_WATERLOGGED_TRAPDOOR,
            false, BlockStateModel::midRange);

    public static final WaterloggableFactoryBlock PLANT = new WaterloggableFactoryBlock(
            PolymerBlockResourceUtils.requestEmpty(BlockModelType.PLANT),
            PolymerBlockResourceUtils.requestEmpty(BlockModelType.KELP),
            Blocks.FERN.defaultBlockState(), Blocks.SEAGRASS.defaultBlockState(),
            false, BlockStateModel::midRange);

    public static final WaterloggableFactoryBlock CAMPFIRE = new WaterloggableFactoryBlock(
            PolymerBlockResourceUtils.requestEmpty(BlockModelType.CAMPFIRE),
            PolymerBlockResourceUtils.requestEmpty(BlockModelType.CAMPFIRE_WATERLOGGED),
            Blocks.CAMPFIRE.defaultBlockState(), Blocks.CAMPFIRE.defaultBlockState(),
            false, BlockStateModel::midRange);

    @Override
    public BlockState getPolymerBlockState(BlockState state, PacketContext context) {
        VisualProfile profile = ClientVisualProfileProvider.getVisualProfile(context);
        boolean waterlogged = state.getFluidState().is(FluidTags.WATER);
        if (ClientVisualProfileProvider.hasNativeBlockCompatibility(context) && !state.hasBlockEntity()) {
            return state;
        }
        if (profile == VisualProfile.NATIVE || profile == VisualProfile.LOCAL_ASSETS) {
            BlockState fallback = waterlogged ? waterloggedVanillaState : vanillaState;
            return fallback.withPropertiesOf(state);
        }

        Identifier id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        boolean pack = profile == VisualProfile.POLYMER_PACK;
        boolean modelEnabled = VisualResourceConfig.isBlockModelEnabled(id, profile, pack);

        BlockState base;
        if (pack && modelEnabled) {
            base = waterlogged ? waterloggedClientState : clientState;
        } else {
            base = waterlogged ? waterloggedVanillaState : vanillaState;
        }
        return VisualResourceConfig.blockReplacement(id, profile, state, base);
    }

    @Override
    public BlockState getPolymerBreakEventBlockState(BlockState state, PacketContext context) {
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
