package eu.pb4.farmersdelightpatch.impl.block;

import eu.pb4.factorytools.api.block.FactoryBlock;
import eu.pb4.factorytools.api.block.model.generic.BlockStateModel;
import eu.pb4.factorytools.api.block.model.generic.BlockStateModelManager;
import eu.pb4.farmersdelightpatch.impl.FarmersDelightPolymerPatch;
import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider;
import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider.VisualProfile;
import eu.pb4.polymer.blocks.api.PolymerTexturedBlock;
import eu.pb4.polymer.virtualentity.api.ElementHolder;
import eu.pb4.polymer.virtualentity.api.elements.ItemDisplayElement;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import vectorwing.farmersdelight.common.block.FeastBlock;
import vectorwing.farmersdelight.common.block.PieBlock;

import java.util.Set;

/**
 * Client representation for Farmer's Delight feast and pie blocks.
 *
 * <p>Both pack and packless clients receive a real vanilla cake state. The
 * bite count follows the source block's servings/bites so the vanilla outline,
 * collision and client-predicted mining remain aligned with the source food.
 * Pack clients additionally receive the original Farmer's Delight blockstate
 * model as a per-block visual display; packless clients see only the cake.</p>
 *
 * <p>The vanilla cake carrier keeps the matching 0.5F destroy strength. The
 * visual display does not control mining or particles. For the ordinary
 * destruction event, a separate Polymer-reserved state carries the original
 * Farmer's Delight block model solely as the particle source. No vanilla cake
 * or candle-cake model/particle resource is rewritten.</p>
 */
public final class CakeFoodFactoryBlock implements FactoryBlock, PolymerTexturedBlock, PolymerSafeBreakParticles {
    private static final Set<String> SUPPORTED = Set.of(
            "roast_chicken_block",
            "stuffed_pumpkin_block",
            "honey_glazed_ham_block",
            "shepherds_pie_block",
            "gleaming_salad_block",
            "rice_roll_medley_block",
            "sweet_berry_cheesecake",
            "chocolate_pie"
    );

    private final Block sourceBlock;
    private final Identifier sourceId;

    private CakeFoodFactoryBlock(Block sourceBlock, Identifier sourceId) {
        this.sourceBlock = sourceBlock;
        this.sourceId = sourceId;
    }

    public static boolean supports(String path) {
        return SUPPORTED.contains(path);
    }

    public static CakeFoodFactoryBlock create(Block sourceBlock, Identifier sourceId) {
        if (!supports(sourceId.getPath())) {
            throw new IllegalArgumentException("Unsupported Farmer's Delight cake-style block " + sourceId);
        }
        return new CakeFoodFactoryBlock(sourceBlock, sourceId);
    }

    @Override
    public BlockState getPolymerBlockState(BlockState state, PacketContext context) {
        if (ClientVisualProfileProvider.hasNativeBlockCompatibility(context)) {
            return state;
        }
        return cakeState(state);
    }

    /**
     * Preserves the real vanilla cake model/shape for block placement and
     * mining. Only the destroy event is mapped to a reserved state whose model
     * contains the Farmer's Delight particle sprite.
     */
    @Override
    public BlockState getPolymerBreakEventBlockState(BlockState state, PacketContext context) {
        if (ClientVisualProfileProvider.hasNativeBlockCompatibility(context)) {
            return state;
        }

        if (ClientVisualProfileProvider.usesPolymerPack(context)) {
            BlockState particleCarrier = ClientBlockModelCarrierRegistry.get(state);
            if (particleCarrier != null) {
                return PolymerBreakEventCarrierGuard.mark(particleCarrier);
            }

            FarmersDelightPolymerPatch.LOGGER.warn(
                    "No reserved particle model carrier was allocated for {}; using vanilla cake particles",
                    state);
        }

        return cakeState(state);
    }

    private static BlockState cakeState(BlockState sourceState) {
        int bites = 0;

        if (sourceState.getBlock() instanceof PieBlock) {
            int sourceBites = sourceState.getValue(PieBlock.BITES);
            bites = Math.round(sourceBites * (CakeBlock.BITES.getPossibleValues().size() - 1) / 3.0f);
        } else if (sourceState.getBlock() instanceof FeastBlock feast) {
            var servingsProperty = feast.getServingsProperty();
            int maxServings = Math.max(1, feast.getMaxServings());
            int servings = sourceState.getValue(servingsProperty);
            int eaten = Math.max(0, maxServings - servings);
            bites = Math.round(eaten * (CakeBlock.BITES.getPossibleValues().size() - 1) / (float) maxServings);
        }

        bites = Math.max(0, Math.min(CakeBlock.BITES.getPossibleValues().size() - 1, bites));
        return Blocks.CAKE.defaultBlockState().setValue(CakeBlock.BITES, bites);
    }

    @Override
    public @Nullable ElementHolder createElementHolder(ServerLevel world, BlockPos pos,
                                                        BlockState initialBlockState) {
        // Polymer invokes this while LevelChunk is being constructed. The
        // provided state comes directly from that chunk section; querying the
        // ServerLevel here could recursively request the chunk before it is
        // registered and stall chunk loading.
        BlockState sourceState = initialBlockState;

        if (sourceState.getBlock() != sourceBlock) {
            FarmersDelightPolymerPatch.LOGGER.warn(
                    "Could not resolve the source block state for food model {} at {}; received {}",
                    sourceId, pos, sourceState);
            return null;
        }

        if (BlockStateModelManager.get(sourceState).isEmpty()) {
            BlockState defaultState = sourceBlock.defaultBlockState();
            if (!BlockStateModelManager.get(defaultState).isEmpty()) {
                FarmersDelightPolymerPatch.LOGGER.warn(
                        "No blockstate model variant was parsed for {} at {}; using its default model as a visual fallback",
                        sourceId, sourceState);
                sourceState = defaultState;
            } else {
                FarmersDelightPolymerPatch.LOGGER.error(
                        "No Farmer's Delight blockstate model was parsed for {}. The Polymer-pack client would otherwise see only the vanilla cake carrier.",
                        sourceId);
                return null;
            }
        }

        return new PackOnlyBlockStateModel(sourceState, pos);
    }

    private static final class PackOnlyBlockStateModel extends BlockStateModel {
        private PackOnlyBlockStateModel(BlockState state, BlockPos pos) {
            super(state, pos, 100.0f);
        }

        @Override
        public boolean startWatching(ServerGamePacketListenerImpl player) {
            // The cake state is the visible carrier for packless/vanilla users.
            // Only successfully loaded Polymer-pack clients get the FD model.
            VisualProfile profile = ClientVisualProfileProvider.getVisualProfile(player.getPlayer());
            if (profile != VisualProfile.POLYMER_PACK && profile != VisualProfile.LOCAL_ASSETS) {
                return false;
            }
            return super.startWatching(player);
        }

        @Override
        protected void setupElement(ItemDisplayElement element, int index, BlockPos pos) {
            // Slight overscale avoids z-fighting with the cake while preserving
            // the original model's orientation, rotation and display transform.
            element.setScale(new Vector3f(1.01f));
            element.setViewRange(100.0f);
        }
    }
}
