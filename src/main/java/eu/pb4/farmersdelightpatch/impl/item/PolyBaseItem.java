package eu.pb4.farmersdelightpatch.impl.item;

import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider;
import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider.VisualProfile;
import eu.pb4.farmersdelightpatch.impl.compat.VanillaProxyFallbacks;
import eu.pb4.farmersdelightpatch.impl.config.TranslationConfig;
import eu.pb4.polymer.core.api.item.PolymerItem;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import vectorwing.farmersdelight.common.item.RottenTomatoItem;

public record PolyBaseItem(Item item) implements PolymerItem {
    private static final String PROXY_MARKER = "farmersdelight:proxy_item";

    @Override
    public Item getPolymerItem(ItemStack itemStack, PacketContext context) {
        if (ClientVisualProfileProvider.hasNativeItemCompatibility(context)) {
            return item;
        }
        return VanillaProxyFallbacks.item(itemStack, item);
    }

    /**
     * The resource-pack profile uses the same vanilla carrier as a packless
     * client. Only its item model differs; no Trial Key is used as a carrier.
     */
    @Override
    public Identifier getPolymerItemModel(ItemStack stack, PacketContext context,
                                          HolderLookup.Provider lookup) {
        if (!ClientVisualProfileProvider.usesPolymerPack(context)
                || ClientVisualProfileProvider.hasNativeItemCompatibility(context)) {
            return null;
        }

        Identifier originalId = BuiltInRegistries.ITEM.getKey(item);
        // Straw Bed deliberately uses the vanilla red-bed item model. Its placed
        // block has a separate Polymer blockstate carrier for the Farmer's Delight
        // model, so the held/inventory item must not inherit the FD model here.
        if ("farmersdelight".equals(originalId.getNamespace())
                && "straw_bed".equals(originalId.getPath())) {
            return null;
        }

        Identifier originalModel = stack.get(DataComponents.ITEM_MODEL);
        return originalModel != null ? originalModel : originalId;
    }

    @Override
    public ItemStack getPolymerItemStack(ItemStack itemStack, TooltipFlag tooltipType, PacketContext context,
                                         HolderLookup.Provider lookup) {
        if (ClientVisualProfileProvider.hasNativeItemCompatibility(context)) {
            return itemStack;
        }

        ItemStack out = PolymerItem.super.getPolymerItemStack(itemStack, tooltipType, context, lookup);
        Identifier originalId = BuiltInRegistries.ITEM.getKey(item);
        if ("farmersdelight".equals(originalId.getNamespace())) {
            ServerPlayer player = eu.pb4.polymer.common.api.PolymerCommonUtils.getPlayer(context);
            VisualProfile profile = ClientVisualProfileProvider.getVisualProfile(context);
            String configured = TranslationConfig.itemDisplayName(originalId, player, profile);
            if (!out.has(DataComponents.CUSTOM_NAME)) {
                out.set(DataComponents.ITEM_NAME, Component.literal(
                        configured != null ? configured : displayName(originalId.getPath())));
            }
            // Polymer's own $polymer:stack payload is retained. The extra marker
            // makes this client-side analogue distinct from a genuine vanilla stack.
            net.minecraft.world.item.component.CustomData.update(
                    DataComponents.CUSTOM_DATA, out,
                    tag -> tag.putString(PROXY_MARKER, originalId.toString())
            );
        }
        return out;
    }

    private static String displayName(String path) {
        StringBuilder out = new StringBuilder();
        for (String word : path.split("_")) {
            if (word.isEmpty()) continue;
            if (!out.isEmpty()) out.append(' ');
            out.append(Character.toUpperCase(word.charAt(0)));
            if (word.length() > 1) out.append(word.substring(1));
        }
        return out.isEmpty() ? "Farmer's Delight item" : out.toString();
    }

    @Override
    public boolean isPolymerBlockInteraction(BlockState state, ServerPlayer player, InteractionHand hand,
                                             ItemStack stack, ServerLevel world, BlockHitResult hit,
                                             InteractionResult actionResult) {
        return item instanceof BlockItem || item instanceof RottenTomatoItem;
    }

    @Override
    public boolean isIgnoringBlockInteractionPlaySoundExceptedEntity(BlockState state, ServerPlayer player,
                                                                      InteractionHand hand, ItemStack stack,
                                                                      ServerLevel world, BlockHitResult hit) {
        // Vanilla BlockItems already predict their placement sound. Non-placeable
        // analogues still need the server echo to preserve the original use feedback.
        return !(getPolymerItem(stack, player.connection.getPacketContext()) instanceof BlockItem);
    }
}
