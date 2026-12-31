package eu.pb4.farmersdelightpatch.impl.compat;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Requests the optional Farmer's Delight capability report during CONFIGURATION. */
public record ClientCapabilitiesRequestPayload() implements CustomPacketPayload {
    public static final Type<ClientCapabilitiesRequestPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath("farmers-delight-polymer-patch", "client_capabilities_request")
    );

    public static final StreamCodec<FriendlyByteBuf, ClientCapabilitiesRequestPayload> CODEC =
            StreamCodec.unit(new ClientCapabilitiesRequestPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
