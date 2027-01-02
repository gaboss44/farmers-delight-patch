package eu.pb4.farmersdelightpatch.impl.block;

import eu.pb4.factorytools.api.block.FactoryBlock;
import eu.pb4.factorytools.api.block.model.generic.BlockStateModelManager;
import eu.pb4.factorytools.api.block.model.generic.BlockStateModelManager.ModelData;
import eu.pb4.farmersdelightpatch.impl.FarmersDelightPolymerPatch;
import eu.pb4.farmersdelightpatch.impl.compat.VanillaProxyFallbacks;
import eu.pb4.polymer.blocks.api.BlockModelType;
import eu.pb4.polymer.blocks.api.MultiPolymerBlockModel;
import eu.pb4.polymer.blocks.api.PolymerBlockModel;
import eu.pb4.polymer.blocks.api.PolymerBlockResourceUtils;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import eu.pb4.polymer.resourcepack.api.PolymerResourcePackUtils;
import vectorwing.farmersdelight.common.block.state.CanvasSign;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.Property;
import eu.pb4.polymer.common.api.PolymerCommonUtils;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import java.util.*;
import java.util.concurrent.CountDownLatch;

/**
 * Allocates actual vanilla BlockStates whose resource-pack blockstate variants
 * point directly at Farmer's Delight block models. No ItemDisplay or other
 * virtual entity is required for the static block model.
 */
public final class ClientBlockModelCarrierRegistry {
    private static final float MAX_ACCEPTED_HARDNESS_INCREASE = 0.5f;

    private static final Map<net.minecraft.world.level.block.Block, Map<BlockState, BlockState>> STATES =
            new IdentityHashMap<>();
    private static final Set<net.minecraft.world.level.block.Block> COMPLETE_BAKED_BLOCKS =
            Collections.newSetFromMap(new IdentityHashMap<>());
    private static final Map<ModelKey, BlockState> ALLOCATED = new HashMap<>();
    private static final Map<MiningPair, Boolean> MINING_MISMATCH_CACHE = new HashMap<>();
    private static final List<PendingRegistration> PENDING = new ArrayList<>();
    private static final Set<net.minecraft.world.level.block.Block> PENDING_BLOCKS =
            Collections.newSetFromMap(new IdentityHashMap<>());
    private static boolean startupListenerRegistered;
    private static boolean registryComponentsBound;
    private static final CountDownLatch REGISTRY_READY = new CountDownLatch(1);

    private ClientBlockModelCarrierRegistry() {
    }

    /**
     * Defers model extraction until the server lifecycle has completed registry bootstrap.
     * FactoryTools stores model references in LazyItemStacks, and materializing those stacks
     * during Farmer's Delight's block registration touches Item components before they are bound.
     */
    public static synchronized void register(net.minecraft.world.level.block.Block block, Identifier id,
                                              FactoryBlock adapter) {
        if (STATES.containsKey(block) || PENDING_BLOCKS.contains(block)) {
            return;
        }

        PendingRegistration registration = new PendingRegistration(block, id, adapter);
        if (registryComponentsBound) {
            registerNow(registration);
            return;
        }

        PENDING.add(registration);
        PENDING_BLOCKS.add(block);
        if (!startupListenerRegistered) {
            startupListenerRegistered = true;

            // The resource pack may be generated on Polymer's IO worker before the
            // first server tick (including AutoHost's setup_early mode). Hold the
            // resource-pack build at its initialization event until server registries
            // and Item components are fully bound and all carrier states are reserved.
            ServerLifecycleEvents.SERVER_STARTED.register(server -> {
                try {
                    initializePending();
                } finally {
                    REGISTRY_READY.countDown();
                }
            });
            PolymerResourcePackUtils.RESOURCE_PACK_INITIALIZED_EVENT.register(
                    ClientBlockModelCarrierRegistry::awaitRegistryReady);
        }
    }

    private static synchronized void initializePending() {
        registryComponentsBound = true;
        if (PENDING.isEmpty()) {
            return;
        }

        List<PendingRegistration> registrations = List.copyOf(PENDING);
        PENDING.clear();
        PENDING_BLOCKS.clear();
        for (PendingRegistration registration : registrations) {
            registerNow(registration);
        }

        FarmersDelightPolymerPatch.LOGGER.info(
                "Initialized vanilla block-model carriers for {} Farmer's Delight blocks after registry bootstrap",
                registrations.size());
    }

    private static void awaitRegistryReady() {
        if (REGISTRY_READY.getCount() == 0) {
            return;
        }

        try {
            REGISTRY_READY.await();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(
                    "Interrupted while waiting for Farmer's Delight block-model carriers to be registered",
                    exception);
        }
    }

