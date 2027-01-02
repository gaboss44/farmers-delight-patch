package eu.pb4.farmersdelightpatch.impl.content;

import eu.pb4.polymer.core.api.item.PolymerItem;
import eu.pb4.polymer.core.api.utils.PolymerSyncedObject;
import eu.pb4.farmersdelightpatch.impl.profile.ClientProfileNegotiation.ClientContentProfile;
import eu.pb4.farmersdelightpatch.impl.profile.ClientProfileNegotiation.ResourceCategory;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import java.util.List;

public final class ItemRule extends ResourceRule<Item> implements PolymerItem {
    private final PolymerItem polymerFallback;
    private final Item vanillaFallback;

    private ItemRule(Item item, PolymerItem fallback, Item vanillaFallback, String minimumNativeVersion) {
        super(item, BuiltInRegistries.ITEM.getKey(item), ResourceCategory.ITEM, minimumNativeVersion);
        this.polymerFallback = fallback;
        this.vanillaFallback = vanillaFallback;
    }

    public static ItemRule register(Item item) {
        return register(item, Items.PAPER, ResourceRule.DEFAULT_NATIVE_VERSION);
    }

    public static ItemRule register(Item item, Item vanillaFallback) {
        return register(item, vanillaFallback, ResourceRule.DEFAULT_NATIVE_VERSION);
    }

    public static ItemRule register(Item item, Item vanillaFallback, String minimumNativeVersion) {
        Object overlay = PolymerSyncedObject.getSyncedObject(BuiltInRegistries.ITEM, item);
        if (!(overlay instanceof PolymerItem polymerItem)) {
            throw new IllegalStateException("Missing PolymerItem fallback for Farmer's Delight item "
                    + BuiltInRegistries.ITEM.getKey(item));
        }
        ItemRule rule = new ItemRule(item, polymerItem, vanillaFallback, minimumNativeVersion);
        PolymerItem.registerOverlay(item, rule);
        AdaptiveContentRegistry.register(rule);
        return rule;
    }

    public PolymerItem polymerFallback() { return this.polymerFallback; }
    public Item vanillaFallback() { return this.vanillaFallback; }

    @Override
    public Item getPolymerItem(ItemStack stack, PacketContext context) {
        return switch (this.resolveFor(context)) {
            case NATIVE -> this.resource();
            case PACK -> this.polymerFallback.getPolymerItem(stack, context);
            case VANILLA -> this.vanillaFallback;
        };
    }

    @Override
    public ItemStack getPolymerItemStack(ItemStack stack, TooltipFlag tooltipType, PacketContext context, HolderLookup.Provider lookup) {
        if (this.resolveFor(context) == ClientContentProfile.NATIVE) return stack.copy();
        return PolymerItem.super.getPolymerItemStack(stack, tooltipType, context, lookup);
    }

    @Override
    public @org.jspecify.annotations.Nullable Identifier getPolymerItemModel(
            ItemStack stack, PacketContext context, HolderLookup.Provider lookup
    ) {
        return switch (this.resolveFor(context)) {
            case NATIVE -> stack.get(DataComponents.ITEM_MODEL);
            case PACK -> this.polymerFallback.getPolymerItemModel(stack, context, lookup);
            case VANILLA -> null;
        };
    }

    @Override
    public void modifyBasePolymerItemStack(ItemStack out, ItemStack stack, PacketContext context, HolderLookup.Provider lookup) {
        if (this.resolveFor(context) == ClientContentProfile.PACK) {
            this.polymerFallback.modifyBasePolymerItemStack(out, stack, context, lookup);
        }
    }

    @Override
    public void modifyClientTooltip(List<Component> tooltip, ItemStack stack, PacketContext context) {
        if (this.resolveFor(context) == ClientContentProfile.PACK) {
            this.polymerFallback.modifyClientTooltip(tooltip, stack, context);
        }
    }

    @Override
    public boolean shouldStorePolymerItemStackCount() {
        return this.polymerFallback.shouldStorePolymerItemStackCount();
    }

    @Override
    public boolean canSyncRawToClient(PacketContext context) {
        return this.resolveFor(context) == ClientContentProfile.NATIVE;
    }

    @Override
    public boolean handleMiningOnServer(ItemStack tool, BlockState state, net.minecraft.core.BlockPos pos, ServerPlayer player) {
        return this.resolveFor(player) != ClientContentProfile.NATIVE
                && this.polymerFallback.handleMiningOnServer(tool, state, pos, player);
    }

    @Override
    public boolean isPolymerBlockInteraction(BlockState state, ServerPlayer player, InteractionHand hand, ItemStack stack, ServerLevel world, BlockHitResult hit, InteractionResult result) {
        return this.resolveFor(player) != ClientContentProfile.NATIVE
                && this.polymerFallback.isPolymerBlockInteraction(state, player, hand, stack, world, hit, result);
    }

    @Override
    public boolean isPolymerEntityInteraction(ServerPlayer player, InteractionHand hand, ItemStack stack, ServerLevel world, Entity entity, InteractionResult result) {
        return this.resolveFor(player) != ClientContentProfile.NATIVE
                && this.polymerFallback.isPolymerEntityInteraction(player, hand, stack, world, entity, result);
    }

    @Override
    public boolean isPolymerItemInteraction(ServerPlayer player, InteractionHand hand, ItemStack stack, ServerLevel world, InteractionResult result) {
        return this.resolveFor(player) != ClientContentProfile.NATIVE
                && this.polymerFallback.isPolymerItemInteraction(player, hand, stack, world, result);
    }

    @Override
    public boolean isIgnoringBlockInteractionPlaySoundExceptedEntity(BlockState state, ServerPlayer player, InteractionHand hand, ItemStack stack, ServerLevel world, BlockHitResult hit) {
        return this.resolveFor(player) != ClientContentProfile.NATIVE
                && this.polymerFallback.isIgnoringBlockInteractionPlaySoundExceptedEntity(state, player, hand, stack, world, hit);
    }

    @Override
    public boolean isIgnoringItemInteractionPlaySoundExceptedEntity(ServerPlayer player, InteractionHand hand, ItemStack stack, ServerLevel world) {
        return this.resolveFor(player) != ClientContentProfile.NATIVE
                && this.polymerFallback.isIgnoringItemInteractionPlaySoundExceptedEntity(player, hand, stack, world);
    }

    @Override
    public ItemStack getDecodedItemStack(ItemStack clientItem, ItemStack out, PacketContext context, HolderLookup.Provider lookup) {
        return this.resolveFor(context) == ClientContentProfile.NATIVE
                ? out : this.polymerFallback.getDecodedItemStack(clientItem, out, context, lookup);
    }
}
