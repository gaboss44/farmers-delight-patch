package eu.pb4.farmersdelightpatch.impl.compat;

import eu.pb4.polymer.networking.api.ContextByteBuf;
import eu.pb4.polymer.networking.api.PolymerNetworking;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Optional client capability announcement.
 *
 * The packet is registered through Polymer's versioned networking protocol,
 * so clients only send it to servers that explicitly advertise this channel.
 */
public record ClientCapabilitiesPayload(
        String farmersDelightVersion,
        String patchVersion,
        String registryFingerprint
) implements CustomPacketPayload {
    public static final int PROTOCOL_VERSION = 2;
    public static final Type<ClientCapabilitiesPayload> TYPE =
            PolymerNetworking.id("farmers-delight-polymer-patch", "client_capabilities");

    public static final StreamCodec<ContextByteBuf, ClientCapabilitiesPayload> CODEC =
            StreamCodec.of(
                    (buffer, payload) -> {
                        buffer.writeUtf(payload.farmersDelightVersion(), 64);
                        buffer.writeUtf(payload.patchVersion(), 64);
                        buffer.writeUtf(payload.registryFingerprint(), 128);
                    },
                    buffer -> new ClientCapabilitiesPayload(
                            buffer.readUtf(64),
                            buffer.readUtf(64),
                            buffer.readUtf(128)
                    )
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
