package eu.pb4.farmersdelightpatch.impl.compat;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import eu.pb4.farmersdelightpatch.impl.compat.ClientTranslationsPayload;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;

/**
 * Client companion entrypoint.
 *
 * This class intentionally references only Fabric API and Minecraft classes;
 * it must remain loadable without Polymer present on the client.
 */
public final class ClientCompatInitializer implements ClientModInitializer {
    private static final String CLIENT_MOD_ID = "farmers-delight-patch-client";

    @Override
    public void onInitializeClient() {
        PayloadTypeRegistry.serverboundPlay().register(
                ClientCapabilitiesPayload.TYPE,
                ClientCapabilitiesPayload.CODEC
        );
        PayloadTypeRegistry.clientboundPlay().register(
                ClientTranslationsPayload.TYPE,
                ClientTranslationsPayload.CODEC
        );
        ClientPlayNetworking.registerGlobalReceiver(ClientTranslationsPayload.TYPE,
                (payload, context) -> ClientTranslationStore.replace(payload.translations()));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ClientTranslationStore.clear());

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            if (!ClientPlayNetworking.canSend(ClientCapabilitiesPayload.TYPE)) {
                return;
            }

            String farmersDelightVersion = getModVersion("farmersdelight");
            String patchVersion = getModVersion(CLIENT_MOD_ID);
            if (farmersDelightVersion.equals("unknown") || patchVersion.equals("unknown")) {
                return;
            }

            ClientPlayNetworking.send(new ClientCapabilitiesPayload(
                    ClientCapabilitiesPayload.PROTOCOL_VERSION,
                    farmersDelightVersion,
                    patchVersion,
                    RegistryLayoutFingerprint.calculateBlocks(),
                    RegistryLayoutFingerprint.calculateItems(),
                    RegistryLayoutFingerprint.calculateDataComponents(),
                    RegistryLayoutFingerprint.calculateBlockEntityTypes()
            ));
        });
    }

    private static String getModVersion(String modId) {
        return FabricLoader.getInstance().getModContainer(modId)
                .map(container -> container.getMetadata().getVersion().getFriendlyString())
                .orElse("unknown");
    }
}
