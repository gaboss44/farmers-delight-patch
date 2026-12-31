package eu.pb4.farmersdelightpatch.impl.block;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import eu.pb4.factorytools.api.block.FactoryBlock;
import eu.pb4.factorytools.api.block.model.generic.BlockStateModel;
import eu.pb4.factorytools.api.block.model.generic.BlockStateModelManager;
import eu.pb4.factorytools.api.block.model.generic.BlockStateModelManager.ModelData;
import eu.pb4.farmersdelightpatch.impl.FarmersDelightPolymerPatch;
import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider;
import eu.pb4.polymer.blocks.api.PolymerTexturedBlock;
import eu.pb4.polymer.resourcepack.api.PolymerResourcePackUtils;
import eu.pb4.polymer.resourcepack.api.ResourcePackBuilder;
import eu.pb4.polymer.virtualentity.api.ElementHolder;
import eu.pb4.polymer.virtualentity.api.elements.ItemDisplayElement;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.util.RandomSource;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import vectorwing.farmersdelight.common.block.FeastBlock;
import vectorwing.farmersdelight.common.block.PieBlock;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Client representation for Farmer's Delight feast and pie blocks.
 *
 * <p>Both pack and packless clients receive a real vanilla cake state. The
 * bite count follows the source block's servings/bites so the vanilla outline
 * and client-predicted mining remain close to the food's current shape. Pack
 * clients additionally receive the original Farmer's Delight block model as
 * a BlockStateModel display, while packless clients only see the cake carrier.</p>
 *
 * <p>Feast and pie blocks all have 0.5F destroy strength, matching vanilla
 * cake. We therefore keep ordinary client-side mining prediction enabled:
 * no custom crack-stage entity or server-side mining override is required.</p>
 */
public final class CakeFoodFactoryBlock implements FactoryBlock, PolymerTexturedBlock, PolymerSafeBreakParticles {
    private static final Map<String, String> PARTICLE_CARRIERS = Map.of(
            "roast_chicken_block", "black_candle_cake",
            "stuffed_pumpkin_block", "blue_candle_cake",
            "honey_glazed_ham_block", "brown_candle_cake",
            "shepherds_pie_block", "cyan_candle_cake",
            "gleaming_salad_block", "gray_candle_cake",
            "rice_roll_medley_block", "green_candle_cake",
            "sweet_berry_cheesecake", "light_blue_candle_cake",
            "chocolate_pie", "light_gray_candle_cake"
    );

    private static final List<Source> SOURCES = new ArrayList<>();
    private static boolean resourcePackPatcherRegistered;

    private final Block sourceBlock;
    private final Identifier sourceId;
    private final BlockState particleCarrierState;

    private CakeFoodFactoryBlock(Block sourceBlock, Identifier sourceId, BlockState particleCarrierState) {
        this.sourceBlock = sourceBlock;
        this.sourceId = sourceId;
        this.particleCarrierState = particleCarrierState;
    }

    public static boolean supports(String path) {
        return PARTICLE_CARRIERS.containsKey(path);
    }

    public static CakeFoodFactoryBlock create(Block sourceBlock, Identifier sourceId) {
        String carrierPath = PARTICLE_CARRIERS.get(sourceId.getPath());
        if (carrierPath == null) {
            throw new IllegalArgumentException("No cake particle carrier configured for " + sourceId);
        }

        Identifier carrierId = Identifier.fromNamespaceAndPath("minecraft", carrierPath);
        Block carrier = BuiltInRegistries.BLOCK.getValue(carrierId);
        if (carrier == Blocks.AIR) {
            throw new IllegalStateException("Missing vanilla cake-family particle carrier " + carrierId);
        }

        return new CakeFoodFactoryBlock(sourceBlock, sourceId, carrier.defaultBlockState());
    }

    /**
     * Call after BlockStateModelManager.addBlock so its source-state model
     * definition is available when the Polymer resource pack is assembled.
     */
    public void registerPackResources() {
        SOURCES.add(new Source(sourceBlock, sourceId, particleCarrierState));
        if (!resourcePackPatcherRegistered) {
            resourcePackPatcherRegistered = true;
            PolymerResourcePackUtils.RESOURCE_PACK_CREATION_EVENT.register(builder ->
                    builder.addPreFinishTask(CakeFoodFactoryBlock::patchParticleCarriers));
        }
    }

