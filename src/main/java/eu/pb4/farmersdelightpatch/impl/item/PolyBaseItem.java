package eu.pb4.farmersdelightpatch.impl.item;

import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider;
import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider.VisualProfile;
import eu.pb4.farmersdelightpatch.impl.config.VisualResourceConfig;
import eu.pb4.farmersdelightpatch.impl.config.TranslationConfig;
import eu.pb4.polymer.common.api.PolymerCommonUtils;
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
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import vectorwing.farmersdelight.common.item.RottenTomatoItem;

public record PolyBaseItem(Item item) implements PolymerItem {
    @Override
    public Item getPolymerItem(ItemStack itemStack, PacketContext packetContext) {
        if (ClientVisualProfileProvider.hasNativeItemCompatibility(packetContext)) {
            return item;
        }

        VisualProfile profile = ClientVisualProfileProvider.getVisualProfile(packetContext);
        Item fallback = switch (profile) {
            case POLYMER_PACK, LOCAL_ASSETS -> Items.TRIAL_KEY;
            case NATIVE -> item;
            case VANILLA -> getVanillaFallback(itemStack);
        };

        if (profile == VisualProfile.NATIVE || profile == VisualProfile.LOCAL_ASSETS) {
            return fallback;
        }

        return VisualResourceConfig.itemReplacement(BuiltInRegistries.ITEM.getKey(item), profile, fallback);
    }

    /**
     * A packless fallback must never retain a Farmer's Delight model identifier.
     */
    @Override
    public Identifier getPolymerItemModel(ItemStack stack, PacketContext context, HolderLookup.Provider lookup) {
        VisualProfile profile = ClientVisualProfileProvider.getVisualProfile(context);
        if (ClientVisualProfileProvider.hasNativeItemCompatibility(context)
                || profile == VisualProfile.VANILLA || profile == VisualProfile.NATIVE) {
            return null;
        }

        if (profile == VisualProfile.LOCAL_ASSETS) {
            Identifier nativeModel = stack.get(DataComponents.ITEM_MODEL);
            return nativeModel != null ? nativeModel : BuiltInRegistries.ITEM.getKey(item);
        }

        Identifier configuredModel = VisualResourceConfig.itemModel(BuiltInRegistries.ITEM.getKey(item), profile);
        return configuredModel != null ? configuredModel : PolymerItem.super.getPolymerItemModel(stack, context, lookup);
    }

    @Override
    public ItemStack getPolymerItemStack(ItemStack itemStack, TooltipFlag tooltipType, PacketContext context,
                                         HolderLookup.Provider lookup) {
        VisualProfile profile = ClientVisualProfileProvider.getVisualProfile(context);
        ItemStack out = PolymerItem.super.getPolymerItemStack(itemStack, tooltipType, context, lookup);
        if (ClientVisualProfileProvider.hasNativeItemCompatibility(context)
                || profile == VisualProfile.NATIVE || profile == VisualProfile.LOCAL_ASSETS) {
            return out;
        }

        Identifier originalId = BuiltInRegistries.ITEM.getKey(item);
        if ("farmersdelight".equals(originalId.getNamespace())
                && !out.has(DataComponents.CUSTOM_NAME)
                && !out.has(DataComponents.ITEM_NAME)) {
            var player = PolymerCommonUtils.getPlayer(context);
            String translatedName;
            if (TranslationConfig.hasItemTranslationRule(originalId)) {
                // An explicit send_to exclusion must not be bypassed by a legacy visual name.
                translatedName = TranslationConfig.itemDisplayName(originalId, player, profile);
            } else {
                translatedName = VisualResourceConfig.itemDisplayName(originalId, profile);
            }
            if (translatedName != null) {
                out.set(DataComponents.ITEM_NAME, Component.literal(translatedName));
            } else if (profile == VisualProfile.VANILLA
                    && !TranslationConfig.hasItemTranslationRule(originalId)) {
                out.set(DataComponents.ITEM_NAME, Component.literal(getFallbackName()));
            }
        }
        return out;
    }

    private Item getVanillaFallback(ItemStack stack) {
        String path = BuiltInRegistries.ITEM.getKey(item).getPath();
        if (path.equals("wild_tomatoes")) {
            return Items.AZURE_BLUET;
        }
        if (item instanceof RottenTomatoItem) {
            return Items.SNOWBALL;
        }

        if (item instanceof BlockItem) {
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
        // If the client sees a placeable block item, it predicts the placement
        // sound. Let vanilla exclude the actor from the server sound packet.
        // Inert carriers such as TRIAL_KEY cannot predict it, so Polymer must
        // keep the server sound for that player.
        return !(getPolymerItem(stack, player.connection.getPacketContext()) instanceof BlockItem);
    }
}
