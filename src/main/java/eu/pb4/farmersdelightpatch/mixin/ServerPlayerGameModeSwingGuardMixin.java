package eu.pb4.farmersdelightpatch.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import eu.pb4.farmersdelightpatch.impl.compat.BlockActionSwingGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(ServerPlayerGameMode.class)
public abstract class ServerPlayerGameModeSwingGuardMixin {
    @Shadow protected ServerLevel level;

    @WrapMethod(method = "useItemOn")
    private InteractionResult farmersdelightpatch$guardBlockPlacementSwing(
            ServerPlayer player, Level level, ItemStack stack, InteractionHand hand,
            BlockHitResult hitResult, Operation<InteractionResult> original
    ) {
        BlockState targetState = level.getBlockState(hitResult.getBlockPos());
        if (!farmersdelightpatch$isFarmerDelightBlock(targetState)
                && !farmersdelightpatch$isFarmerDelightItem(stack)) {
            return original.call(player, level, stack, hand, hitResult);
        }

        BlockActionSwingGuard.enter();
        try {
            return original.call(player, level, stack, hand, hitResult);
        } finally {
            BlockActionSwingGuard.exit();
        }
    }

    @WrapMethod(method = "handleBlockBreakAction")
    private void farmersdelightpatch$guardBlockBreakSwing(
            BlockPos pos, ServerboundPlayerActionPacket.Action action, Direction direction,
            int maxY, int sequence, Operation<Void> original
    ) {
        if (!farmersdelightpatch$isFarmerDelightBlock(this.level.getBlockState(pos))) {
            original.call(pos, action, direction, maxY, sequence);
            return;
        }

        BlockActionSwingGuard.enter();
        try {
            original.call(pos, action, direction, maxY, sequence);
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
