package eu.pb4.farmersdelightpatch.impl.item;

import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider;
import eu.pb4.polymer.common.api.PolymerCommonUtils;
import eu.pb4.polymer.core.api.item.PolymerItem;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import vectorwing.farmersdelight.common.item.RottenTomatoItem;

public record PolyBaseItem(Item item) implements PolymerItem {
    @Override
    public Item getPolymerItem(ItemStack itemStack, PacketContext packetContext) {
        if (usesPolymerPack(packetContext)) {
            return Items.TRIAL_KEY;
        }

        return getVanillaFallback(itemStack);
    }

    /**
     * A vanilla fallback must not retain a Farmer's Delight item-model
     * identifier. Otherwise the fallback item ID is vanilla but the client
     * still attempts to resolve an unavailable modded model.
     */
    @Override
    public Identifier getPolymerItemModel(ItemStack stack, PacketContext context, HolderLookup.Provider lookup) {
        return usesPolymerPack(context) ? PolymerItem.super.getPolymerItemModel(stack, context, lookup) : null;
    }

    @Override
    public ItemStack getPolymerItemStack(ItemStack itemStack, TooltipFlag tooltipType, PacketContext context,
                                         HolderLookup.Provider lookup) {
        ItemStack out = PolymerItem.super.getPolymerItemStack(itemStack, tooltipType, context, lookup);
        if (!usesPolymerPack(context) && !out.has(DataComponents.CUSTOM_NAME)) {
            out.set(DataComponents.ITEM_NAME, Component.literal(getFallbackName()));
        }
        return out;
    }

    private boolean usesPolymerPack(PacketContext context) {
        ServerPlayer player = PolymerCommonUtils.getPlayer(context);
        return player != null
                && ClientVisualProfileProvider.getVisualProfile(player)
                == ClientVisualProfileProvider.VisualProfile.POLYMER_PACK;
    }

    private Item getVanillaFallback(ItemStack stack) {
        if (item instanceof RottenTomatoItem) {
            return Items.SNOWBALL;
        }

        if (item instanceof BlockItem) {
            String path = BuiltInRegistries.ITEM.getKey(item).getPath();
            return switch (path) {
                case "stove", "feast", "apple_pie", "sweet_berry_cheesecake",
                     "chocolate_pie", "shepherds_pie" -> Items.CAMPFIRE;
                case "rice" -> Items.KELP;
                case "wild_rice" -> Items.SEAGRASS;
                case "rope" -> Items.VINE;
                case "canvas_sign", "canvas_wall_sign", "hanging_canvas_sign",
                     "wall_hanging_canvas_sign" -> Items.OAK_SIGN;
                case "cutting_board", "skillet", "canvas_rug", "half_tatami_mat",
                     "full_tatami_mat", "safety_net" -> Items.OAK_TRAPDOOR;
                default -> Items.OAK_PLANKS;
            };
        }

        if (stack.has(DataComponents.FOOD)) {
            return Items.BREAD;
        }

        return Items.STICK;
    }

    private String getFallbackName() {
        String path = BuiltInRegistries.ITEM.getKey(item).getPath();
        String[] words = path.replace('_', ' ').split(" ");
        StringBuilder name = new StringBuilder();

        for (String word : words) {
            if (word.isEmpty()) {
                continue;
            }
            if (!name.isEmpty()) {
                name.append(' ');
            }
            name.append(Character.toUpperCase(word.charAt(0)));
            if (word.length() > 1) {
                name.append(word.substring(1));
            }
        }

        return name.isEmpty() ? "Farmer's Delight item" : name.toString();
    }

    @Override
    public boolean isPolymerBlockInteraction(BlockState state, ServerPlayer player, InteractionHand hand,
                                             ItemStack stack, ServerLevel world, BlockHitResult blockHitResult,
                                             InteractionResult actionResult) {
        return item instanceof BlockItem || item instanceof RottenTomatoItem;
    }

    @Override
    public boolean isIgnoringBlockInteractionPlaySoundExceptedEntity(BlockState state, ServerPlayer player,
                                                                      InteractionHand hand, ItemStack stack,
                                                                      ServerLevel world,
                                                                      BlockHitResult blockHitResult) {
        return item instanceof BlockItem;
    }
}
