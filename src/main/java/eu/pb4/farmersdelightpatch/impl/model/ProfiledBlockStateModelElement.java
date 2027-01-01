package eu.pb4.farmersdelightpatch.impl.model;

import eu.pb4.farmersdelightpatch.impl.block.ClientBlockModelCarrierRegistry;
import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider;
import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider.VisualProfile;
import eu.pb4.polymer.virtualentity.api.elements.ItemDisplayElement;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import org.joml.Quaternionfc;

import java.util.function.Consumer;

/**
 * A single baked Farmer's Delight block-model layer for an adapter whose main
 * BlockModel also contains dynamic ingredient/item displays.
 *
 * <p>Local-asset clients need this layer because the physical packet block is a
 * vanilla carrier. Polymer-pack clients need it only when a complete baked
 * vanilla-state carrier could not be allocated. Vanilla clients never receive
 * an FD item-model reference, while pack clients with a baked carrier do not
 * receive a duplicate display of the same model.</p>
 */
public final class ProfiledBlockStateModelElement extends ItemDisplayElement {
    private final Block sourceBlock;

    public ProfiledBlockStateModelElement(Block sourceBlock, ItemStack modelStack, Quaternionfc rotation) {
        super(modelStack);
        this.sourceBlock = sourceBlock;
        this.setViewRange(100.0f);
        this.setTeleportDuration(0);
        this.setItemDisplayContext(ItemDisplayContext.NONE);
        this.setYaw(180.0f);
        this.setLeftRotation(rotation);
    }

    private boolean shouldShow(ServerPlayer player) {
        VisualProfile profile = ClientVisualProfileProvider.getVisualProfile(player);
        if (profile == VisualProfile.LOCAL_ASSETS) {
            return true;
        }
        return profile == VisualProfile.POLYMER_PACK
                && !ClientBlockModelCarrierRegistry.hasCompleteBakedMapping(sourceBlock);
    }

    @Override
    public void startWatching(ServerPlayer player,
                              Consumer<Packet<ClientGamePacketListener>> packetConsumer) {
        if (shouldShow(player)) {
            super.startWatching(player, packetConsumer);
        }
    }

    @Override
    public void stopWatching(ServerPlayer player,
                             Consumer<Packet<ClientGamePacketListener>> packetConsumer) {
        if (shouldShow(player)) {
            super.stopWatching(player, packetConsumer);
        }
    }
}
