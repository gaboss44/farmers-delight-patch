package eu.pb4.farmersdelightpatch.impl.block;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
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

import java.nio.charset.StandardCharsets;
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
    private static final Map<String, JsonArray> RED_BED_VARIANTS = new TreeMap<>();
    private static final List<PendingRegistration> PENDING = new ArrayList<>();
    private static final Set<net.minecraft.world.level.block.Block> PENDING_BLOCKS =
            Collections.newSetFromMap(new IdentityHashMap<>());
    private static boolean startupListenerRegistered;
    private static boolean registryComponentsBound;
    private static boolean redBedPackPatcherRegistered;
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

        if (adapter instanceof StrawBedFactoryBlock) {
            registerRedBedPackPatcher();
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
        int missingModel = 0;
        int missingCarrier = 0;

        for (BlockState sourceState : block.getStateDefinition().getPossibleStates()) {
            List<PolymerBlockModel[]> modelLayers = getModelLayers(sourceState);
            if (modelLayers.isEmpty()) {
                missingModel++;
                continue;
            }

            if (adapter instanceof StrawBedFactoryBlock) {
                // The local client predicts BlockItem placement as the default red-bed
                // state (occupied=false). We therefore attach the Straw Bed block model
                // directly to red_bed states instead of allocating an arbitrary bed,
                // trapdoor, or other Polymer carrier.
                BlockState clientState = StrawBedFactoryBlock.packCarrierState(sourceState);
                JsonArray model = serializeModels(modelLayers.getFirst());

                // A vanilla BlockItem predicts the default red-bed state with
                // occupied=false. Add the same Straw Bed model for both occupied
                // values so the predicted block and the server-corrected block
                // render identically, including while another player sleeps.
                for (boolean occupied : new boolean[]{false, true}) {
                    BlockState modelState = clientState.setValue(BedBlock.OCCUPIED, occupied);
                    String variant = generateStateName(modelState);
                    JsonArray previous = RED_BED_VARIANTS.putIfAbsent(variant, model);
                    if (previous != null && !previous.equals(model)) {
                        FarmersDelightPolymerPatch.LOGGER.warn(
                                "Conflicting Straw Bed models target red-bed state {}; keeping the first model",
                                variant);
                    }
                }
                byState.put(sourceState, clientState);
                registered++;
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
                missingCarrier++;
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
        } else if (missingModel > 0 || missingCarrier > 0) {
            FarmersDelightPolymerPatch.LOGGER.warn(
                    "Allocated {}/{} native block-model states for {}; {} states had no source model and {} could not obtain a compatible carrier",
                    registered, block.getStateDefinition().getPossibleStates().size(), id,
                    missingModel, missingCarrier);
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

    private static void registerRedBedPackPatcher() {
        if (redBedPackPatcherRegistered) {
            return;
        }
        redBedPackPatcherRegistered = true;

        PolymerResourcePackUtils.RESOURCE_PACK_CREATION_EVENT.register(builder ->
                builder.addPreFinishTask(ClientBlockModelCarrierRegistry::patchRedBedBlockstate));
    }

    private static void patchRedBedBlockstate(
            eu.pb4.polymer.resourcepack.api.ResourcePackBuilder builder) {
        if (RED_BED_VARIANTS.isEmpty()) {
            return;
        }

        Identifier redBedId = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(Blocks.BED.red());
        String path = "assets/" + redBedId.getNamespace()
                + "/blockstates/" + redBedId.getPath() + ".json";
        try {
            byte[] original = builder.getDataOrSource(path);
            if (original == null) {
                FarmersDelightPolymerPatch.LOGGER.error(
                        "Could not find vanilla red-bed blockstate resource {}; Straw Bed models cannot be merged",
                        path);
                return;
            }

            JsonObject blockstate = JsonParser.parseString(
                    new String(original, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject vanillaVariants = blockstate.has("variants")
                    ? blockstate.getAsJsonObject("variants")
                    : new JsonObject();

            // Expand the original vanilla selectors into complete state keys just
            // like Polymer's blockstate merger does. This avoids overlapping
            // partial selectors when the Straw Bed-specific occupied variants are
            // added for the client-side placement prediction.
            JsonObject mergedVariants = new JsonObject();
            for (BlockState state : Blocks.BED.red().getStateDefinition().getPossibleStates()) {
                String stateName = generateStateName(state);
                JsonArray customModel = RED_BED_VARIANTS.get(stateName);
                if (customModel != null) {
                    mergedVariants.add(stateName, customModel.deepCopy());
                    continue;
                }

                for (var vanillaVariant : vanillaVariants.entrySet()) {
                    if (matchesVariant(state, vanillaVariant.getKey())) {
                        mergedVariants.add(stateName, vanillaVariant.getValue().deepCopy());
                        break;
                    }
                }
            }

            blockstate.add("variants", mergedVariants);
            builder.addData(path, blockstate.toString().getBytes(StandardCharsets.UTF_8));

            FarmersDelightPolymerPatch.LOGGER.info(
                    "Added {} Straw Bed model variants to vanilla red-bed blockstates",
                    RED_BED_VARIANTS.size());
        } catch (Throwable exception) {
            FarmersDelightPolymerPatch.LOGGER.error(
                    "Failed to merge Straw Bed models into vanilla red-bed blockstates", exception);
        }
    }

    private static boolean matchesVariant(BlockState state, String selector) {
        for (String condition : selector.split(",")) {
            String[] pair = condition.split("=", 2);
            if (pair.length != 2) {
                return false;
            }

            Property<?> property = state.getBlock().getStateDefinition().getProperty(pair[0]);
            if (property == null || !pair[1].equals(propertyValueName(state, property))) {
                return false;
            }
        }
        return true;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static String propertyValueName(BlockState state, Property property) {
        return property.getName(state.getValue(property));
    }

    private static JsonArray serializeModels(PolymerBlockModel[] models) {
        JsonArray array = new JsonArray();
        for (PolymerBlockModel model : models) {
            JsonObject value = new JsonObject();
            value.addProperty("model", model.model().toString());
            value.addProperty("x", model.x());
            value.addProperty("y", model.y());
            value.addProperty("uvlock", model.uvLock());
            value.addProperty("weight", model.weight());
            array.add(value);
        }
        return array;
    }

    private static String generateStateName(BlockState state) {
        var entries = new ArrayList<>(state.getValues().toList());
        entries.sort(Comparator.comparing(entry -> entry.property().getName()));
        StringBuilder name = new StringBuilder();
        for (var entry : entries) {
            if (!name.isEmpty()) {
                name.append(',');
            }
            name.append(entry.property().getName())
                    .append('=')
                    .append(entry.valueName());
        }
        return name.toString();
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
        if (preferred == BlockModelType.HEAD) {
            // Prefer the textured-head carrier; if another mod consumed part of
            // its small pool, keep the custom model by falling back to other
            // non-opaque partial carriers. The adapter sends a skull packet only
            // when the selected state is actually a player head.
            return orderedWithFirst(preferred, PARTIAL_DRY_POOLS);
        }
        if (preferred == BlockModelType.FULL_BLOCK) {
            // These pools are reserved for genuinely full-cube source blocks.
            // Partial source models must never consume opaque carriers, because
            // the client then culls the neighbouring block faces as if the FD
            // block filled the entire 16x16x16 cube.
            return List.of(BlockModelType.FULL_BLOCK, BlockModelType.LEAVES,
                    BlockModelType.BIOME_COLORED_LEAVES, BlockModelType.SCULK_SENSOR,
                    BlockModelType.SCULK_SENSOR_ACTIVE,
                    BlockModelType.SCULK_SENSOR_WATERLOGGED,
                    BlockModelType.SCULK_SENSOR_ACTIVE_WATERLOGGED);
        }

        if (preferred.name().endsWith("_WATERLOGGED")) {
            return orderedWithFirst(preferred, WATERLOGGED_PARTIAL_POOLS);
        }
        if (PARTIAL_DRY_POOLS.contains(preferred)) {
            return orderedWithFirst(preferred, PARTIAL_DRY_POOLS);
        }
        return List.of(preferred);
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
