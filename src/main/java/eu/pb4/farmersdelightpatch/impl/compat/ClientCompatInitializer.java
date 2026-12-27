package eu.pb4.farmersdelightpatch.impl.compat;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;

/**
 * Client companion entrypoint.
 *
 * This class intentionally references only Fabric API and Minecraft classes;
 * it must remain loadable without Polymer present on the client.
 */
public final class ClientCompatInitializer implements ClientModInitializer {
    private static final String MOD_ID = "farmers-delight-polymer-patch";

    @Override
    public void onInitializeClient() {
        PayloadTypeRegistry.playC2S().register(
                ClientCapabilitiesPayload.TYPE,
                ClientCapabilitiesPayload.CODEC
        );

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            if (!ClientPlayNetworking.canSend(ClientCapabilitiesPayload.TYPE)) {
                return;
            }

            String farmersDelightVersion = getModVersion("farmersdelight");
            String patchVersion = getModVersion(MOD_ID);
            if (farmersDelightVersion.equals("unknown") || patchVersion.equals("unknown")) {
                return;
            }

            String registryFingerprint = RegistryLayoutFingerprint.calculate();
            handler.send(new ServerboundCustomPayloadPacket(new ClientCapabilitiesPayload(
                    farmersDelightVersion,
                    patchVersion,
                    registryFingerprint
            )));
        });
    }

    private static String getModVersion(String modId) {
        return FabricLoader.getInstance().getModContainer(modId)
                .map(container -> container.getMetadata().getVersion().getFriendlyString())
                .orElse("unknown");
    }
}
