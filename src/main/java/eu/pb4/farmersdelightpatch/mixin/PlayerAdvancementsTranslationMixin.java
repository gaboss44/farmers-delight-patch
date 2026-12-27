package eu.pb4.farmersdelightpatch.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import eu.pb4.farmersdelightpatch.impl.config.TranslationConfig;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Per-player literal advancement titles and descriptions for packless vanilla clients. */
@Mixin(PlayerAdvancements.class)
public abstract class PlayerAdvancementsTranslationMixin {
    @ModifyArg(
            method = "flushDirty(Lnet/minecraft/server/level/ServerPlayer;Z)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;send(Lnet/minecraft/network/protocol/Packet;)V"
            ),
            index = 0
    )
    private Packet<?> farmersdelightpatch$translateVanillaAdvancementPacket(
            Packet<?> packet,
            @Local(argsOnly = true) ServerPlayer player
    ) {
        return TranslationConfig.translateVanillaAdvancements(packet, player);
    }
}
