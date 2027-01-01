package eu.pb4.farmersdelightpatch.impl.model;

import eu.pb4.factorytools.api.virtualentity.BlockModel;
import eu.pb4.farmersdelightpatch.impl.model.ProfiledBlockStateModelLayer;
import eu.pb4.factorytools.api.virtualentity.ItemDisplayElementUtil;
import eu.pb4.polymer.virtualentity.api.attachment.BlockAwareAttachment;
import eu.pb4.polymer.virtualentity.api.attachment.HolderAttachment;
import eu.pb4.polymer.virtualentity.api.elements.ItemDisplayElement;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import vectorwing.farmersdelight.common.block.CuttingBoardBlock;

public class SkilletModel extends BlockModel {
    private final ItemDisplayElement[] item = new ItemDisplayElement[5];
    private final ProfiledBlockStateModelLayer baseModel = new ProfiledBlockStateModelLayer();

    public SkilletModel(BlockState state, BlockPos pos) {
        var random = RandomSource.create(187);
        for (int i = 0; i < item.length; i++) {
            var element = this.item[i] = ItemDisplayElementUtil.createSimple();
            element.setScale(new Vector3f(0.5f));
            float xOffset = (random.nextFloat() * 2.0F - 1.0F) * 0.15F * 0.5F;
            float zOffset = (random.nextFloat() * 2.0F - 1.0F) * 0.15F * 0.5F;
            element.setOffset(new Vec3(xOffset, -6.5f / 16 + 0.03 * (i + 1), zOffset));
            element.setPitch(-90);
            this.addElement(element);
        }
package eu.pb4.farmersdelightpatch.impl.model;

import eu.pb4.factorytools.api.virtualentity.BlockModel;
import eu.pb4.farmersdelightpatch.impl.model.ProfiledBlockStateModelLayer;
import eu.pb4.factorytools.api.virtualentity.ItemDisplayElementUtil;
import eu.pb4.polymer.virtualentity.api.attachment.BlockAwareAttachment;
import eu.pb4.polymer.virtualentity.api.attachment.HolderAttachment;
import eu.pb4.polymer.virtualentity.api.elements.ItemDisplayElement;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import vectorwing.farmersdelight.common.block.CuttingBoardBlock;

public class SkilletModel extends BlockModel {
    private final ItemDisplayElement[] item = new ItemDisplayElement[5];
    private final ProfiledBlockStateModelLayer baseModel = new ProfiledBlockStateModelLayer();

    public SkilletModel(BlockState state, BlockPos pos) {
        var random = RandomSource.create(187);
        for (int i = 0; i < item.length; i++) {
            var element = this.item[i] = ItemDisplayElementUtil.createSimple();
            element.setScale(new Vector3f(0.5f));
            float xOffset = (random.nextFloat() * 2.0F - 1.0F) * 0.15F * 0.5F;
            float zOffset = (random.nextFloat() * 2.0F - 1.0F) * 0.15F * 0.5F;
            element.setOffset(new Vec3(xOffset, -6.5f / 16 + 0.03 * (i + 1), zOffset));
            element.setPitch(-90);
            this.addElement(element);
        }
        applyRotation(state);
        baseModel.refresh(this, state, pos);
    }

    @Override
    public void notifyUpdate(HolderAttachment.UpdateType updateType) {
        super.notifyUpdate(updateType);
        if (updateType == BlockAwareAttachment.BLOCK_STATE_UPDATE) {
            applyRotation(blockState());
            baseModel.refresh(this, blockState(), blockPos());
        }
    }

    private void applyRotation(BlockState state) {
        for (var element : this.item) {
            element.setYaw(state.getValue(CuttingBoardBlock.FACING).toYRot());
        }
    }

    public void setItem(ItemStack stack) {
        if (ItemStack.matches(stack, this.item[0].getItem())) {
            return;
        }

        int i = 0;
        stack = stack.copy();
        for (; i < getModelCount(stack); i++) {
            this.item[i].setItem(stack);
            this.item[i].tick();
        }
        for (; i < this.item.length; i++) {
            this.item[i].setItem(ItemStack.EMPTY);
            this.item[i].tick();
        }
    }

    public static int getModelCount(ItemStack stack) {
        if (stack.getCount() > 48) return 5;
        if (stack.getCount() > 32) return 4;
        if (stack.getCount() > 16) return 3;
        if (stack.getCount() > 1) return 2;
        return 1;
    }
}