    @Override
    public BlockState getPolymerBlockState(BlockState state, PacketContext context) {
        if (ClientVisualProfileProvider.hasNativeBlockCompatibility(context)) {
            return state;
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
    public BlockState getPolymerBreakEventBlockState(BlockState state, PacketContext context) {
        // The carrier's model is wrapped with this meal's particle sprite in
        // the pack. It is used only for the break-event particle state; the
        // placed block itself remains a vanilla cake.
        if (ClientVisualProfileProvider.hasNativeBlockCompatibility(context)) {
            return state;
        }
        return ClientVisualProfileProvider.usesPolymerPack(context)
                ? particleCarrierState
                : getPolymerBlockState(state, context);
    }

    @Override
    public @Nullable ElementHolder createElementHolder(ServerLevel world, BlockPos pos, BlockState initialBlockState) {
        BlockState sourceState = world.getBlockState(pos);
        if (sourceState.getBlock() != sourceBlock) {
            sourceState = initialBlockState;
        }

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
            // Vanilla/Bedrock clients keep the cake blockstate only. Do not send
            // item-display model elements to clients without the Polymer pack.
            if (!ClientVisualProfileProvider.usesPolymerPack(player.getPlayer())
                    || ClientVisualProfileProvider.hasNativeBlockCompatibility(player.getPlayer())) {
                return false;
            }
            return super.startWatching(player);
        }

        @Override
        protected void setupElement(ItemDisplayElement element, int index, BlockPos pos) {
            // A slight model overscale avoids z-fighting with the vanilla cake
            // carrier while preserving the original model's rotation and shape.
            element.setScale(new Vector3f(1.01f));
            element.setViewRange(100.0f);
        }
    }

    private static void patchParticleCarriers(ResourcePackBuilder builder) {
        for (Source source : List.copyOf(SOURCES)) {
            try {
                Identifier particleTexture = getParticleTexture(builder, source.block().defaultBlockState());
                patchParticleCarrier(builder, source, particleTexture);
            } catch (Throwable exception) {
                FarmersDelightPolymerPatch.LOGGER.warn(
                        "Could not add Farmer's Delight break-particle texture for {}",
                        source.id(), exception);
            }
        }
    }

    private static void patchParticleCarrier(ResourcePackBuilder builder, Source source,
                                             Identifier particleTexture) {
        Block carrierBlock = source.particleCarrierState().getBlock();
        Identifier carrierId = BuiltInRegistries.BLOCK.getKey(carrierBlock);
        String blockstatePath = "assets/" + carrierId.getNamespace()
                + "/blockstates/" + carrierId.getPath() + ".json";

        byte[] rawBlockstate = builder.getDataOrSource(blockstatePath);
        if (rawBlockstate == null) {
            FarmersDelightPolymerPatch.LOGGER.warn(
                    "Missing vanilla blockstate {} for particle carrier of {}",
                    blockstatePath, source.id());
            return;
        }

        JsonObject blockstate = JsonParser.parseString(
                new String(rawBlockstate, StandardCharsets.UTF_8)).getAsJsonObject();
        JsonObject originalVariants = blockstate.has("variants")
                ? blockstate.getAsJsonObject("variants")
                : new JsonObject();
        JsonObject mergedVariants = new JsonObject();

        Identifier originalModel = findVariantModel(originalVariants, source.particleCarrierState());
        if (originalModel == null) {
            FarmersDelightPolymerPatch.LOGGER.warn(
                    "Could not resolve vanilla model variant for particle carrier {} of {}",
                    source.particleCarrierState(), source.id());
            return;
        }

        Identifier wrappedModel = Identifier.fromNamespaceAndPath(
                FarmersDelightPolymerPatch.MOD_ID,
                "block/particle_carriers/" + source.id().getPath());
        String wrappedModelPath = "assets/" + wrappedModel.getNamespace()
                + "/models/" + wrappedModel.getPath() + ".json";

        JsonObject wrappedModelJson = new JsonObject();
        wrappedModelJson.addProperty("parent", originalModel.toString());
        JsonObject textures = new JsonObject();
        textures.addProperty("particle", particleTexture.toString());
        wrappedModelJson.add("textures", textures);
        builder.addData(wrappedModelPath,
                wrappedModelJson.toString().getBytes(StandardCharsets.UTF_8));

        for (BlockState state : carrierBlock.getStateDefinition().getPossibleStates()) {
            String stateName = stateName(state);
            JsonElement variant = findVariant(originalVariants, state);
            if (variant == null) {
                continue;
            }

            if (state.equals(source.particleCarrierState())) {
                mergedVariants.add(stateName, replaceModel(variant, wrappedModel));
            } else {
                mergedVariants.add(stateName, variant.deepCopy());
            }
        }

        blockstate.add("variants", mergedVariants);
        builder.addData(blockstatePath, blockstate.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static Identifier findVariantModel(JsonObject variants, BlockState state) {
        JsonElement variant = findVariant(variants, state);
        if (variant == null) {
            return null;
        }

        JsonObject modelObject;
        if (variant.isJsonArray()) {
            if (variant.getAsJsonArray().isEmpty()) {
                return null;
            }
            modelObject = variant.getAsJsonArray().get(0).getAsJsonObject();
        } else {
            modelObject = variant.getAsJsonObject();
        }

        String model = modelObject.has("model")
                ? modelObject.get("model").getAsString()
                : null;
        return model == null ? null : Identifier.tryParse(model);
    }

    private static JsonElement replaceModel(JsonElement variant, Identifier modelId) {
        if (variant.isJsonArray()) {
            JsonArray result = new JsonArray();
            for (JsonElement entry : variant.getAsJsonArray()) {
                JsonObject copy = entry.getAsJsonObject().deepCopy();
                copy.addProperty("model", modelId.toString());
                result.add(copy);
            }
            return result;
        }

        JsonObject copy = variant.getAsJsonObject().deepCopy();
        copy.addProperty("model", modelId.toString());
        return copy;
    }

    private static JsonElement findVariant(JsonObject variants, BlockState state) {
        for (Map.Entry<String, JsonElement> entry : variants.entrySet()) {
            if (matchesVariant(state, entry.getKey())) {
                return entry.getValue();
            }
        }
        return null;
    }

    private static boolean matchesVariant(BlockState state, String selector) {
        if (selector.isEmpty()) {
            return true;
        }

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

    private static String stateName(BlockState state) {
        var entries = new ArrayList<>(state.getValues().toList());
        entries.sort(Comparator.comparing(entry -> entry.property().getName()));

        StringBuilder result = new StringBuilder();
        for (var entry : entries) {
            if (!result.isEmpty()) {
                result.append(',');
            }
            result.append(entry.property().getName())
                    .append('=')
                    .append(entry.valueName());
        }
        return result.toString();
    }

    private static Identifier getParticleTexture(ResourcePackBuilder builder, BlockState state) {
        List<BlockStateModelManager.ModelGetter> getters = BlockStateModelManager.get(state);
        if (getters.isEmpty()) {
            return Identifier.fromNamespaceAndPath("minecraft", "block/cake");
        }

        ModelData data = getters.getFirst().getModel(RandomSource.create(state.getSeed(BlockPos.ZERO)));
        Identifier model = data.lazyStack().get().get(DataComponents.ITEM_MODEL);
        if (model == null) {
            return Identifier.fromNamespaceAndPath("minecraft", "block/cake");
        }

        String modelPath = model.getPath();
        if (modelPath.startsWith("-/")) {
            modelPath = modelPath.substring(2);
        }
        int uvLock = modelPath.lastIndexOf("_uvlock_");
        if (uvLock >= 0) {
            modelPath = modelPath.substring(0, uvLock);
        }

        Identifier resolvedModel = Identifier.fromNamespaceAndPath(model.getNamespace(), modelPath);
        String texture = resolveParticleTexture(builder, resolvedModel, new HashSet<>(), 0, new JsonObject());
        Identifier result = Identifier.tryParse(texture);
        return result != null ? result : Identifier.fromNamespaceAndPath("minecraft", "block/cake");
    }

    private static String resolveParticleTexture(ResourcePackBuilder builder, Identifier model,
                                                  Set<Identifier> visited, int depth,
                                                  JsonObject inheritedTextures) {
        if (depth > 16 || !visited.add(model)) {
            return "minecraft:block/cake";
        }

        String path = "assets/" + model.getNamespace()
                + "/models/" + model.getPath() + ".json";
        byte[] bytes = builder.getDataOrSource(path);
        if (bytes == null) {
            return "minecraft:block/cake";
        }

        JsonObject json = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
        JsonObject textures = json.has("textures") && json.get("textures").isJsonObject()
                ? json.getAsJsonObject("textures").deepCopy()
                : new JsonObject();

        // Block-model texture variables inherit through parent models. Merge
        // child definitions over the parent before resolving a parent's
        // particle="#top" reference (used by Farmer's Delight cheesecake).
        for (Map.Entry<String, JsonElement> entry : inheritedTextures.entrySet()) {
            textures.add(entry.getKey(), entry.getValue().deepCopy());
        }

        String particle = resolveTextureEntry(textures, "particle");
        if (particle == null) {
            particle = resolveTextureEntry(textures, "all");
        }
        if (particle != null) {
            return particle;
        }

        if (json.has("parent")) {
            Identifier parent = Identifier.tryParse(json.get("parent").getAsString());
            if (parent != null) {
                return resolveParticleTexture(builder, parent, visited, depth + 1, textures);
            }
        }

        return "minecraft:block/cake";
    }

    private static String resolveTextureEntry(JsonObject textures, String name) {
        if (!textures.has(name)) {
            return null;
        }

        String value = textures.get(name).getAsString();
        Set<String> visited = new HashSet<>();
        while (value.startsWith("#") && visited.add(value)) {
            String key = value.substring(1);
            if (!textures.has(key)) {
                return null;
            }
            value = textures.get(key).getAsString();
        }
        return value.startsWith("#") ? null : value;
    }

    private record Source(Block block, Identifier id, BlockState particleCarrierState) {
    }
}
