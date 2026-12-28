package eu.pb4.farmersdelightpatch.impl.block;

import eu.pb4.polymer.blocks.api.BlockModelType;
import eu.pb4.polymer.blocks.api.PolymerBlockResourceUtils;
import net.minecraft.world.level.block.state.BlockState;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Tracks which Polymer vanilla-state pool backs each legacy empty carrier state.
 * The pool type is reused when allocating a real, pack-rendered block model.
 */
public final class PolymerModelStatePool {
    private static final Map<BlockState, BlockModelType> TYPES = new IdentityHashMap<>();

    private PolymerModelStatePool() {
    }

    public static synchronized BlockState requestEmpty(BlockModelType type) {
        BlockState state = PolymerBlockResourceUtils.requestEmpty(type);
        TYPES.put(state, type);
        return state;
    }

    public static synchronized BlockModelType typeOf(BlockState state, BlockModelType fallback) {
        return state == null ? fallback : TYPES.getOrDefault(state, fallback);
    }
}
