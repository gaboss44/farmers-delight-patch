package eu.pb4.farmersdelightpatch.mixin.mod;

import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider;
import eu.pb4.farmersdelightpatch.impl.compat.CookingPotVanillaGui;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import vectorwing.farmersdelight.common.block.CookingPotBlock;
import vectorwing.farmersdelight.common.block.entity.CookingPotBlockEntity;

import java.util.OptionalInt;

/**
 * The mod's CookingPotMenu uses a mod-only ExtendedMenuType. Vanilla viewers
 * instead receive an ordinary 9-slot chest screen backed by the same inventory.
 */
@Mixin(CookingPotBlock.class)
public abstract class CookingPotVanillaMenuMixin {
    @Redirect(
            method = "useItemOn",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/player/Player;openMenu(Lnet/minecraft/world/MenuProvider;)Ljava/util/OptionalInt;"
            )
    )
    private OptionalInt farmersdelightpatch$openVanillaCookingPotMenu(Player player, MenuProvider provider) {
        if (player instanceof ServerPlayer serverPlayer
                && provider instanceof CookingPotBlockEntity cookingPot
                && !ClientVisualProfileProvider.hasNativeBlockEntityCompatibility(serverPlayer)) {
            return CookingPotVanillaGui.open(serverPlayer, cookingPot);
        }
        return player.openMenu(provider);
    }
}
