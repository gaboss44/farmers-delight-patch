package eu.pb4.farmersdelightpatch.impl.item;

import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider;
import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider.VisualProfile;
import eu.pb4.farmersdelightpatch.impl.config.VisualResourceConfig;
import eu.pb4.polymer.common.api.PolymerCommonUtils;
import eu.pb4.polymer.core.api.item.PolymerItem;
import it.unimi.dsi.fastutil.booleans.BooleanList;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomModelData;
import vectorwing.farmersdelight.common.registry.ModDataComponents;

import java.util.List;

public record PolySkilletItem() implements PolymerItem {
    private static final Identifier ID = Identifier.fromNamespaceAndPath("farmersdelight", "skillet");

    private boolean usesPolymerPack(net.fabricmc.fabric.api.networking.v1.context.PacketContext context) {
        ServerPlayer player = PolymerCommonUtils.getPlayer(context);
        return player != null
                && ClientVisualProfileProvider.getVisualProfile(player) == VisualProfile.POLYMER_PACK;
    }

    @Override
    public void modifyBasePolymerItemStack(ItemStack out, ItemStack stack,
                                           net.fabricmc.fabric.api.networking.v1.context.PacketContext context,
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
    public Item getPolymerItem(ItemStack itemStack,
                               net.fabricmc.fabric.api.networking.v1.context.PacketContext packetContext) {
        if (ClientVisualProfileProvider.hasNativeItemCompatibility(packetContext)) {
            Item nativeItem = BuiltInRegistries.ITEM.getValue(ID);
            return nativeItem != null ? nativeItem : Items.TRIAL_KEY;
        }

        VisualProfile profile = ClientVisualProfileProvider.getVisualProfile(packetContext);
        Item fallback = switch (profile) {
            case POLYMER_PACK, LOCAL_ASSETS -> Items.TRIAL_KEY;
            case NATIVE -> {
                Item nativeItem = BuiltInRegistries.ITEM.getValue(ID);
                yield nativeItem != null ? nativeItem : Items.TRIAL_KEY;
            }
            case VANILLA -> Items.IRON_INGOT;
        };
        if (profile == VisualProfile.NATIVE || profile == VisualProfile.LOCAL_ASSETS) {
            return fallback;
        }
        return VisualResourceConfig.itemReplacement(ID, profile, fallback);
    }

    @Override
    public Identifier getPolymerItemModel(ItemStack stack,
                                          net.fabricmc.fabric.api.networking.v1.context.PacketContext context,
                                          HolderLookup.Provider lookup) {
        VisualProfile profile = ClientVisualProfileProvider.getVisualProfile(context);
        if (ClientVisualProfileProvider.hasNativeItemCompatibility(context)
                || profile == VisualProfile.VANILLA || profile == VisualProfile.NATIVE) {
            return null;
        }
        if (profile == VisualProfile.LOCAL_ASSETS) {
            Identifier nativeModel = stack.get(DataComponents.ITEM_MODEL);
            return nativeModel != null ? nativeModel : ID;
        }
        Identifier configuredModel = VisualResourceConfig.itemModel(ID, profile);
        return configuredModel != null ? configuredModel : PolymerItem.super.getPolymerItemModel(stack, context, lookup);
    }

    @Override
    public ItemStack getPolymerItemStack(ItemStack itemStack, TooltipFlag tooltipType,
                                         net.fabricmc.fabric.api.networking.v1.context.PacketContext context,
                                         HolderLookup.Provider lookup) {
        VisualProfile profile = ClientVisualProfileProvider.getVisualProfile(context);
        ItemStack out = PolymerItem.super.getPolymerItemStack(itemStack, tooltipType, context, lookup);
        if (ClientVisualProfileProvider.hasNativeItemCompatibility(context)
                || profile == VisualProfile.NATIVE || profile == VisualProfile.LOCAL_ASSETS) {
            return out;
        }
        if (!out.has(DataComponents.CUSTOM_NAME)) {
            String configuredName = VisualResourceConfig.itemDisplayName(ID, profile);
            if (configuredName != null) {
                out.set(DataComponents.ITEM_NAME, Component.literal(configuredName));
            } else if (profile == VisualProfile.VANILLA) {
                out.set(DataComponents.ITEM_NAME, Component.literal("Skillet"));
            }
        }
        return out;
    }
}
