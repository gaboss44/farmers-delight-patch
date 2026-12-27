package eu.pb4.farmersdelightpatch.impl.compat;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Optional capability report sent by the Polymer-free client companion.
 *
 * This protocol deliberately uses Fabric/Minecraft networking only so the
 * client artifact has no compile-time or runtime dependency on Polymer.
 */
public record ClientCapabilitiesPayload(
        int protocolVersion,
        String farmersDelightVersion,
        String patchVersion,
        String registryFingerprint
) implements CustomPacketPayload {
    public static final int PROTOCOL_VERSION = 3;
    public static final Type<ClientCapabilitiesPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath("farmers-delight-polymer-patch", "client_capabilities")
    );

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientCapabilitiesPayload> CODEC =
            StreamCodec.of(
                    (buffer, payload) -> {
                        buffer.writeVarInt(payload.protocolVersion());
                        buffer.writeUtf(payload.farmersDelightVersion(), 64);
                        buffer.writeUtf(payload.patchVersion(), 64);
                        buffer.writeUtf(payload.registryFingerprint(), 128);
                    },
                    buffer -> new ClientCapabilitiesPayload(
                            buffer.readVarInt(),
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
