package eu.pb4.farmersdelightpatch.impl.block;

import eu.pb4.factorytools.api.block.FactoryBlock;
import eu.pb4.factorytools.api.block.model.generic.BlockStateModelManager;
import eu.pb4.factorytools.api.block.model.generic.BlockStateModelManager.ModelData;
import eu.pb4.farmersdelightpatch.impl.FarmersDelightPolymerPatch;
import eu.pb4.polymer.blocks.api.BlockModelType;
import eu.pb4.polymer.blocks.api.MultiPolymerBlockModel;
import eu.pb4.polymer.blocks.api.PolymerBlockModel;
import eu.pb4.polymer.blocks.api.PolymerBlockResourceUtils;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import eu.pb4.polymer.resourcepack.api.PolymerResourcePackUtils;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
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
    private static final Map<net.minecraft.world.level.block.Block, Map<BlockState, BlockState>> STATES =
            new IdentityHashMap<>();
    private static final Map<ModelKey, BlockState> ALLOCATED = new HashMap<>();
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

        Map<BlockState, BlockState> byState = new IdentityHashMap<>();
        BlockModelType preferredType = preferredType(adapter, block.defaultBlockState());
        int registered = 0;
        int missing = 0;

        for (BlockState sourceState : block.getStateDefinition().getPossibleStates()) {
            List<PolymerBlockModel[]> modelLayers = getModelLayers(sourceState);
            if (modelLayers.isEmpty()) {
                missing++;
                continue;
            }

            BlockModelType type = preferredType(adapter, sourceState);
            if (type == null) {
                type = preferredType;
            }
            if (type == null) {
                type = BlockModelType.FULL_BLOCK;
            }

            BlockState clientState = allocateCompatible(type, modelLayers);
            if (clientState == null) {
                missing++;
                continue;
            }
            byState.put(sourceState, clientState);
            registered++;
        }

        STATES.put(block, Map.copyOf(byState));
        if (registered == 0) {
            FarmersDelightPolymerPatch.LOGGER.warn(
                    "No native Polymer block-model states could be allocated for {}; clients will use their configured vanilla fallback",
                    id);
        } else if (missing > 0) {
            FarmersDelightPolymerPatch.LOGGER.warn(
                    "Allocated {}/{} native block-model states for {}; {} states have no carrier and will use their configured vanilla fallback",
                    registered, block.getStateDefinition().getPossibleStates().size(), id, missing);
        } else {
            FarmersDelightPolymerPatch.LOGGER.debug(
                    "Allocated {} native vanilla block-model states for {}", registered, id);
        }
    }

    @Nullable
    public static BlockState get(BlockState state) {
        Map<BlockState, BlockState> byState = STATES.get(state.getBlock());
        return byState == null ? null : byState.get(state);
    }

    @Nullable
    private static BlockState allocateCompatible(BlockModelType preferred,
                                                 List<PolymerBlockModel[]> modelLayers) {
        for (BlockModelType candidate : compatiblePools(preferred)) {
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

    private static List<BlockModelType> compatiblePools(BlockModelType preferred) {
        if (preferred == BlockModelType.FULL_BLOCK) {
            // All these vanilla carriers have full-cube collision. The exact
            // source model still comes from the resource-pack blockstate entry.
            return List.of(BlockModelType.FULL_BLOCK, BlockModelType.LEAVES,
                    BlockModelType.BIOME_COLORED_LEAVES, BlockModelType.SCULK_SENSOR,
                    BlockModelType.SCULK_SENSOR_ACTIVE,
                    BlockModelType.SCULK_SENSOR_WATERLOGGED,
                    BlockModelType.SCULK_SENSOR_ACTIVE_WATERLOGGED);
        }
        if (preferred == BlockModelType.PLANT) {
            return List.of(BlockModelType.PLANT, BlockModelType.BIOME_PLANT,
                    BlockModelType.PROPAGULE, BlockModelType.PROPAGULE_WATERLOGGED,
                    BlockModelType.VINES, BlockModelType.KELP);
        }
        if (preferred == BlockModelType.KELP) {
            return List.of(BlockModelType.KELP, BlockModelType.PLANT,
                    BlockModelType.BIOME_PLANT, BlockModelType.VINES);
        }
        if (preferred == BlockModelType.VINES) {
            return List.of(BlockModelType.VINES, BlockModelType.BIOME_PLANT,
                    BlockModelType.PLANT, BlockModelType.KELP);
        }
        return List.of(preferred);
    }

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
        if (adapter instanceof BaseFactoryBlock base) {
            return PolymerModelStatePool.typeOf(base.clientState(), BlockModelType.FULL_BLOCK);
        }
        if (adapter instanceof WaterloggableFactoryBlock waterloggable) {
            BlockState host = sourceState.hasProperty(BlockStateProperties.WATERLOGGED)
                    && sourceState.getValue(BlockStateProperties.WATERLOGGED)
                    ? waterloggable.waterloggedClientState()
                    : waterloggable.clientState();
            return PolymerModelStatePool.typeOf(host, BlockModelType.FULL_BLOCK);
        }
        if (adapter instanceof MapPolymerBlock mapped) {
            return PolymerModelStatePool.typeOf(mapped.map().get(sourceState), BlockModelType.FULL_BLOCK);
        }
        if (adapter instanceof PolymerFenceGateBlock gate) {
            BlockState host = sourceState.getValue(net.minecraft.world.level.block.FenceGateBlock.OPEN)
                    ? gate.open().get(sourceState.getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING))
                    : gate.closed().get(sourceState.getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING));
            return PolymerModelStatePool.typeOf(host, BlockModelType.FULL_BLOCK);
        }
        if (adapter instanceof StateCopyFactoryBlock) {
            // Signs have no collision; the plant pool is the closest vanilla carrier.
            return BlockModelType.PLANT;
        }
        return BlockModelType.FULL_BLOCK;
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
