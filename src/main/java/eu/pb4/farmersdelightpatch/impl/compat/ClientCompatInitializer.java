package eu.pb4.farmersdelightpatch.impl.compat;

import eu.pb4.farmersdelightpatch.impl.FarmersDelightPolymerPatch;
import eu.pb4.polymer.networking.api.client.PolymerClientNetworking;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;

/**
 * Announces only the exact client mod versions that this patch needs to know.
 *
 * The payload is sent only when Polymer's early handshake confirms that the
 * connected server registered the same versioned protocol.
 */
public final class ClientCompatInitializer implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            int supportedVersion = PolymerClientNetworking.getSupportedVersion(
                    ClientCapabilitiesPayload.TYPE.id()
            );
            if (supportedVersion != ClientCapabilitiesPayload.PROTOCOL_VERSION) {
                return;
            }

            String farmersDelightVersion = getModVersion("farmersdelight");
            String patchVersion = getModVersion(FarmersDelightPolymerPatch.MOD_ID);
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
