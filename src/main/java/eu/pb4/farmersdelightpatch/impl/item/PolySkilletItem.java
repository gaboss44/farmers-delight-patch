package eu.pb4.farmersdelightpatch.impl.item;

import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider;
import eu.pb4.polymer.common.api.PolymerCommonUtils;
import eu.pb4.polymer.core.api.item.PolymerItem;
import it.unimi.dsi.fastutil.booleans.BooleanList;
import net.minecraft.core.HolderLookup;
import vectorwing.farmersdelight.common.registry.ModDataComponents;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;

import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomModelData;

public record PolySkilletItem() implements PolymerItem {

    private boolean usesPolymerPack(PacketContext context) {
        ServerPlayer player = PolymerCommonUtils.getPlayer(context);
        return player != null
                && ClientVisualProfileProvider.getVisualProfile(player)
                == ClientVisualProfileProvider.VisualProfile.POLYMER_PACK;
    }

    @Override
    public void modifyBasePolymerItemStack(ItemStack out, ItemStack stack, PacketContext context,
                                           HolderLookup.Provider lookup) {
        if (!usesPolymerPack(context)) {
            return;
        }

        if (stack.has(ModDataComponents.COOKING_TIME_LENGTH.get())
                && PolymerCommonUtils.getPlayer(context) instanceof ServerPlayer player) {
            var max = stack.getUseDuration(player);
            out.set(DataComponents.MAX_DAMAGE, max);
            out.set(DataComponents.DAMAGE, max - player.getTicksUsingItem());
            out.set(DataComponents.CUSTOM_MODEL_DATA,
                    new CustomModelData(List.of(), BooleanList.of(true), List.of(), List.of()));
        }
    }

    @Override
    public ItemStack getPolymerItemStack(ItemStack itemStack, TooltipFlag tooltipType, PacketContext context,
                                         HolderLookup.Provider lookup) {
        ItemStack out = PolymerItem.super.getPolymerItemStack(itemStack, tooltipType, context, lookup);
        if (!usesPolymerPack(context) && !out.has(DataComponents.CUSTOM_NAME)) {
            out.set(DataComponents.ITEM_NAME, Component.literal("Skillet"));
        }
        return out;
    }

    @Override
    public Item getPolymerItem(ItemStack itemStack, PacketContext packetContext) {
        return usesPolymerPack(packetContext) ? Items.TRIAL_KEY : Items.IRON_INGOT;
    }
}
