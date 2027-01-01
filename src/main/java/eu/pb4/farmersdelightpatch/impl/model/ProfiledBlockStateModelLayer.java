package eu.pb4.farmersdelightpatch.impl.model;

import eu.pb4.factorytools.api.block.model.generic.BlockStateModelManager;
import eu.pb4.factorytools.api.virtualentity.BlockModel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/**
 * Maintains a profile-gated display of a block's original baked model alongside
 * the adapter's dynamic item displays.
 */
public final class ProfiledBlockStateModelLayer {
    private final List<ProfiledBlockStateModelElement> elements = new ArrayList<>();

    public void refresh(BlockModel holder, BlockState state, BlockPos pos) {
        for (ProfiledBlockStateModelElement element : elements) {
            holder.removeElement(element);
        }
        elements.clear();

        var models = BlockStateModelManager.get(state);
        if (models.isEmpty()) {
            return;
        }

        var random = RandomSource.create(state.getSeed(pos));
        for (var getter : models) {
            var model = getter.getModel(random);
            var element = new ProfiledBlockStateModelElement(
                    state.getBlock(), model.stack(), model.quaternionfc());
            elements.add(element);
            holder.addElement(element);
        }
    }
}
