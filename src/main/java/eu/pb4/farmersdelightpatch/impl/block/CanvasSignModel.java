package eu.pb4.farmersdelightpatch.impl.block;

import eu.pb4.factorytools.api.virtualentity.BlockModel;
import eu.pb4.factorytools.api.virtualentity.ItemDisplayElementUtil;
import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider;
import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider.VisualProfile;
import eu.pb4.polymer.virtualentity.api.elements.ItemDisplayElement;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.RotationSegment;
import org.joml.Vector3f;

/**
 * Pack/local-assets texture layer for CanvasSign blocks.
 *
 * The world block stays a real spruce sign, which owns its hitbox, outline,
 * interaction and mining. The vanilla sign BE carries text; this ItemDisplay
 * adds the color-specific Farmer's Delight canvas surface.
 */
public final class CanvasSignModel extends BlockModel {
    public CanvasSignModel(BlockState state, BlockPos pos) {
        String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        Identifier itemModel = Identifier.fromNamespaceAndPath(
                "farmersdelight", "item/" + itemModelPath(path));

        ItemDisplayElement element = ItemDisplayElementUtil.createSimple(itemModel);
        element.setItemDisplayContext(ItemDisplayContext.NONE);
        element.setTeleportDuration(0);
        element.setViewRange(100.0f);
        element.setDisplaySize(2.0f, 2.0f);
        element.setScale(new Vector3f(1.0f, 1.0f, 1.0f));
        element.setTranslation(new Vector3f(0.0f, 0.0f, 0.055f));
        element.setYaw(yaw(state));
        this.addElement(element);
    }

    @Override
    public boolean startWatching(ServerGamePacketListenerImpl player) {
        VisualProfile profile = ClientVisualProfileProvider.getVisualProfile(player.getPlayer());
        if (profile != VisualProfile.POLYMER_PACK && profile != VisualProfile.LOCAL_ASSETS) {
            return false;
        }
        return super.startWatching(player);
    }

    private static String itemModelPath(String blockPath) {
        if (blockPath.endsWith("wall_hanging_canvas_sign")) {
            return blockPath.replace("wall_hanging_canvas_sign", "hanging_canvas_sign");
        }
        if (blockPath.endsWith("hanging_canvas_wall_sign")) {
            return blockPath.replace("hanging_canvas_wall_sign", "hanging_canvas_sign");
        }
        if (blockPath.endsWith("canvas_wall_sign")) {
            return blockPath.replace("canvas_wall_sign", "canvas_sign");
        }
        return blockPath;
    }

    private static float yaw(BlockState state) {
        if (state.hasProperty(BlockStateProperties.ROTATION_16)) {
            return 180.0f - RotationSegment.convertToDegrees(
                    state.getValue(BlockStateProperties.ROTATION_16));
        }
        if (state.hasProperty(HorizontalDirectionalBlock.FACING)) {
            return 180.0f - state.getValue(HorizontalDirectionalBlock.FACING).toYRot();
        }
        return 180.0f;
    }
}
