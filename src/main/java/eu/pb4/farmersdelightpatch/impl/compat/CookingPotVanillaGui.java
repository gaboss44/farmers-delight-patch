package eu.pb4.farmersdelightpatch.impl.compat;

import eu.pb4.sgui.api.gui.SimpleGui;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.entity.BlockEntity;
import vectorwing.farmersdelight.common.block.entity.CookingPotBlockEntity;
import vectorwing.farmersdelight.common.block.entity.container.CookingPotMealSlot;
import vectorwing.farmersdelight.common.block.entity.container.CookingPotResultSlot;
import vectorwing.farmersdelight.refabricated.inventory.ItemHandlerSlot;

import java.util.OptionalInt;

/**
 * A vanilla-compatible, one-row chest view of the Farmer's Delight cooking pot.
 * The nine slots are the real server-side slots: inputs, meal display, serving
 * container and output. The native CookingPotMenu remains unchanged for clients
 * that have the required Farmer's Delight registries.
 */
public final class CookingPotVanillaGui {
    private CookingPotVanillaGui() {
    }

    public static OptionalInt open(ServerPlayer player, CookingPotBlockEntity pot) {
        var inventory = pot.getInventory();
        var pos = pot.getBlockPos();
        var gui = new SimpleGui(MenuType.GENERIC_9x1, player, false) {
            @Override
            public boolean stillValid() {
                BlockEntity current = player.level().getBlockEntity(pos);
                return current == pot && player.distanceToSqr(Vec3.atCenterOf(pos)) <= 64.0;
            }
        };

        gui.setTitle(Component.literal("Cooking Pot"));

        for (int i = 0; i < CookingPotBlockEntity.MEAL_DISPLAY_SLOT; i++) {
            gui.setSlot(i, new ItemHandlerSlot(inventory, i, 8 + i * 18, 18));
        }
        gui.setSlot(CookingPotBlockEntity.MEAL_DISPLAY_SLOT,
                new CookingPotMealSlot(inventory, CookingPotBlockEntity.MEAL_DISPLAY_SLOT,
                        8 + CookingPotBlockEntity.MEAL_DISPLAY_SLOT * 18, 18));
        gui.setSlot(CookingPotBlockEntity.CONTAINER_SLOT,
                new ItemHandlerSlot(inventory, CookingPotBlockEntity.CONTAINER_SLOT,
                        8 + CookingPotBlockEntity.CONTAINER_SLOT * 18, 18));
        gui.setSlot(CookingPotBlockEntity.OUTPUT_SLOT,
                new CookingPotResultSlot(player, pot, inventory, CookingPotBlockEntity.OUTPUT_SLOT,
                        8 + CookingPotBlockEntity.OUTPUT_SLOT * 18, 18));

        return gui.open() ? OptionalInt.of(gui.getSyncId()) : OptionalInt.empty();
    }
}
