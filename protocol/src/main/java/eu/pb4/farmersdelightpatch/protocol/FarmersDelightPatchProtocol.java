package eu.pb4.farmersdelightpatch.protocol;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.Objects;

/**
 * Shared wire protocol. Both payloads are registered on both logical sides during
 * common initialization, and are used exclusively during the CONFIGURATION phase.
 */
public final class FarmersDelightPatchProtocol implements ModInitializer {
    @Override
    public void onInitialize() {
        PayloadTypeRegistry.clientboundConfiguration().register(
                ClientCapabilitiesQueryPayload.TYPE,
                ClientCapabilitiesQueryPayload.CODEC
        );
        PayloadTypeRegistry.serverboundConfiguration().register(
                ClientCapabilitiesResponsePayload.TYPE,
                ClientCapabilitiesResponsePayload.CODEC
        );
    }

    /**
     * Server-to-client capability query. Its presence, rather than payload contents,
     * identifies a client that installed the companion protocol.
     */
    public record ClientCapabilitiesQueryPayload() implements CustomPacketPayload {
        public static final Identifier ID = Identifier.fromNamespaceAndPath(
                "farmers-delight-patch",
                "client_capabilities_query"
        );
        public static final Type<ClientCapabilitiesQueryPayload> TYPE = new Type<>(ID);
        public static final ClientCapabilitiesQueryPayload INSTANCE = new ClientCapabilitiesQueryPayload();
        public static final StreamCodec<FriendlyByteBuf, ClientCapabilitiesQueryPayload> CODEC =
                StreamCodec.unit(INSTANCE);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Client-to-server response. The only transmitted capability is the installed
     * Farmer's Delight: Refabricated version string.
     */
    public record ClientCapabilitiesResponsePayload(String farmersDelightVersion)
            implements CustomPacketPayload {
        public static final int MAX_VERSION_LENGTH = 128;
        public static final Identifier ID = Identifier.fromNamespaceAndPath(
                "farmers-delight-patch",
                "client_capabilities"
        );
        public static final Type<ClientCapabilitiesResponsePayload> TYPE = new Type<>(ID);
        public static final StreamCodec<FriendlyByteBuf, ClientCapabilitiesResponsePayload> CODEC =
                StreamCodec.of(
                        (buffer, payload) -> buffer.writeUtf(payload.farmersDelightVersion(), MAX_VERSION_LENGTH),
                        buffer -> new ClientCapabilitiesResponsePayload(buffer.readUtf(MAX_VERSION_LENGTH))
                );

        public ClientCapabilitiesResponsePayload {
            Objects.requireNonNull(farmersDelightVersion, "farmersDelightVersion");
            if (farmersDelightVersion.isBlank() || farmersDelightVersion.length() > MAX_VERSION_LENGTH) {
                throw new IllegalArgumentException("Invalid Farmer's Delight version string length");
            }
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
