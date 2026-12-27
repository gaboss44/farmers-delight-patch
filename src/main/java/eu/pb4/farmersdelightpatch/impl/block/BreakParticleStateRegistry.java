package eu.pb4.farmersdelightpatch.impl.block;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import eu.pb4.factorytools.api.util.ResourceUtils;
import eu.pb4.polymer.blocks.api.BlockModelType;
import eu.pb4.polymer.blocks.api.PolymerBlockModel;
import eu.pb4.polymer.blocks.api.PolymerBlockResourceUtils;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Reserves vanilla block states solely for break-particle texture lookup.
 * Each host state's generated model points at the original Farmer's Delight
 * block model, preserving its explicit or inherited particle texture while
 * keeping the packet's block-state identifier vanilla-safe.
 */
public final class BreakParticleStateRegistry {
    private static final Logger LOGGER = LoggerFactory.getLogger("farmers-delight-polymer-patch");
    private static final Map<Block, BlockState> STATES = new IdentityHashMap<>();
    private static final BlockModelType[] HOST_TYPES = {
            BlockModelType.FULL_BLOCK,
            BlockModelType.LEAVES, BlockModelType.LEAVES_WATERLOGGED,
            BlockModelType.BIOME_COLORED_LEAVES, BlockModelType.BIOME_COLORED_LEAVES_WATERLOGGED,
            BlockModelType.FARMLAND, BlockModelType.VINES,
            BlockModelType.PLANT, BlockModelType.BIOME_PLANT, BlockModelType.KELP, BlockModelType.CACTUS,
            BlockModelType.TRIPWIRE, BlockModelType.TRIPWIRE_FLAT,
            BlockModelType.PRESSURE_PLATE_ACTIVE, BlockModelType.DAYLIGHT_DETECTOR,
            BlockModelType.SCULK_SENSOR, BlockModelType.SCULK_SENSOR_WATERLOGGED,
            BlockModelType.SCULK_SENSOR_ACTIVE, BlockModelType.SCULK_SENSOR_ACTIVE_WATERLOGGED,
            BlockModelType.SLAB_TOP, BlockModelType.SLAB_TOP_WATERLOGGED,
            BlockModelType.SLAB_BOTTOM, BlockModelType.SLAB_BOTTOM_WATERLOGGED,
            BlockModelType.CAMPFIRE, BlockModelType.CAMPFIRE_WATERLOGGED,
            BlockModelType.HEAD,
            BlockModelType.LIGHTNING_ROD_X, BlockModelType.LIGHTNING_ROD_Y, BlockModelType.LIGHTNING_ROD_Z,
            BlockModelType.CHAIN_X, BlockModelType.CHAIN_Y, BlockModelType.CHAIN_Z,
            BlockModelType.LANTERN, BlockModelType.LANTERN_HANGING, BlockModelType.LANTERN_WATERLOGGED,
            BlockModelType.GATE_NORTH_SOUTH, BlockModelType.GATE_EAST_WEST,
            BlockModelType.BARS_CENTER, BlockModelType.BARS_NORTH_SOUTH, BlockModelType.BARS_EAST_WEST
    };

    private BreakParticleStateRegistry() {
    }

    public static synchronized void register(Block block, Identifier blockId) {
        if (STATES.containsKey(block)) {
            return;
        }

        try {
            byte[] bytes = ResourceUtils.getJarData("assets/" + blockId.getNamespace()
                    + "/blockstates/" + blockId.getPath() + ".json");
            if (bytes == null) {
                return;
            }

            JsonElement parsed = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8));
            if (!parsed.isJsonObject()) {
                return;
            }

            Identifier model = firstModel(parsed.getAsJsonObject());
            if (model == null) {
                return;
            }

            // Use several vanilla state pools; FULL_BLOCK alone can be exhausted
            // by the number of Farmer's Delight blocks registered on this version.
            for (BlockModelType type : HOST_TYPES) {
                try {
                    BlockState host = PolymerBlockResourceUtils.requestBlock(type, PolymerBlockModel.of(model));
                    if (host != null) {
                        STATES.put(block, host);
                        return;
                    }
                } catch (RuntimeException ignored) {
                    // Some BlockModelTypes do not expose a usable pool in this MC version.
                }
            }

            LOGGER.warn("No Polymer particle host state remains for {}; pack clients will use the regular block fallback", blockId);
        } catch (Throwable exception) {
            LOGGER.warn("Could not allocate a block-particle model for {}", blockId, exception);
        }
    }

    @Nullable
    public static BlockState get(Block block) {
        return STATES.get(block);
    }

    @Nullable
    private static Identifier firstModel(JsonObject blockState) {
        JsonElement variants = blockState.get("variants");
        if (variants != null && variants.isJsonObject()) {
            for (var entry : variants.getAsJsonObject().entrySet()) {
                Identifier model = modelFrom(entry.getValue());
                if (model != null) {
                    return model;
                }
            }
        }

        JsonElement multipart = blockState.get("multipart");
        if (multipart != null && multipart.isJsonArray()) {
            for (JsonElement part : multipart.getAsJsonArray()) {
                if (part.isJsonObject()) {
                    JsonElement apply = part.getAsJsonObject().get("apply");
                    if (apply != null) {
                        Identifier model = modelFrom(apply);
                        if (model != null) {
                            return model;
                        }
                    }
                }
            }
        }

        return null;
    }

    @Nullable
    private static Identifier modelFrom(JsonElement element) {
        if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) {
                Identifier model = modelFrom(child);
                if (model != null) {
                    return model;
                }
            }
            return null;
        }

        if (!element.isJsonObject()) {
            return null;
        }

        JsonElement model = element.getAsJsonObject().get("model");
        return model != null && model.isJsonPrimitive() ? Identifier.tryParse(model.getAsString()) : null;
    }
}
