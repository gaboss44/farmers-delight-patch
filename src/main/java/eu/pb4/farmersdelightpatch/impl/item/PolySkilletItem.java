package eu.pb4.farmersdelightpatch.impl.item;

import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider;
import eu.pb4.farmersdelightpatch.impl.block.ClientBlockModelCarrierRegistry;
import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider.VisualProfile;
import eu.pb4.farmersdelightpatch.impl.config.TranslationConfig;
import eu.pb4.polymer.common.api.PolymerCommonUtils;
import eu.pb4.polymer.core.api.item.PolymerItem;
import it.unimi.dsi.fastutil.booleans.BooleanList;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.CustomData;
import vectorwing.farmersdelight.common.registry.ModDataComponents;
import vectorwing.farmersdelight.common.registry.ModBlocks;
import vectorwing.farmersdelight.common.registry.ModItems;

import java.util.List;

public record PolySkilletItem() implements PolymerItem {
    private static final Identifier ID = Identifier.fromNamespaceAndPath("farmersdelight", "skillet");
    private static final String PROXY_MARKER = "farmersdelight:proxy_item";

    private boolean usesPolymerPack(PacketContext context) {
        return ClientVisualProfileProvider.usesPolymerPack(context)
                && !ClientVisualProfileProvider.hasNativeItemCompatibility(ModItems.SKILLET.get(), context);
    }

    private boolean usesVisualAssets(PacketContext context) {
        VisualProfile profile = ClientVisualProfileProvider.getVisualProfile(context);
        return (profile == VisualProfile.POLYMER_PACK || profile == VisualProfile.LOCAL_ASSETS)
                && !ClientVisualProfileProvider.hasNativeItemCompatibility(ModItems.SKILLET.get(), context);
    }

    @Override
    public void modifyBasePolymerItemStack(ItemStack out, ItemStack stack, PacketContext context,
                                           HolderLookup.Provider lookup) {
        if (ClientVisualProfileProvider.hasNativeItemCompatibility(ModItems.SKILLET.get(), context)
                || !(PolymerCommonUtils.getPlayer(context) instanceof ServerPlayer player)
                || !stack.has(ModDataComponents.COOKING_TIME_LENGTH.get())) {
            return;
        }

        // The same trapdoor carrier used by the placed skillet block exposes
        // the cooking progress through vanilla's durability bar.
        int max = stack.getUseDuration(player);
        out.set(DataComponents.MAX_DAMAGE, max);
        out.set(DataComponents.DAMAGE, Math.max(0, max - player.getTicksUsingItem()));
        if (usesVisualAssets(context)) {
            out.set(DataComponents.CUSTOM_MODEL_DATA,
                    new CustomModelData(List.of(), BooleanList.of(true), List.of(), List.of()));
        }
    }

    @Override
    public Item getPolymerItem(ItemStack itemStack, PacketContext context) {
        if (ClientVisualProfileProvider.hasNativeItemCompatibility(ModItems.SKILLET.get(), context)) {
            return itemStack.getItem();
        }

        if (usesPolymerPack(context)) {
            BlockState carrier = ClientBlockModelCarrierRegistry.get(
                    ModBlocks.SKILLET.get().defaultBlockState());
            if (carrier != null && carrier.getBlock().asItem() instanceof BlockItem carrierItem) {
                // Match the exact reserved trapdoor block used by the placed
                // skillet, not merely another trapdoor from the packless path.
                return carrierItem;
            }
        }

        // Without the pack, SkilletBlock's adapter sends an oak trapdoor.
        return Blocks.OAK_TRAPDOOR.asItem();
    }

    @Override
    public Identifier getPolymerItemModel(ItemStack stack, PacketContext context,
                                          HolderLookup.Provider lookup) {
        return usesVisualAssets(context) ? ID : null;
    }

    @Override
    public ItemStack getPolymerItemStack(ItemStack itemStack, TooltipFlag tooltipType,
                                         PacketContext context, HolderLookup.Provider lookup) {
        if (ClientVisualProfileProvider.hasNativeItemCompatibility(ModItems.SKILLET.get(), context)) {
            return itemStack;
        }

        ItemStack out = PolymerItem.super.getPolymerItemStack(itemStack, tooltipType, context, lookup);
        ServerPlayer player = PolymerCommonUtils.getPlayer(context);
        String configured = TranslationConfig.itemDisplayName(ID, player,
                ClientVisualProfileProvider.getVisualProfile(context));
        if (!out.has(DataComponents.CUSTOM_NAME)) {
            out.set(DataComponents.ITEM_NAME,
                    Component.literal(configured != null ? configured : "Skillet"));
        }
        CustomData.update(DataComponents.CUSTOM_DATA, out,
                tag -> tag.putString(PROXY_MARKER, ID.toString()));
        return out;
    }
}
