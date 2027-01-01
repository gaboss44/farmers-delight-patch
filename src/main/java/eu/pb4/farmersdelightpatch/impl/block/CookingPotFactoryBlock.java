package eu.pb4.farmersdelightpatch.impl.block;

import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider;
import eu.pb4.polymer.blocks.api.PolymerTexturedHeadBlock;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RotationSegment;
import eu.pb4.polymer.virtualentity.api.ElementHolder;
import org.jetbrains.annotations.Nullable;

/**
 * Client adapter for the Farmer's Delight cooking pot.
 *
 * Pack clients receive a real player-head carrier with a blank skull profile.
 * Polymer's block-model resource pack replaces that carrier's blockstate model
 * with the original pot model. Clients without the pack receive a normal player
 * head analogue; native FD clients keep the original block and block entity.
 */
public final class CookingPotFactoryBlock implements PolymerSafeBreakParticles, PolymerTexturedHeadBlock {
    public static final CookingPotFactoryBlock INSTANCE = new CookingPotFactoryBlock();

    private CookingPotFactoryBlock() {
    }

    @Override
    public BlockState getPolymerBlockState(BlockState state, PacketContext context) {
        if (ClientVisualProfileProvider.hasNativeBlockCompatibility(state, context)) {
            return state;
        }

        if (ClientVisualProfileProvider.usesPolymerPack(context)) {
            BlockState carrier = ClientBlockModelCarrierRegistry.get(state);
            if (carrier != null) {
                return carrier;
            }
        }

        BlockState fallback = Blocks.PLAYER_HEAD.defaultBlockState();
        if (state.hasProperty(HorizontalDirectionalBlock.FACING)) {
            fallback = fallback.setValue(SkullBlock.ROTATION,
                    RotationSegment.convertToSegment(state.getValue(HorizontalDirectionalBlock.FACING)));
        }
        return fallback;
    }

    private boolean shouldSendTexturedHead(BlockState state, ServerPlayer player) {
        ClientVisualProfileProvider.VisualProfile profile =
                ClientVisualProfileProvider.getVisualProfile(player);
        if (profile == ClientVisualProfileProvider.VisualProfile.LOCAL_ASSETS) {
            // The physical fallback is PLAYER_HEAD for this profile; attach the
            // texture even though no server resource pack was accepted.
            return true;
        }

        BlockState carrier = ClientBlockModelCarrierRegistry.get(state);
        // If the model pool could not reserve a complete baked carrier, the
        // PolymerBlock fallback is also PLAYER_HEAD and still needs its texture.
        return profile == ClientVisualProfileProvider.VisualProfile.POLYMER_PACK
                && (carrier == null || carrier.is(Blocks.PLAYER_HEAD));
    }

    @Override
    public void onPolymerBlockSend(BlockState blockState, BlockPos.MutableBlockPos pos, ServerPlayer player) {
        if (shouldSendTexturedHead(blockState, player)) {
            PolymerTexturedHeadBlock.super.onPolymerBlockSend(blockState, pos, player);
        }
    }

    @Override
    public boolean handleMiningOnServer(ItemStack tool, BlockState state, BlockPos pos, ServerPlayer player) {
        return PolymerSafeBreakParticles.requiresServerMining(
                state, getPolymerBlockState(state, player.connection.getPacketContext()), player);
    }

    @Override
    public boolean showCustomMiningStageMarker(BlockState state, BlockPos pos, ServerPlayer player) {
        return PolymerSafeBreakParticles.requiresServerMining(
                state, getPolymerBlockState(state, player.connection.getPacketContext()), player);
    }

    @Override
    public BlockState getPolymerBreakEventBlockState(BlockState state, PacketContext context) {
        return getPolymerBlockState(state, context);
    }

    @Override
    public @Nullable ElementHolder createElementHolder(ServerLevel world, BlockPos pos, BlockState initialBlockState) {
        // Base geometry is sent as a normal vanilla BlockState, not an ItemDisplay.
        return null;
    }
}
