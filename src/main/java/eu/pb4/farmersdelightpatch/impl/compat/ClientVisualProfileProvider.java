package eu.pb4.farmersdelightpatch.impl.compat;

import eu.pb4.farmersdelightpatch.impl.FarmersDelightPolymerPatch;
import eu.pb4.polymer.common.api.PolymerCommonUtils;
import eu.pb4.polymer.core.api.utils.PolymerUtils;
import eu.pb4.polymer.resourcepack.api.PolymerResourcePackUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.network.protocol.common.ServerboundResourcePackPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerPlayerConnection;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.fabricmc.loader.api.FabricLoader;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * Resolves visual delivery per player and checks registry compatibility at the
 * granularity required by item stacks and placed blocks.
 */
public final class ClientVisualProfileProvider {
    private static final ConcurrentMap<UUID, ResourcePackState> RESOURCE_PACK_STATES = new ConcurrentHashMap<>();
    private static final ConcurrentMap<UUID, ClientCapabilityReport> CLIENT_CAPABILITIES = new ConcurrentHashMap<>();

    private ClientVisualProfileProvider() {
    }

    public static void register() {
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            UUID playerId = handler.player.getUUID();
            RESOURCE_PACK_STATES.remove(playerId);
            CLIENT_CAPABILITIES.remove(playerId);
        });
    }

    public static void onResourcePackResponse(ServerCommonPacketListenerImpl listener,
                                              ServerboundResourcePackPacket packet) {
        if (!PolymerResourcePackUtils.getMainUuid().equals(packet.id())) {
            return;
        }

        if (!(listener instanceof ServerPlayerConnection playerConnection)) {
            return;
        }

        ServerPlayer player = playerConnection.getPlayer();
        UUID playerId = player.getUUID();

        VisualProfile previousProfile = getVisualProfile(player);
        ResourcePackState next = switch (packet.action()) {
            case ACCEPTED -> ResourcePackState.ACCEPTED;
            case DOWNLOADED -> ResourcePackState.DOWNLOADED;
            case SUCCESSFULLY_LOADED -> ResourcePackState.LOADED;
            case DECLINED -> ResourcePackState.DECLINED;
            case FAILED_DOWNLOAD, INVALID_URL, FAILED_RELOAD, DISCARDED -> ResourcePackState.FAILED;
        };

        if (next == ResourcePackState.NOT_REQUESTED) {
            RESOURCE_PACK_STATES.remove(playerId);
        } else {
            RESOURCE_PACK_STATES.put(playerId, next);
        }

        if (previousProfile != getVisualProfile(player)) {
            PolymerUtils.reloadLevel(player);
        }
    }

    /**
     * Stores the optional client's claimed versions and independent registry
     * fingerprints. A registry mismatch disables only the corresponding raw
     * representation; it does not discard the client's local mod assets.
     */
    public static void onClientCapabilities(ServerPlayer player, ClientCapabilitiesPayload payload) {
        if (payload.protocolVersion() != ClientCapabilitiesPayload.PROTOCOL_VERSION) {
            FarmersDelightPolymerPatch.LOGGER.warn(
                    "Ignoring incompatible client capability protocol {} from {} (expected {})",
                    payload.protocolVersion(),
                    player.getGameProfile().name(),
                    ClientCapabilitiesPayload.PROTOCOL_VERSION
            );
            return;
        }

        String serverFarmersDelightVersion = getLocalModVersion("farmersdelight");
        String serverPatchVersion = getLocalModVersion(FarmersDelightPolymerPatch.MOD_ID);

        boolean versionsMatch = !serverFarmersDelightVersion.equals("unknown")
                && !serverPatchVersion.equals("unknown")
                && serverFarmersDelightVersion.equals(payload.farmersDelightVersion())
                && serverPatchVersion.equals(payload.patchVersion());

        boolean blockRegistryMatches = RegistryLayoutFingerprint.calculateBlocks()
                .equals(payload.blockRegistryFingerprint());
        boolean itemRegistryMatches = RegistryLayoutFingerprint.calculateItems()
                .equals(payload.itemRegistryFingerprint());
        boolean dataComponentRegistryMatches = RegistryLayoutFingerprint.calculateDataComponents()
                .equals(payload.dataComponentRegistryFingerprint());

        VisualProfile previousProfile = getVisualProfile(player);
        ClientCapabilityReport report = new ClientCapabilityReport(
                payload.farmersDelightVersion(),
                payload.patchVersion(),
                payload.blockRegistryFingerprint(),
                payload.itemRegistryFingerprint(),
                payload.dataComponentRegistryFingerprint(),
                versionsMatch,
                blockRegistryMatches,
                itemRegistryMatches,
                dataComponentRegistryMatches
        );
        CLIENT_CAPABILITIES.put(player.getUUID(), report);

        VisualProfile selectedProfile = getVisualProfile(player);
        FarmersDelightPolymerPatch.LOGGER.info(
                "Client capability report from {}: Farmer's Delight {}, patch {}, versions match: {}, block registry matches: {}, item registry matches: {}, data component registry matches: {}, visual profile: {}",
                player.getGameProfile().name(),
                payload.farmersDelightVersion(),
                payload.patchVersion(),
                versionsMatch,
                blockRegistryMatches,
                itemRegistryMatches,
                dataComponentRegistryMatches,
                selectedProfile
        );

        if (previousProfile != selectedProfile) {
            PolymerUtils.reloadLevel(player);
        } else if (report.hasAnyNativeRegistryCompatibility()) {
            // A profile can remain LOCAL_ASSETS while one registry category is
            // native-compatible. Refresh chunks/inventory so that category
            // switches to its original registry entries immediately.
            PolymerUtils.reloadLevel(player);
        }
    }

    public static ClientCapabilityReport getClientCapabilityReport(ServerPlayer player) {
        return CLIENT_CAPABILITIES.get(player.getUUID());
    }

    public static boolean hasMatchingNativeClientCandidate(ServerPlayer player) {
        ClientCapabilityReport report = getClientCapabilityReport(player);
        return report != null && report.versionsMatchServer() && report.registryLayoutMatchesServer();
    }

    public static boolean hasMatchingLocalAssetsClientCandidate(ServerPlayer player) {
        ClientCapabilityReport report = getClientCapabilityReport(player);
        return report != null && report.versionsMatchServer();
    }

    public static boolean hasNativeBlockCompatibility(ServerPlayer player) {
        ClientCapabilityReport report = getClientCapabilityReport(player);
        return report != null && report.versionsMatchServer() && report.blockRegistryMatchesServer();
    }

    public static boolean hasNativeBlockCompatibility(PacketContext context) {
        ServerPlayer player = PolymerCommonUtils.getPlayer(context);
        return player != null && hasNativeBlockCompatibility(player);
    }

    public static boolean hasNativeItemCompatibility(ServerPlayer player) {
        ClientCapabilityReport report = getClientCapabilityReport(player);
        return report != null && report.versionsMatchServer()
                && report.itemRegistryMatchesServer()
                && report.dataComponentRegistryMatchesServer();
    }

    public static boolean hasNativeItemCompatibility(PacketContext context) {
        ServerPlayer player = PolymerCommonUtils.getPlayer(context);
        return player != null && hasNativeItemCompatibility(player);
    }

    private static String getLocalModVersion(String modId) {
        return FabricLoader.getInstance().getModContainer(modId)
                .map(container -> container.getMetadata().getVersion().getFriendlyString())
                .orElse("unknown");
    }

    public static ResourcePackState getResourcePackState(ServerPlayer player) {
        return RESOURCE_PACK_STATES.getOrDefault(player.getUUID(), ResourcePackState.NOT_REQUESTED);
    }

    public static VisualProfile getVisualProfile(ServerPlayer player) {
        if (hasMatchingNativeClientCandidate(player)) {
            return VisualProfile.NATIVE;
        }
        if (hasMatchingLocalAssetsClientCandidate(player)) {
            return VisualProfile.LOCAL_ASSETS;
        }
        return toVisualProfile(getResourcePackState(player));
    }

    public static VisualProfile getVisualProfile(PacketContext context) {
        ServerPlayer player = PolymerCommonUtils.getPlayer(context);
        return player == null ? VisualProfile.VANILLA : getVisualProfile(player);
    }

    public static boolean usesPolymerPack(PacketContext context) {
        return getVisualProfile(context) == VisualProfile.POLYMER_PACK;
    }

    private static VisualProfile toVisualProfile(ResourcePackState state) {
        return state == ResourcePackState.LOADED ? VisualProfile.POLYMER_PACK : VisualProfile.VANILLA;
    }

    public record ClientCapabilityReport(
            String farmersDelightVersion,
            String patchVersion,
            String blockRegistryFingerprint,
            String itemRegistryFingerprint,
            String dataComponentRegistryFingerprint,
            boolean versionsMatchServer,
            boolean blockRegistryMatchesServer,
            boolean itemRegistryMatchesServer,
            boolean dataComponentRegistryMatchesServer
    ) {
        public boolean registryLayoutMatchesServer() {
            return blockRegistryMatchesServer
                    && itemRegistryMatchesServer
                    && dataComponentRegistryMatchesServer;
        }

        public boolean hasAnyNativeRegistryCompatibility() {
            return versionsMatchServer
                    && (blockRegistryMatchesServer
                    || (itemRegistryMatchesServer && dataComponentRegistryMatchesServer));
        }
    }

    public enum ResourcePackState {
        NOT_REQUESTED,
        ACCEPTED,
        DOWNLOADED,
        LOADED,
        DECLINED,
        FAILED
    }

    public enum VisualProfile {
        VANILLA,
        POLYMER_PACK,
        LOCAL_ASSETS,
        NATIVE
    }
}
