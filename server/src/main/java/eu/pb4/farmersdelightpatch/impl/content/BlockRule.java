package eu.pb4.farmersdelightpatch.impl.content;

import eu.pb4.factorytools.api.block.FactoryBlock;
import eu.pb4.polymer.core.api.block.PolymerBlock;
import eu.pb4.polymer.core.api.utils.PolymerSyncedObject;
import eu.pb4.polymer.virtualentity.api.BlockWithElementHolder;
import eu.pb4.polymer.virtualentity.api.ElementHolder;
import eu.pb4.polymer.virtualentity.api.elements.AbstractElement;
import eu.pb4.polymer.virtualentity.api.elements.VirtualElement;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import eu.pb4.farmersdelightpatch.impl.profile.ClientProfileNegotiation.ClientContentProfile;
import eu.pb4.farmersdelightpatch.impl.profile.ClientProfileNegotiation.ResourceCategory;

public class BlockRule extends ResourceRule<Block> implements FactoryBlock {
    protected final FactoryBlock polymerFallback;

    protected BlockRule(Block block, FactoryBlock polymerFallback) {
        super(block, BuiltInRegistries.BLOCK.getKey(block), ResourceCategory.BLOCK);
        this.polymerFallback = polymerFallback;
    }

    protected BlockRule(Block block, FactoryBlock polymerFallback, String minimumNativeVersion) {
        super(block, BuiltInRegistries.BLOCK.getKey(block), ResourceCategory.BLOCK, minimumNativeVersion);
        this.polymerFallback = polymerFallback;
    }

    public static BlockRule register(Block block) {
        return register(block, ResourceRule.DEFAULT_NATIVE_VERSION);
    }

    public static BlockRule register(Block block, String minimumNativeVersion) {
        BlockRule rule = new BlockRule(block, requireFallback(block), minimumNativeVersion);
        rule.install();
        return rule;
    }

    protected static FactoryBlock requireFallback(Block block) {
        Object overlay = PolymerSyncedObject.getSyncedObject(BuiltInRegistries.BLOCK, block);
        if (!(overlay instanceof FactoryBlock factoryBlock)) {
            throw new IllegalStateException("Missing FactoryBlock fallback for Farmer's Delight block "
                    + BuiltInRegistries.BLOCK.getKey(block));
        }
        return factoryBlock;
    }

    protected final void install() {
        PolymerBlock.registerOverlay(this.resource(), this);
        BlockWithElementHolder.registerOverlay(this.resource(), this);
        AdaptiveContentRegistry.register(this);
    }

    public FactoryBlock polymerFallback() { return this.polymerFallback; }

    public BlockState clientState(BlockState actualState, PacketContext context) {
        return this.getPolymerBlockState(actualState, context);
    }

    public record ModelView(net.minecraft.resources.Identifier id, boolean resourcePackRequired) {}

    public ModelView modelFor(ClientContentProfile profile) {
        return new ModelView(this.resourceModelId(), profile == ClientContentProfile.PACK);
    }

    @Override
    public BlockState getPolymerBlockState(BlockState state, @Nullable PacketContext context) {
        return this.resolveFor(context) == ClientContentProfile.NATIVE
                ? state : this.polymerFallback.getPolymerBlockState(state, context);
    }

    @Override
    public BlockState getPolymerBreakEventBlockState(BlockState state, PacketContext context) {
        return this.resolveFor(context) == ClientContentProfile.NATIVE
                ? state : this.polymerFallback.getPolymerBreakEventBlockState(state, context);
    }

    @Override
    public void onPolymerBlockSend(BlockState state, BlockPos.MutableBlockPos pos, ServerPlayer player) {
        if (this.resolveFor(player) != ClientContentProfile.NATIVE) {
            this.polymerFallback.onPolymerBlockSend(state, pos, player);
        }
    }

    @Override
    public boolean forceLightUpdates(BlockState state) {
        return this.polymerFallback.forceLightUpdates(state);
    }

    @Override
    public boolean forceLightInsideBlock(BlockState state) {
        return this.polymerFallback.forceLightInsideBlock(state);
    }

    @Override
    public boolean handleMiningOnServer(ItemStack tool, BlockState state, BlockPos pos, ServerPlayer player) {
        return this.resolveFor(player) != ClientContentProfile.NATIVE
                && this.polymerFallback.handleMiningOnServer(tool, state, pos, player);
    }

    @Override
    public boolean isPolymerBlockInteraction(
            BlockState state, ServerPlayer player, InteractionHand hand, ItemStack stack,
            ServerLevel world, BlockHitResult hit, InteractionResult result
    ) {
        return this.resolveFor(player) != ClientContentProfile.NATIVE
                && this.polymerFallback.isPolymerBlockInteraction(state, player, hand, stack, world, hit, result);
    }

    @Override
    public boolean isIgnoringBlockInteractionPlaySoundExceptedEntity(
            BlockState state, ServerPlayer player, InteractionHand hand, ItemStack stack,
            ServerLevel world, BlockHitResult hit
    ) {
        return this.resolveFor(player) != ClientContentProfile.NATIVE
                && this.polymerFallback.isIgnoringBlockInteractionPlaySoundExceptedEntity(
                        state, player, hand, stack, world, hit
                );
    }

    @Override
    public boolean playSoundToSelf(BlockState state, ServerPlayer player, ServerLevel world, BlockPos pos) {
        return this.resolveFor(player) != ClientContentProfile.NATIVE
                && this.polymerFallback.playSoundToSelf(state, player, world, pos);
    }

    @Override
    public boolean overridePlayerCollisionsWithPolymer(
            BlockGetter level, BlockPos pos, BlockState state, ServerPlayer player
    ) {
        return this.resolveFor(player) != ClientContentProfile.NATIVE
                && this.polymerFallback.overridePlayerCollisionsWithPolymer(level, pos, state, player);
    }

    @Override
    public @Nullable ElementHolder createElementHolder(ServerLevel world, BlockPos pos, BlockState initialState) {
        ElementHolder holder = this.polymerFallback.createElementHolder(world, pos, initialState);
        if (holder != null) {
            for (VirtualElement element : holder.getElements()) {
                if (element instanceof AbstractElement abstractElement) {
                    abstractElement.setVisibilityPredicate(player ->
                            this.resolveFor(player) == ClientContentProfile.PACK);
                }
            }
        }
        return holder;
    }

    @Override
    public Vec3 getElementHolderOffset(ServerLevel world, BlockPos pos, BlockState state) {
        return this.polymerFallback.getElementHolderOffset(world, pos, state);
    }

    @Override
    public boolean tickElementHolder(ServerLevel world, BlockPos pos, BlockState state) {
        return this.polymerFallback.tickElementHolder(world, pos, state);
    }

    @Override
    public boolean canSyncRawToClient(PacketContext context) {
        return this.resolveFor(context) == ClientContentProfile.NATIVE;
    }
}
