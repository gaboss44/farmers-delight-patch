package eu.pb4.farmersdelightpatch.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import eu.pb4.farmersdelightpatch.impl.compat.BlockActionSwingGuard;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * Holds the swing guard for the full inbound action. The authoritative swing
 * can be sent by ServerGamePacketListenerImpl after ServerPlayerGameMode has
 * returned, so wrapping only the game-mode method is too narrow.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerSwingGuardMixin {
    @Shadow public ServerPlayer player;

    @WrapMethod(method = "handleUseItemOn")
    private void farmersdelightpatch$guardPlacementPacket(
            ServerboundUseItemOnPacket packet, Operation<Void> original
    ) {
        BlockState clickedState = this.player.level().getBlockState(packet.hitResult().getBlockPos());
        ItemStack heldStack = this.player.getItemInHand(packet.hand());
        if (!farmersdelightpatch$isFarmerDelightBlock(clickedState)
                && !farmersdelightpatch$isFarmerDelightItem(heldStack)) {
            original.call(packet);
            return;
        }

        BlockActionSwingGuard.enter();
        try {
            original.call(packet);
        } finally {
            BlockActionSwingGuard.exit();
        }
    }

    @WrapMethod(method = "handlePlayerAction")
    private void farmersdelightpatch$guardMiningPacket(
            ServerboundPlayerActionPacket packet, Operation<Void> original
    ) {
        ServerboundPlayerActionPacket.Action action = packet.getAction();
        if (action != ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK
                && action != ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK
                && action != ServerboundPlayerActionPacket.Action.ABORT_DESTROY_BLOCK) {
            original.call(packet);
            return;
        }

        BlockState targetState = this.player.level().getBlockState(packet.getPos());
        if (!farmersdelightpatch$isFarmerDelightBlock(targetState)) {
            original.call(packet);
            return;
        }

        BlockActionSwingGuard.enter();
        try {
            original.call(packet);
        } finally {
            BlockActionSwingGuard.exit();
        }
    }

    private static boolean farmersdelightpatch$isFarmerDelightBlock(BlockState state) {
        return "farmersdelight".equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace());
    }

    private static boolean farmersdelightpatch$isFarmerDelightItem(ItemStack stack) {
        return "farmersdelight".equals(BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace());
    }
}
