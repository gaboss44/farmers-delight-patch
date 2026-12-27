package eu.pb4.farmersdelightpatch.impl.compat;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.LinkedHashMap;
import java.util.Map;

/** Localized translation dictionary sent only to clients with the companion mod. */
public record ClientTranslationsPayload(Map<String, String> translations) implements CustomPacketPayload {
    public static final Type<ClientTranslationsPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath("farmers-delight-polymer-patch", "translations")
    );

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientTranslationsPayload> CODEC = StreamCodec.of(
            (buffer, payload) -> {
                if (payload.translations().size() > 4096) {
                    throw new IllegalArgumentException("Translation payload exceeds 4096 entries");
                }
                buffer.writeVarInt(payload.translations().size());
                payload.translations().forEach((key, value) -> {
                    buffer.writeUtf(key, 256);
                    buffer.writeUtf(value, 1024);
                });
            },
            buffer -> {
                int count = buffer.readVarInt();
                if (count < 0 || count > 4096) {
                    throw new IllegalArgumentException("Invalid translation payload entry count: " + count);
                }
                Map<String, String> values = new LinkedHashMap<>(count);
                for (int i = 0; i < count; i++) {
                    values.put(buffer.readUtf(256), buffer.readUtf(1024));
                }
                return new ClientTranslationsPayload(Map.copyOf(values));
            }
    );

    public ClientTranslationsPayload {
        translations = Map.copyOf(translations);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
