package eu.pb4.farmersdelightpatch.impl.model;

import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider;
import eu.pb4.polymer.virtualentity.api.elements.ItemDisplayElement;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemDisplayContext;

import java.util.function.Consumer;

/**
 * A workstation ingredient/item display for clients that cannot render the
 * original Farmer's Delight block entity. Native-compatible clients already
 * render these contents through Farmer's Delight's own block-entity renderer.
 */
public final class ProfiledWorkstationItemDisplayElement extends ItemDisplayElement {
    public ProfiledWorkstationItemDisplayElement() {
        this.setDisplaySize(2, 2);
        this.setViewRange(0.8f);
        this.setItemDisplayContext(ItemDisplayContext.FIXED);
        this.setTeleportDuration(1);
        this.setInvisible(true);
    }

    private static boolean shouldShow(ServerPlayer player) {
        return !ClientVisualProfileProvider.hasNativeBlockEntityCompatibility(player);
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
