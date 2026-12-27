package eu.pb4.farmersdelightpatch.impl.compat;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Optional capability report sent by the Polymer-free client companion.
 * Shared by the server and client modules and implemented using vanilla
 * custom payload types and Fabric networking only.
 */
public record ClientCapabilitiesPayload(
        int protocolVersion,
        String farmersDelightVersion,
        String patchVersion,
        String blockRegistryFingerprint,
        String itemRegistryFingerprint,
        String dataComponentRegistryFingerprint,
        String blockEntityTypeRegistryFingerprint
) implements CustomPacketPayload {
    public static final int PROTOCOL_VERSION = 5;
    public static final Type<ClientCapabilitiesPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath("farmers-delight-polymer-patch", "client_capabilities")
    );

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientCapabilitiesPayload> CODEC =
            StreamCodec.of(
                    (buffer, payload) -> {
                        buffer.writeVarInt(payload.protocolVersion());
                        buffer.writeUtf(payload.farmersDelightVersion(), 64);
                        buffer.writeUtf(payload.patchVersion(), 64);
                        buffer.writeUtf(payload.blockRegistryFingerprint(), 64);
                        buffer.writeUtf(payload.itemRegistryFingerprint(), 64);
                        buffer.writeUtf(payload.dataComponentRegistryFingerprint(), 64);
                        buffer.writeUtf(payload.blockEntityTypeRegistryFingerprint(), 64);
                    },
                    buffer -> {
                        int protocolVersion = buffer.readVarInt();
                        String farmersDelightVersion = buffer.readUtf(64);
                        String patchVersion = buffer.readUtf(64);
                        String blockRegistryFingerprint = buffer.readUtf(64);
                        String itemRegistryFingerprint = buffer.readUtf(64);
                        String dataComponentRegistryFingerprint = buffer.readUtf(64);
                        // Protocol v4 clients do not include a block-entity type fingerprint.
                        String blockEntityTypeRegistryFingerprint = protocolVersion >= 5
                                ? buffer.readUtf(64)
                                : "";
                        return new ClientCapabilitiesPayload(
                                protocolVersion,
                                farmersDelightVersion,
                                patchVersion,
                                blockRegistryFingerprint,
                                itemRegistryFingerprint,
                                dataComponentRegistryFingerprint,
                                blockEntityTypeRegistryFingerprint
                        );
                    }
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
