package eu.pb4.farmersdelightpatch.client;

import eu.pb4.farmersdelightpatch.protocol.FarmersDelightPatchProtocol.ClientCapabilitiesQueryPayload;
import eu.pb4.farmersdelightpatch.protocol.FarmersDelightPatchProtocol.ClientCapabilitiesResponsePayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking;
import net.fabricmc.loader.api.FabricLoader;

public final class FarmersDelightPatchClient implements ClientModInitializer {
    private static final String FARMERS_DELIGHT_MOD_ID = "farmersdelight";

    @Override
    public void onInitializeClient() {
        ClientConfigurationNetworking.registerGlobalReceiver(
                ClientCapabilitiesQueryPayload.TYPE,
                (payload, context) -> ClientConfigurationNetworking.send(
                        new ClientCapabilitiesResponsePayload(getInstalledFarmersDelightVersion())
                )
        );
    }

    private static String getInstalledFarmersDelightVersion() {
        return FabricLoader.getInstance()
                .getModContainer(FARMERS_DELIGHT_MOD_ID)
                .orElseThrow(() -> new IllegalStateException(
                        "Farmer's Delight: Refabricated is required by the client companion"
                ))
                .getMetadata()
                .getVersion()
                .getFriendlyString();
    }
}
