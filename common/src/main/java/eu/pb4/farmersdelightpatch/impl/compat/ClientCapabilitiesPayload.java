package eu.pb4.farmersdelightpatch.impl.compat;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Optional client capability report exchanged during CONFIGURATION. */
public record ClientCapabilitiesPayload(
        int protocolVersion,
        String farmersDelightVersion,
        String patchVersion,
        String blockRegistryFingerprint,
        String itemRegistryFingerprint,
        String dataComponentRegistryFingerprint,
        String blockEntityTypeRegistryFingerprint,
        String entityTypeRegistryFingerprint,
        String particleRegistryFingerprint
) implements CustomPacketPayload {
    public static final int PROTOCOL_VERSION = 7;
    public static final Type<ClientCapabilitiesPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath("farmers-delight-polymer-patch", "client_capabilities")
    );

    // Configuration payloads use FriendlyByteBuf rather than the registry-aware
    // buffer reserved for PLAY payloads.
    public static final StreamCodec<FriendlyByteBuf, ClientCapabilitiesPayload> CODEC =
            StreamCodec.of(
                    (buffer, payload) -> {
                        buffer.writeVarInt(payload.protocolVersion());
                        buffer.writeUtf(payload.farmersDelightVersion(), 64);
                        buffer.writeUtf(payload.patchVersion(), 64);
                        buffer.writeUtf(payload.blockRegistryFingerprint(), 64);
                        buffer.writeUtf(payload.itemRegistryFingerprint(), 64);
                        buffer.writeUtf(payload.dataComponentRegistryFingerprint(), 64);
                        buffer.writeUtf(payload.blockEntityTypeRegistryFingerprint(), 64);
                        buffer.writeUtf(payload.entityTypeRegistryFingerprint(), 64);
                        buffer.writeUtf(payload.particleRegistryFingerprint(), 64);
                    },
                    buffer -> new ClientCapabilitiesPayload(
                            buffer.readVarInt(),
                            buffer.readUtf(64),
                            buffer.readUtf(64),
                            buffer.readUtf(64),
                            buffer.readUtf(64),
                            buffer.readUtf(64),
                            buffer.readUtf(64),
                            buffer.readUtf(64),
                            buffer.readUtf(64)
                    )
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
