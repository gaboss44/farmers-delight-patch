package eu.pb4.farmersdelightpatch.impl.compat;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Optional client companion. It uses Fabric's CONFIGURATION networking only
 * and intentionally has no Polymer dependency.
 */
public final class ClientCompatInitializer implements ClientModInitializer {
    private static final String CLIENT_MOD_ID = "farmers-delight-patch-client";
    private static final Logger LOGGER = LoggerFactory.getLogger(CLIENT_MOD_ID);

    private static ClientCapabilitiesPayload localCapabilities;

    @Override
    public void onInitializeClient() {
        PayloadTypeRegistry.serverboundConfiguration().register(
                ClientCapabilitiesPayload.TYPE, ClientCapabilitiesPayload.CODEC
        );
        PayloadTypeRegistry.clientboundConfiguration().register(
                ClientCapabilitiesRequestPayload.TYPE, ClientCapabilitiesRequestPayload.CODEC
        );

        // Compute registry layouts once, after mod initialization. The config
        // request handler only sends this immutable cached result.
        localCapabilities = createLocalCapabilities();
        ClientConfigurationNetworking.registerGlobalReceiver(
                ClientCapabilitiesRequestPayload.TYPE,
                (payload, context) -> {
                    if (ClientConfigurationNetworking.canSend(ClientCapabilitiesPayload.TYPE)) {
                        ClientConfigurationNetworking.send(localCapabilities);
                    }
                }
        );

        PayloadTypeRegistry.clientboundPlay().register(
                ClientTranslationsPayload.TYPE, ClientTranslationsPayload.CODEC
        );
        ClientPlayNetworking.registerGlobalReceiver(
                ClientTranslationsPayload.TYPE,
                (payload, context) -> ClientTranslationStore.replace(payload.translations())
        );
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ClientTranslationStore.clear());
    }

    private static ClientCapabilitiesPayload createLocalCapabilities() {
        String farmersDelightVersion = getModVersion("farmersdelight");
        String patchVersion = getModVersion(CLIENT_MOD_ID);

        try {
            return new ClientCapabilitiesPayload(
                    ClientCapabilitiesPayload.PROTOCOL_VERSION,
                    farmersDelightVersion,
                    patchVersion,
                    RegistryLayoutFingerprint.calculateBlocks(),
                    RegistryLayoutFingerprint.calculateItems(),
                    RegistryLayoutFingerprint.calculateDataComponents(),
                    RegistryLayoutFingerprint.calculateBlockEntityTypes(),
                    RegistryLayoutFingerprint.calculateEntityTypes(),
                    RegistryLayoutFingerprint.calculateParticles()
            );
        } catch (Throwable exception) {
            // Always answer the server's configuration task. Empty fingerprints
            // safely select a fallback profile instead of leaving the login stuck.
            LOGGER.warn("Could not calculate Farmer's Delight client registry fingerprints; using fallback compatibility.", exception);
            return new ClientCapabilitiesPayload(
                    ClientCapabilitiesPayload.PROTOCOL_VERSION,
                    farmersDelightVersion,
                    patchVersion,
                    "", "", "", "", "", ""
            );
        }
    }

    private static String getModVersion(String modId) {
        return FabricLoader.getInstance().getModContainer(modId)
                .map(container -> container.getMetadata().getVersion().getFriendlyString())
                .orElse("unknown");
    }
}