    private static void registerNow(PendingRegistration registration) {
        net.minecraft.world.level.block.Block block = registration.block();
        Identifier id = registration.id();
        FactoryBlock adapter = registration.adapter();

        // CanvasSign uses real vanilla sign states plus a separate texture
        // layer. It must not consume PLANT/VINES/TRIPWIRE model carriers.
        // Resolve its mining fallback only after registry bootstrap, when tags
        // are bound; doing this in register() runs during ModBlocks class init.
        if (block instanceof CanvasSign) {
            for (BlockState sourceState : block.getStateDefinition().getPossibleStates()) {
                cacheMiningMismatch(sourceState, VanillaProxyFallbacks.state(sourceState));
            }
            STATES.put(block, Map.of());
            return;
        }

        Map<BlockState, BlockState> byState = new IdentityHashMap<>();
        BlockModelType preferredType = preferredType(adapter, block.defaultBlockState());
        int registered = 0;
        int missingModel = 0;
        int missingCarrier = 0;
        int serverMiningRequired = 0;

        for (BlockState sourceState : block.getStateDefinition().getPossibleStates()) {
            // The no-pack vanilla fallback uses this physical carrier. Cache
            // any mining mismatch at startup instead of recalculating it per tick.
            cacheMiningMismatch(sourceState, VanillaProxyFallbacks.state(sourceState));

            List<PolymerBlockModel[]> modelLayers = getModelLayers(sourceState);
            if (modelLayers.isEmpty()) {
                missingModel++;
                continue;
            }

            BlockModelType type = preferredType(adapter, sourceState);
            if (type == null) {
                type = preferredType;
            }
            if (type == null) {
                type = BlockModelType.FULL_BLOCK;
            }

            BlockState clientState = allocateCompatible(sourceState, type, modelLayers);
            if (clientState == null) {
                missingCarrier++;
                continue;
            }
            byState.put(sourceState, clientState);
            if (cacheMiningMismatch(sourceState, clientState)) {
                serverMiningRequired++;
            }
            registered++;
        }

        STATES.put(block, Map.copyOf(byState));
        // Switch per block, not per state. Otherwise a block that exhausted
        // its carrier pool halfway through its state definition could mix baked
        // states with virtual display fallbacks and duplicate/miss its model.
        if (registered > 0 && missingCarrier == 0 && missingModel == 0) {
            COMPLETE_BAKED_BLOCKS.add(block);
        } else {
            COMPLETE_BAKED_BLOCKS.remove(block);
        }
        if (registered == 0) {
            FarmersDelightPolymerPatch.LOGGER.warn(
                    "No native Polymer block-model states could be allocated for {}; clients will use their configured vanilla fallback",
                    id);
        } else if (missingModel > 0 || missingCarrier > 0) {
            FarmersDelightPolymerPatch.LOGGER.warn(
                    "Allocated {}/{} native block-model states for {}; {} states had no source model and {} could not obtain a compatible carrier",
                    registered, block.getStateDefinition().getPossibleStates().size(), id,
                    missingModel, missingCarrier);
        } else {
            FarmersDelightPolymerPatch.LOGGER.debug(
                    "Allocated {} native vanilla block-model states for {} ({} require server-authoritative mining)",
                    registered, id, serverMiningRequired);
        }
    }

    @Nullable
    public static BlockState get(BlockState state) {
        net.minecraft.world.level.block.Block block = state.getBlock();
        if (!COMPLETE_BAKED_BLOCKS.contains(block)) {
            return null;
        }
        Map<BlockState, BlockState> byState = STATES.get(block);
        return byState == null ? null : byState.get(state);
    }

    public static boolean hasCompleteBakedMapping(net.minecraft.world.level.block.Block block) {
        return COMPLETE_BAKED_BLOCKS.contains(block);
    }

    /**
     * Returns whether the exact state sent to this player changes the source
     * block's mining rate or vanilla tool-category behavior. Common baked and
     * packless pairs are precomputed during registration; special adapters such
     * as cake may add one immutable pair on first use.
     */
    public static boolean requiresServerMining(BlockState sourceState, BlockState carrierState) {
        return MINING_MISMATCH_CACHE.computeIfAbsent(
                new MiningPair(sourceState, carrierState),
                ignored -> hasMiningBehaviorMismatch(sourceState, carrierState));
    }

    private static boolean cacheMiningMismatch(BlockState sourceState, BlockState carrierState) {
        return requiresServerMining(sourceState, carrierState);
    }

