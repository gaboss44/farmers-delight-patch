package eu.pb4.farmersdelightpatch.impl.item;

import eu.pb4.farmersdelightpatch.impl.block.ClientBlockModelCarrierRegistry;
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
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import java.util.Set;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import vectorwing.farmersdelight.common.item.RottenTomatoItem;

public record PolyBaseItem(Item item) implements PolymerItem {
    private static final String PROXY_MARKER = "farmersdelight:proxy_item";

    /*
     * Fixed block-state properties are safe only for carriers whose placement
     * algorithm does not calculate orientation, connections, occupancy, or
     * fluid state from the world. Those dynamic carriers keep their existing
     * fallback item and receive the baked state from the authoritative server.
     */
    private static final Set<String> PLACEMENT_CONTEXT_PROPERTIES = Set.of(
            "facing", "horizontal_facing", "axis", "rotation", "half", "part", "shape", "hinge",
            "north", "south", "east", "west", "up", "down", "waterlogged", "occupied",
            "open", "in_wall", "hanging", "face", "attachment", "tip", "thickness",
            "type", "distance", "persistent",
            "unstable", "berries", "eye", "conditional", "disarmed", "orientation"
    );

    @Override
    public Item getPolymerItem(ItemStack itemStack, PacketContext context) {
        if (ClientVisualProfileProvider.hasNativeItemCompatibility(item, context)) {
            return item;
        }

        // In the pack profile, use the exact vanilla item type whose block
        // state is sent for this FD block. This is independent of whether the
        // carrier has placement-context properties (trapdoors, gates, beds,
        // fences); those properties only determine whether BLOCK_STATE can be
        // used for client-side prediction.
        BlockState modelCarrier = modelCarrier(context);
        if (modelCarrier != null && modelCarrier.getBlock().asItem() instanceof BlockItem carrierItem) {
            return carrierItem;
        }
        return VanillaProxyFallbacks.item(itemStack, item);
    }

    private BlockState modelCarrier(PacketContext context) {
        if (ClientVisualProfileProvider.getVisualProfile(context) != VisualProfile.POLYMER_PACK
                || !(item instanceof BlockItem sourceItem)
                || sourceItem.getBlock() instanceof vectorwing.farmersdelight.common.block.FeastBlock
                || sourceItem.getBlock() instanceof vectorwing.farmersdelight.common.block.PieBlock
                || sourceItem.getBlock() instanceof vectorwing.farmersdelight.common.block.state.CanvasSign) {
            return null;
        }

        return ClientBlockModelCarrierRegistry.get(sourceItem.getBlock().defaultBlockState());
    }

    private BlockState predictiveCarrier(PacketContext context) {
        BlockState carrier = modelCarrier(context);
        if (carrier == null || !(carrier.getBlock().asItem() instanceof BlockItem)
                || carrier.getProperties().stream()
                .anyMatch(property -> PLACEMENT_CONTEXT_PROPERTIES.contains(property.getName()))) {
            return null;
        }
        return carrier;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static BlockItemStateProperties itemPlacementProperties(BlockState state) {
        BlockItemStateProperties properties = BlockItemStateProperties.EMPTY;
        for (Property property : state.getProperties()) {
            properties = properties.with(property, state);
        }
        return properties;
    }

    /**
     * The resource-pack profile uses the same vanilla carrier as a packless
     * client. Only its item model differs; no Trial Key is used as a carrier.
     */
    @Override
    public Identifier getPolymerItemModel(ItemStack stack, PacketContext context,
                                          HolderLookup.Provider lookup) {
        VisualProfile profile = ClientVisualProfileProvider.getVisualProfile(context);
        if ((profile != VisualProfile.POLYMER_PACK && profile != VisualProfile.LOCAL_ASSETS)
                || ClientVisualProfileProvider.hasNativeItemCompatibility(item, context)) {
            return null;
        }

        Identifier originalId = BuiltInRegistries.ITEM.getKey(item);
        Identifier originalModel = stack.get(DataComponents.ITEM_MODEL);
        return originalModel != null ? originalModel : originalId;
    }

    @Override
    public ItemStack getPolymerItemStack(ItemStack itemStack, TooltipFlag tooltipType, PacketContext context,
                                         HolderLookup.Provider lookup) {
        if (ClientVisualProfileProvider.hasNativeItemCompatibility(item, context)) {
            return itemStack;
        }

        ItemStack out = PolymerItem.super.getPolymerItemStack(itemStack, tooltipType, context, lookup);
        Identifier originalId = BuiltInRegistries.ITEM.getKey(item);

        // Use vanilla's BLOCK_STATE component for local placement prediction.
        // It selects the already-reserved baked carrier model without adding a
        // packet, a client mixin, or another resource-pack/model synchronization.
        BlockState predictiveCarrier = predictiveCarrier(context);
        if (predictiveCarrier != null && out.getItem() instanceof BlockItem carrierItem
                && carrierItem.getBlock() == predictiveCarrier.getBlock()) {
            BlockItemStateProperties placementProperties = itemPlacementProperties(predictiveCarrier);
            if (!placementProperties.isEmpty()) {
                out.set(DataComponents.BLOCK_STATE, placementProperties);
            }
        }

        // Polymer copied FOOD and CONSUMABLE verbatim from the authoritative
        // server stack. Do not rebuild FOOD here: doing so would discard native
        // consume effects or alter the rule that full players cannot eat it.

        // Placeable meals are cake analogues, not edible inventory foods. Their
        // server-side BlockItem still places the real Farmer's Delight block.
        if (item instanceof BlockItem blockItem
                && (blockItem.getBlock() instanceof vectorwing.farmersdelight.common.block.FeastBlock
                || blockItem.getBlock() instanceof vectorwing.farmersdelight.common.block.PieBlock)) {
            out.set(DataComponents.FOOD, null);
            out.set(DataComponents.CONSUMABLE, null);
        }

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
        String itemPath = BuiltInRegistries.ITEM.getKey(item).getPath();
        return item instanceof BlockItem || item instanceof RottenTomatoItem
                || itemPath.endsWith("canvas_sign");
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
