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
 * Tracks the detailed response to Polymer's main server resource pack.
 *
 * Polymer's public hasMainPack API intentionally exposes a boolean. That boolean
 * becomes true for ACCEPTED and DOWNLOADED as well as SUCCESSFULLY_LOADED, so it
 * cannot alone be used to decide whether custom assets are available to a player.
 */
public final class ClientVisualProfileProvider {
    private static final ConcurrentMap<UUID, ResourcePackState> RESOURCE_PACK_STATES = new ConcurrentHashMap<>();
    private static final ConcurrentMap<UUID, ClientCapabilityReport> CLIENT_CAPABILITIES = new ConcurrentHashMap<>();

    private ClientVisualProfileProvider() {
    }

    /**
     * Installs lifecycle cleanup for per-player profile state.
     * Call once from the mod initializer.
     */
    public static void register() {
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            UUID playerId = handler.player.getUUID();
            RESOURCE_PACK_STATES.remove(playerId);
            CLIENT_CAPABILITIES.remove(playerId);
        });
    }

    /**
     * Records a resource-pack response. This is called by ResourcePackStatusMixin
     * after Polymer has processed the same packet.
     */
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

        // A matching client companion takes precedence over pack acceptance.
        // Compare resolved profiles so a resource-pack transition cannot override
        // the modded-assets profile.
        if (previousProfile != getVisualProfile(player)) {
            PolymerUtils.reloadLevel(player);
        }
    }

    /**
     * Stores the optional client's claimed mod versions. Exact version matches
     * enable mod-local asset rendering through vanilla-safe item/block proxies;
     * raw registry passthrough remains disabled.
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
        String serverRegistryFingerprint = RegistryLayoutFingerprint.calculate();
        boolean registryLayoutMatches = serverRegistryFingerprint.equals(payload.registryFingerprint());

        VisualProfile previousProfile = getVisualProfile(player);
        CLIENT_CAPABILITIES.put(player.getUUID(), new ClientCapabilityReport(
                payload.farmersDelightVersion(),
                payload.patchVersion(),
                payload.registryFingerprint(),
                versionsMatch,
                registryLayoutMatches
        ));

        VisualProfile selectedProfile = getVisualProfile(player);
        FarmersDelightPolymerPatch.LOGGER.info(
                "Client capability report from {}: Farmer's Delight {}, patch {}, versions match: {}, registry layout matches: {}, visual profile: {} (modded registry passthrough disabled)",
                player.getGameProfile().name(),
                payload.farmersDelightVersion(),
                payload.patchVersion(),
                versionsMatch,
                registryLayoutMatches,
                selectedProfile
        );

        if (previousProfile != selectedProfile) {
            // Resend existing chunks using virtual mod assets now that the
            // optional companion has identified a compatible client.
            PolymerUtils.reloadLevel(player);
        }
    }

    public static ClientCapabilityReport getClientCapabilityReport(ServerPlayer player) {
        return CLIENT_CAPABILITIES.get(player.getUUID());
    }

    /**
     * Returns whether the player has the exact Farmer's Delight and companion
     * versions required by this patch.
     *
     * This enables the native-assets visual profile, not raw registry
     * passthrough. Items and placed-block models are still transmitted using
     * vanilla registry entries, so the Registry Sync Manipulator's server-only
     * ordering does not need to match the client. The registry fingerprint is
     * retained as a diagnostic for any future raw-registry integration.
     */
    public static boolean hasMatchingNativeClientCandidate(ServerPlayer player) {
        ClientCapabilityReport report = getClientCapabilityReport(player);
        return report != null && report.versionsMatchServer();
    }

    private static String getLocalModVersion(String modId) {
        return FabricLoader.getInstance().getModContainer(modId)
                .map(container -> container.getMetadata().getVersion().getFriendlyString())
                .orElse("unknown");
    }

    public static ResourcePackState getResourcePackState(ServerPlayer player) {
        return RESOURCE_PACK_STATES.getOrDefault(player.getUUID(), ResourcePackState.NOT_REQUESTED);
    }

    /**
     * Resolve profiles in strict priority order:
     * 1. Exact companion versions: use local Farmer's Delight assets with
     *    vanilla-safe Polymer representations.
     * 2. No compatible companion, but Polymer's pack fully loaded: use the
     *    server-generated Polymer assets.
     * 3. Otherwise: use the configured vanilla representation.
     *
     * The native-assets profile never sends modded registry IDs.
     */
    public static VisualProfile getVisualProfile(ServerPlayer player) {
        if (hasMatchingNativeClientCandidate(player)) {
            return VisualProfile.NATIVE;
        }
        return toVisualProfile(getResourcePackState(player));
    }

    /**
     * Resolves the profile for a Polymer packet callback. Missing packet/player
     * context always resolves to the vanilla-safe representation.
     */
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
            String registryFingerprint,
            boolean versionsMatchServer,
            boolean registryLayoutMatchesServer
    ) {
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
        NATIVE
    }
}