    private static boolean hasMiningBehaviorMismatch(BlockState sourceState, BlockState carrierState) {
        var world = PolymerCommonUtils.getFakeWorld();
        var pos = net.minecraft.core.BlockPos.ZERO;

        float sourceHardness = sourceState.getDestroySpeed(world, pos);
        float carrierHardness = carrierState.getDestroySpeed(world, pos);

        // A carrier up to 0.5 hardness units harder is an acceptable vanilla
        // approximation. A softer carrier would break too early; a much harder
        // carrier would make it noticeably slower. Either difference uses the
        // authoritative server stage, as do mismatched tool requirements/tags.
        boolean unbreakableMismatch = (sourceHardness < 0) != (carrierHardness < 0);
        boolean fasterThanSource = sourceHardness >= 0 && carrierHardness >= 0
                && carrierHardness < sourceHardness;
        boolean muchSlowerThanSource = sourceHardness >= 0 && carrierHardness >= 0
                && carrierHardness > sourceHardness + MAX_ACCEPTED_HARDNESS_INCREASE;

        return unbreakableMismatch || fasterThanSource || muchSlowerThanSource
                || sourceState.requiresCorrectToolForDrops() != carrierState.requiresCorrectToolForDrops()
                || !sameMiningTags(sourceState, carrierState);
    }

    private record MiningPair(BlockState source, BlockState carrier) {
    }

