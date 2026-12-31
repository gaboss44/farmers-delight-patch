package eu.pb4.farmersdelightpatch.impl.block;

import net.minecraft.world.level.block.state.BlockState;

/**
 * Marks one Polymer-reserved model state as the visual carrier for the native
 * block-destruction event currently being serialized.
 *
 * <p>Polymer's BlockExtBlockMapper normally remaps reserved carrier states to
 * their fallback state. That is correct for ordinary block updates, but would
 * discard the model/particle texture selected by getPolymerBreakEventBlockState.
 * The mapper mixin consumes this one-shot marker and preserves the state only
 * for this packet conversion. It does not affect chunk/block updates.</p>
 */
public final class PolymerBreakEventCarrierGuard {
    private static final ThreadLocal<BlockState> EXPECTED = new ThreadLocal<>();

    private PolymerBreakEventCarrierGuard() {
    }

    public static BlockState mark(BlockState state) {
        EXPECTED.set(state);
        return state;
    }

    public static boolean consume(BlockState state) {
        BlockState expected = EXPECTED.get();
        if (expected == null) {
            return false;
        }

        EXPECTED.remove();
        return expected == state || expected.equals(state);
    }

    public static void clear() {
        EXPECTED.remove();
    }
}