    private static boolean sameMiningTags(BlockState first, BlockState second) {
        return first.is(BlockTags.MINEABLE_WITH_AXE) == second.is(BlockTags.MINEABLE_WITH_AXE)
                && first.is(BlockTags.MINEABLE_WITH_HOE) == second.is(BlockTags.MINEABLE_WITH_HOE)
                && first.is(BlockTags.MINEABLE_WITH_PICKAXE) == second.is(BlockTags.MINEABLE_WITH_PICKAXE)
                && first.is(BlockTags.MINEABLE_WITH_SHOVEL) == second.is(BlockTags.MINEABLE_WITH_SHOVEL);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    @Nullable
    private static BlockState allocateCompatible(BlockState sourceState, BlockModelType preferred,
                                                 List<PolymerBlockModel[]> modelLayers) {
        for (BlockModelType candidate : compatiblePools(preferred, sourceState)) {
            ModelKey key = new ModelKey(candidate, modelLayers);
            BlockState cached = ALLOCATED.get(key);
            if (cached != null) {
                return cached;
            }

            BlockState allocated = allocate(candidate, modelLayers);
            if (allocated != null) {
                ALLOCATED.put(key, allocated);
                return allocated;
            }
        }
        return null;
    }

    private static List<BlockModelType> compatiblePools(BlockModelType preferred, BlockState sourceState) {
        if (preferred == BlockModelType.HEAD) {
            // Cooking Pot intentionally uses a skull-shaped carrier for Polymer's
            // textured-head hook. Keep that adapter-specific outline, but still
            // require every candidate to preserve the source's no-occlusion flag.
            return hardnessOrdered(sourceState, preferred, PARTIAL_DRY_POOLS, true);
        }
        if (preferred == BlockModelType.FULL_BLOCK) {
            // Partial source models must never consume opaque carriers: doing so
            // makes adjacent opaque blocks cull faces as if the FD block were a
            // full cube. Keep this candidate family restricted to full-cube pools.
            return hardnessOrdered(sourceState, preferred, List.of(
                    BlockModelType.FULL_BLOCK, BlockModelType.LEAVES,
                    BlockModelType.BIOME_COLORED_LEAVES, BlockModelType.SCULK_SENSOR,
                    BlockModelType.SCULK_SENSOR_ACTIVE,
                    BlockModelType.SCULK_SENSOR_WATERLOGGED,
                    BlockModelType.SCULK_SENSOR_ACTIVE_WATERLOGGED), false);
        }

        if (preferred.name().endsWith("_WATERLOGGED")) {
            return hardnessOrdered(sourceState, preferred, WATERLOGGED_PARTIAL_POOLS, false);
        }
        if (PARTIAL_DRY_POOLS.contains(preferred)) {
            return hardnessOrdered(sourceState, preferred, PARTIAL_DRY_POOLS, false);
        }
        return hardnessOrdered(sourceState, preferred, List.of(preferred), false);
    }

    /**
     * Rank only within Polymer's existing geometric pool family. A partial FD
     * block can therefore never fall back to a full opaque carrier. Among
     * same-culling candidates, prefer an equal-or-harder vanilla destroy speed,
     * then the smallest hardness difference.
     */
    private static List<BlockModelType> hardnessOrdered(BlockState sourceState, BlockModelType preferred,
                                                        List<BlockModelType> pools, boolean allowSpecialOutline) {
        var world = PolymerCommonUtils.getFakeWorld();
        var pos = net.minecraft.core.BlockPos.ZERO;
        boolean sourceFullShape = Block.isShapeFullBlock(sourceState.getShape(world, pos));
        boolean sourceEmptyCollision = sourceState.getCollisionShape(world, pos).isEmpty();
        boolean sourceOccludes = sourceState.canOcclude();

        List<BlockModelType> candidates = new ArrayList<>();
        for (BlockModelType type : pools) {
            BlockState representative = representativeState(type);
            // Unknown pool geometry cannot be proven safe. Do not guess and risk
            // changing neighboring face culling or client collision behavior.
            if (representative == null || representative.canOcclude() != sourceOccludes) {
                continue;
            }

            // Only the dedicated HEAD path is allowed to have a different
            // outline/collision family: Polymer's cooking-pot adapter explicitly
            // models it as a player head. Its occlusion flag must still match.
            if (!allowSpecialOutline) {
                boolean fullShape = Block.isShapeFullBlock(representative.getShape(world, pos));
                boolean emptyCollision = representative.getCollisionShape(world, pos).isEmpty();
                if (fullShape != sourceFullShape || emptyCollision != sourceEmptyCollision) {
                    continue;
                }
            }

            if (!candidates.contains(type)) {
                candidates.add(type);
            }
        }

        // Prefer equal hardness or a slightly harder carrier (up to +0.5).
        // A softer carrier is the last resort because it would visually break
        // sooner; a much harder carrier is also ranked behind a close match.
        // Any carrier outside the accepted interval is handled by the server's
        // cached authoritative mining stage.
        candidates.sort(Comparator
                .comparingInt((BlockModelType type) -> {
                    BlockState representative = representativeState(type);
                    if (hardnessIsSofter(sourceState, representative, world, pos)) return 2;
                    return hardnessIsMuchHarder(sourceState, representative, world, pos) ? 1 : 0;
                })
                .thenComparingDouble(type ->
                        hardnessDifference(sourceState, representativeState(type), world, pos))
                .thenComparingInt(type -> type == preferred ? 0 : 1));
        return List.copyOf(candidates);
    }

    private static boolean hardnessIsSofter(BlockState source, @Nullable BlockState representative,
                                              net.minecraft.world.level.Level world, net.minecraft.core.BlockPos pos) {
        return representative != null
                && representative.getDestroySpeed(world, pos) < source.getDestroySpeed(world, pos);
    }

    private static boolean hardnessIsMuchHarder(BlockState source, @Nullable BlockState representative,
                                                   net.minecraft.world.level.Level world, net.minecraft.core.BlockPos pos) {
        return representative != null
                && representative.getDestroySpeed(world, pos) > source.getDestroySpeed(world, pos) + MAX_ACCEPTED_HARDNESS_INCREASE;
    }

    private static double hardnessDifference(BlockState source, @Nullable BlockState representative,
                                             net.minecraft.world.level.Level world, net.minecraft.core.BlockPos pos) {
        return representative == null ? Double.MAX_VALUE
                : Math.abs(representative.getDestroySpeed(world, pos) - source.getDestroySpeed(world, pos));
    }

    private static BlockState representativeState(BlockModelType type) {
        String name = type.name();
        if (type == BlockModelType.FULL_BLOCK) return Blocks.NOTE_BLOCK.defaultBlockState();
        if (name.startsWith("LEAVES") || name.startsWith("BIOME_COLORED_LEAVES")) return Blocks.OAK_LEAVES.defaultBlockState();
        if (type == BlockModelType.FARMLAND) return Blocks.FARMLAND.defaultBlockState();
        if (type == BlockModelType.VINES) return Blocks.TWISTING_VINES.defaultBlockState();
        if (type == BlockModelType.PLANT) return Blocks.OAK_SAPLING.defaultBlockState();
        if (type == BlockModelType.BIOME_PLANT) return Blocks.SUGAR_CANE.defaultBlockState();
        if (name.startsWith("PROPAGULE")) return Blocks.MANGROVE_PROPAGULE.defaultBlockState();
        if (type == BlockModelType.KELP) return Blocks.KELP.defaultBlockState();
        if (type == BlockModelType.CACTUS) return Blocks.CACTUS.defaultBlockState();
        if (name.startsWith("TRIPWIRE")) return Blocks.TRIPWIRE.defaultBlockState();
        if (type == BlockModelType.PRESSURE_PLATE_ACTIVE) return Blocks.HEAVY_WEIGHTED_PRESSURE_PLATE.defaultBlockState();
        if (type == BlockModelType.HEAD) return Blocks.PLAYER_HEAD.defaultBlockState();
        if (type == BlockModelType.DAYLIGHT_DETECTOR) return Blocks.DAYLIGHT_DETECTOR.defaultBlockState();
        if (name.startsWith("SCULK_SENSOR")) return Blocks.SCULK_SENSOR.defaultBlockState();
        if (name.startsWith("SLAB_")) return Blocks.CUT_COPPER_SLAB.weathering().unaffected().defaultBlockState();
        if (name.startsWith("CAMPFIRE")) return Blocks.CAMPFIRE.defaultBlockState();
        if (name.startsWith("TRAPDOOR_")) return Blocks.IRON_TRAPDOOR.defaultBlockState();
        if (name.startsWith("LIGHTNING_ROD_")) return Blocks.LIGHTNING_ROD.weathering().unaffected().defaultBlockState();
        if (name.startsWith("CHAIN_")) return Blocks.IRON_CHAIN.defaultBlockState();
        if (name.startsWith("LANTERN")) return Blocks.LANTERN.defaultBlockState();
        if (name.startsWith("DOOR_")) return Blocks.IRON_DOOR.defaultBlockState();
        if (name.startsWith("SHELF_")) return Blocks.OAK_SHELF.defaultBlockState();
        if (name.startsWith("SCAFFOLDING_")) return Blocks.SCAFFOLDING.defaultBlockState();
        if (name.startsWith("GATE_")) return Blocks.OAK_FENCE_GATE.defaultBlockState();
        if (name.startsWith("BED_")) return Blocks.BED.red().defaultBlockState();
        if (name.startsWith("BARS_")) return Blocks.COPPER_BARS.weathering().unaffected().defaultBlockState();
        if (name.startsWith("FIRE")) return Blocks.FIRE.defaultBlockState();
        if (name.startsWith("STAIRS_")) return Blocks.CUT_COPPER_STAIRS.weathering().unaffected().defaultBlockState();
        return null;
    }

    private static List<BlockModelType> orderedWithFirst(BlockModelType first, List<BlockModelType> pools) {
        if (pools.getFirst() == first) {
            return pools;
        }
        List<BlockModelType> ordered = new ArrayList<>(pools.size());
        ordered.add(first);
        for (BlockModelType type : pools) {
            if (type != first) {
                ordered.add(type);
            }
        }
        return List.copyOf(ordered);
    }

    /**
     * All these host-state families are non-full and do not occlude a full
     * neighbour face like a solid cube. They provide substantially more capacity
     * for the many distinct feast, plant, sign and workstation models.
     */
    private static final List<BlockModelType> PARTIAL_DRY_POOLS = List.of(
            BlockModelType.CAMPFIRE,
            BlockModelType.TRAPDOOR_BOTTOM, BlockModelType.TRAPDOOR_TOP,
            BlockModelType.TRAPDOOR_NORTH, BlockModelType.TRAPDOOR_EAST,
            BlockModelType.TRAPDOOR_SOUTH, BlockModelType.TRAPDOOR_WEST,
            BlockModelType.SLAB_BOTTOM, BlockModelType.SLAB_TOP,
            BlockModelType.PLANT, BlockModelType.BIOME_PLANT,
            BlockModelType.PROPAGULE, BlockModelType.VINES, BlockModelType.KELP,
            BlockModelType.TRIPWIRE, BlockModelType.TRIPWIRE_FLAT,
            BlockModelType.SHELF_NORTH, BlockModelType.SHELF_EAST,
            BlockModelType.SHELF_SOUTH, BlockModelType.SHELF_WEST,
            BlockModelType.SCAFFOLDING_TOP, BlockModelType.SCAFFOLDING_BOTTOM,
            BlockModelType.BARS_CENTER, BlockModelType.BARS_NORTH,
            BlockModelType.BARS_SOUTH, BlockModelType.BARS_EAST,
            BlockModelType.BARS_WEST, BlockModelType.BARS_NORTH_SOUTH,
            BlockModelType.BARS_NORTH_WEST, BlockModelType.BARS_SOUTH_WEST,
            BlockModelType.BARS_NORTH_SOUTH_WEST, BlockModelType.BARS_NORTH_EAST,
            BlockModelType.BARS_EAST_SOUTH, BlockModelType.BARS_NORTH_EAST_SOUTH,
            BlockModelType.BARS_EAST_WEST, BlockModelType.BARS_NORTH_EAST_WEST,
            BlockModelType.BARS_EAST_SOUTH_WEST, BlockModelType.BARS_NORTH_EAST_SOUTH_WEST,
            BlockModelType.DOOR_NORTH, BlockModelType.DOOR_EAST,
            BlockModelType.DOOR_SOUTH, BlockModelType.DOOR_WEST,
            BlockModelType.LANTERN, BlockModelType.LANTERN_HANGING,
            BlockModelType.CHAIN_X, BlockModelType.CHAIN_Y, BlockModelType.CHAIN_Z,
            BlockModelType.LIGHTNING_ROD_X, BlockModelType.LIGHTNING_ROD_Y,
            BlockModelType.LIGHTNING_ROD_Z,
            BlockModelType.GATE_NORTH_SOUTH, BlockModelType.GATE_NORTH_SOUTH_OPEN,
            BlockModelType.GATE_NORTH_SOUTH_INWALL, BlockModelType.GATE_NORTH_SOUTH_INWALL_OPEN,
            BlockModelType.GATE_EAST_WEST, BlockModelType.GATE_EAST_WEST_OPEN,
            BlockModelType.GATE_EAST_WEST_INWALL, BlockModelType.GATE_EAST_WEST_INWALL_OPEN,
            BlockModelType.STAIRS_NORTH_BOTTOM_STRAIGHT, BlockModelType.STAIRS_NORTH_TOP_STRAIGHT,
            BlockModelType.STAIRS_EAST_BOTTOM_STRAIGHT, BlockModelType.STAIRS_EAST_TOP_STRAIGHT,
            BlockModelType.STAIRS_SOUTH_BOTTOM_STRAIGHT, BlockModelType.STAIRS_SOUTH_TOP_STRAIGHT,
            BlockModelType.STAIRS_WEST_BOTTOM_STRAIGHT, BlockModelType.STAIRS_WEST_TOP_STRAIGHT
    );

    private static final List<BlockModelType> WATERLOGGED_PARTIAL_POOLS = List.of(
            BlockModelType.CAMPFIRE_WATERLOGGED,
            BlockModelType.TRAPDOOR_BOTTOM_WATERLOGGED, BlockModelType.TRAPDOOR_TOP_WATERLOGGED,
            BlockModelType.TRAPDOOR_NORTH_WATERLOGGED, BlockModelType.TRAPDOOR_EAST_WATERLOGGED,
            BlockModelType.TRAPDOOR_SOUTH_WATERLOGGED, BlockModelType.TRAPDOOR_WEST_WATERLOGGED,
            BlockModelType.SLAB_BOTTOM_WATERLOGGED, BlockModelType.SLAB_TOP_WATERLOGGED,
            BlockModelType.SHELF_NORTH_WATERLOGGED, BlockModelType.SHELF_EAST_WATERLOGGED,
            BlockModelType.SHELF_SOUTH_WATERLOGGED, BlockModelType.SHELF_WEST_WATERLOGGED,
            BlockModelType.SCAFFOLDING_TOP_WATERLOGGED, BlockModelType.SCAFFOLDING_BOTTOM_WATERLOGGED,
            BlockModelType.BARS_CENTER_WATERLOGGED, BlockModelType.BARS_NORTH_WATERLOGGED,
            BlockModelType.BARS_SOUTH_WATERLOGGED, BlockModelType.BARS_EAST_WATERLOGGED,
            BlockModelType.BARS_WEST_WATERLOGGED, BlockModelType.BARS_NORTH_SOUTH_WATERLOGGED,
            BlockModelType.BARS_NORTH_WEST_WATERLOGGED, BlockModelType.BARS_SOUTH_WEST_WATERLOGGED,
            BlockModelType.BARS_NORTH_SOUTH_WEST_WATERLOGGED, BlockModelType.BARS_NORTH_EAST_WATERLOGGED,
            BlockModelType.BARS_EAST_SOUTH_WATERLOGGED, BlockModelType.BARS_NORTH_EAST_SOUTH_WATERLOGGED,
            BlockModelType.BARS_EAST_WEST_WATERLOGGED, BlockModelType.BARS_NORTH_EAST_WEST_WATERLOGGED,
            BlockModelType.BARS_EAST_SOUTH_WEST_WATERLOGGED, BlockModelType.BARS_NORTH_EAST_SOUTH_WEST_WATERLOGGED,
            BlockModelType.LANTERN_WATERLOGGED, BlockModelType.LANTERN_HANGING_WATERLOGGED,
            BlockModelType.CHAIN_X_WATERLOGGED, BlockModelType.CHAIN_Y_WATERLOGGED,
            BlockModelType.CHAIN_Z_WATERLOGGED,
            BlockModelType.LIGHTNING_ROD_X_WATERLOGGED, BlockModelType.LIGHTNING_ROD_Y_WATERLOGGED,
            BlockModelType.LIGHTNING_ROD_Z_WATERLOGGED,
            BlockModelType.PROPAGULE_WATERLOGGED
    );

    @Nullable
    private static BlockState allocate(BlockModelType type, List<PolymerBlockModel[]> modelLayers) {
        try {
            // Always use multipart, even for one model. Polymer then preserves all
            // existing vanilla variants for the carrier block and excludes only
            // the specific reserved states we allocate for Farmer's Delight.
            MultiPolymerBlockModel multi = MultiPolymerBlockModel.of();
            for (PolymerBlockModel[] models : modelLayers) {
                multi.with(models);
            }
            return PolymerBlockResourceUtils.requestBlock(type, multi);
        } catch (Throwable exception) {
            FarmersDelightPolymerPatch.LOGGER.warn(
                    "Could not allocate a Polymer model carrier from pool {}", type, exception);
            return null;
        }
    }

    private static List<PolymerBlockModel[]> getModelLayers(BlockState state) {
        List<BlockStateModelManager.ModelGetter> getters = BlockStateModelManager.get(state);
        if (getters.isEmpty()) {
            return List.of();
        }

        List<PolymerBlockModel[]> result = new ArrayList<>(getters.size());
        RandomSource random = RandomSource.create(state.getSeed(net.minecraft.core.BlockPos.ZERO));
        for (BlockStateModelManager.ModelGetter getter : getters) {
            ModelData data;
            try {
                data = getter.getModel(random);
            } catch (Throwable exception) {
                continue;
            }

            var stack = data.lazyStack().get();
            Identifier bridgedModel = stack.get(DataComponents.ITEM_MODEL);
            if (bridgedModel == null) {
                continue;
            }

            String path = bridgedModel.getPath();
            if (path.startsWith("-/")) {
                path = path.substring(2);
            }

            int x;
            int y;
            boolean uvLock = false;
            int uvLockMarker = path.lastIndexOf("_uvlock_");
            if (uvLockMarker >= 0) {
                String[] rotation = path.substring(uvLockMarker + "_uvlock_".length()).split("_", 2);
                if (rotation.length == 2) {
                    try {
                        x = normalizeRotation(Integer.parseInt(rotation[0]));
                        y = normalizeRotation(Integer.parseInt(rotation[1]));
                        path = path.substring(0, uvLockMarker);
                        uvLock = true;
                    } catch (NumberFormatException exception) {
                        Vector3f euler = data.quaternionfc().getEulerAnglesXYZ(new Vector3f());
                        x = normalizeRotation(Math.round((float) Math.toDegrees(euler.x)));
                        y = normalizeRotation(-Math.round((float) Math.toDegrees(euler.y)));
                    }
                } else {
                    Vector3f euler = data.quaternionfc().getEulerAnglesXYZ(new Vector3f());
                    x = normalizeRotation(Math.round((float) Math.toDegrees(euler.x)));
                    y = normalizeRotation(-Math.round((float) Math.toDegrees(euler.y)));
                }
            } else {
                Vector3f euler = data.quaternionfc().getEulerAnglesXYZ(new Vector3f());
                x = normalizeRotation(Math.round((float) Math.toDegrees(euler.x)));
                y = normalizeRotation(-Math.round((float) Math.toDegrees(euler.y)));
            }

            Identifier model = Identifier.fromNamespaceAndPath(bridgedModel.getNamespace(), path);
            int weight = Math.max(1, data.weight());
            result.add(new PolymerBlockModel[]{PolymerBlockModel.of(model, x, y, uvLock, weight)});
        }
        return result;
    }

    private static int normalizeRotation(int value) {
        int normalized = value % 360;
        return normalized < 0 ? normalized + 360 : normalized;
    }

    private static BlockModelType preferredType(FactoryBlock adapter, BlockState sourceState) {
        if (hasBedProperties(sourceState)) {
            return BlockModelType.getBed(
                    sourceState.getValue(HorizontalDirectionalBlock.FACING),
                    sourceState.getValue(BedBlock.PART));
        }
        if (adapter instanceof CookingPotFactoryBlock) {
            // HEAD provides the same vanilla skull block-state family used by
            // PolymerTexturedHeadBlock. Its fake skull block entity supplies an
            // empty skin, so only the resource-pack model is rendered.
            return BlockModelType.HEAD;
        }
        if (adapter instanceof BaseFactoryBlock base) {
            BlockState host = base.clientState();
            if (host.is(Blocks.BARRIER)) {
                return shapeCompatibleType(sourceState);
            }
            return PolymerModelStatePool.typeOf(host, BlockModelType.FULL_BLOCK);
        }
        if (adapter instanceof WaterloggableFactoryBlock waterloggable) {
            boolean isWaterlogged = sourceState.hasProperty(BlockStateProperties.WATERLOGGED)
                    && sourceState.getValue(BlockStateProperties.WATERLOGGED);
            BlockState host = isWaterlogged
                    ? waterloggable.waterloggedClientState()
                    : waterloggable.clientState();
            if (host.is(Blocks.BARRIER)) {
                return shapeCompatibleType(sourceState);
            }
            return PolymerModelStatePool.typeOf(host, BlockModelType.FULL_BLOCK);
        }
        if (adapter instanceof MapPolymerBlock mapped) {
            BlockState host = mapped.map().get(sourceState);
            if (host == null || host.is(Blocks.BARRIER)) {
                return shapeCompatibleType(sourceState);
            }
            return PolymerModelStatePool.typeOf(host, BlockModelType.FULL_BLOCK);
        }
        if (adapter instanceof PolymerFenceGateBlock gate) {
            BlockState host = sourceState.getValue(net.minecraft.world.level.block.FenceGateBlock.OPEN)
                    ? gate.open().get(sourceState.getValue(HorizontalDirectionalBlock.FACING))
                    : gate.closed().get(sourceState.getValue(HorizontalDirectionalBlock.FACING));
            return PolymerModelStatePool.typeOf(host, BlockModelType.FULL_BLOCK);
        }
        if (adapter instanceof StateCopyFactoryBlock) {
            // Signs have no collision; the plant pool is the closest vanilla carrier.
            return BlockModelType.PLANT;
        }
        return shapeCompatibleType(sourceState);
    }

    /**
     * Picks a carrier family based on the server block's actual form, rather than
     * trusting the generic BARRIER proxy. This keeps hollow/partial FD models out
     * of opaque FULL_BLOCK states, while straw beds retain the matching bed
     * orientation and head/foot collision profile.
     */
    private static BlockModelType shapeCompatibleType(BlockState sourceState) {
        if (hasBedProperties(sourceState)) {
            return BlockModelType.getBed(
                    sourceState.getValue(HorizontalDirectionalBlock.FACING),
                    sourceState.getValue(BedBlock.PART));
        }

        var world = PolymerCommonUtils.getFakeWorld();
        var pos = net.minecraft.core.BlockPos.ZERO;
        var outline = sourceState.getShape(world, pos);
        if (Block.isShapeFullBlock(outline)) {
            return BlockModelType.FULL_BLOCK;
        }
        if (sourceState.getCollisionShape(world, pos).isEmpty()) {
            return BlockModelType.PLANT;
        }

        boolean waterlogged = sourceState.hasProperty(BlockStateProperties.WATERLOGGED)
                && sourceState.getValue(BlockStateProperties.WATERLOGGED);
        return waterlogged ? BlockModelType.CAMPFIRE_WATERLOGGED : BlockModelType.CAMPFIRE;
    }

    private static boolean hasBedProperties(BlockState state) {
        // StrawBedBlock is a vanilla block class with the same facing/part state
        // contract as BedBlock. Test the properties rather than requiring a
        // concrete BedBlock subclass so its state always gets a bed-shaped pool.
        return state.hasProperty(BedBlock.PART)
                && state.hasProperty(HorizontalDirectionalBlock.FACING);
    }

    private record PendingRegistration(net.minecraft.world.level.block.Block block, Identifier id, FactoryBlock adapter) {}

    private record ModelKey(BlockModelType type, List<PolymerBlockModel[]> layers) {
        private ModelKey {
            List<PolymerBlockModel[]> copy = new ArrayList<>(layers.size());
            for (PolymerBlockModel[] layer : layers) {
                copy.add(layer.clone());
            }
            layers = List.copyOf(copy);
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof ModelKey key) || type != key.type || layers.size() != key.layers.size()) {
                return false;
            }
            for (int i = 0; i < layers.size(); i++) {
                if (!Arrays.equals(layers.get(i), key.layers.get(i))) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public int hashCode() {
            int result = type.hashCode();
            for (PolymerBlockModel[] layer : layers) {
                result = 31 * result + Arrays.hashCode(layer);
            }
            return result;
        }
    }
}
