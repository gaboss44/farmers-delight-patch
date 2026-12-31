package eu.pb4.farmersdelightpatch.impl.compat;

import eu.pb4.farmersdelightpatch.impl.FarmersDelightPolymerPatch;
import eu.pb4.polymer.common.api.PolymerCommonUtils;
import eu.pb4.polymer.core.api.utils.PolymerUtils;
import eu.pb4.polymer.resourcepack.api.PolymerResourcePackUtils;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.network.protocol.common.ServerboundResourcePackPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerPlayerConnection;
import net.minecraft.world.level.block.state.BlockState;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.fabricmc.loader.api.FabricLoader;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * Resolves visual delivery per player and tracks resource-pack acceptance
 * across both configuration and play phases.
 */
public final class ClientVisualProfileProvider {
    private static final ConcurrentMap<UUID, ResourcePackState> RESOURCE_PACK_STATES = new ConcurrentHashMap<>();
    private static final ConcurrentMap<UUID, ClientCapabilityReport> CLIENT_CAPABILITIES = new ConcurrentHashMap<>();

    // Coalesce full chunk-view refreshes after profile changes. At most one player
    // is refreshed per tick, and only after the initial login/chunk stream settles.
    private static final ConcurrentMap<UUID, Integer> PENDING_LEVEL_REFRESHES = new ConcurrentHashMap<>();
    private static final int LEVEL_REFRESH_DELAY_TICKS = 20;

    private ClientVisualProfileProvider() {
    }

    public static void register() {
        // AutoHost sends Polymer's main pack during the configuration phase,
        // before the ServerPlayer/ServerPlayerConnection exists. The dedicated
        // configuration listener mixin records that response by profile UUID.
        // The UUID state is deliberately retained when the player enters play.
        //
        // The initial pack profile is already known before the first play-phase
        // chunk stream. Do not reload the entire player view from JOIN: doing so
        // duplicates the initial chunk work during concurrent logins.
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer player = handler.player;
            ResourcePackState packState = getResourcePackState(player);
            VisualProfile profile = getVisualProfile(player);

            FarmersDelightPolymerPatch.LOGGER.info(
                    "Initial visual profile for {}: Polymer main pack state {}, selected profile {}",
                    player.getGameProfile().name(),
                    packState,
                    profile
            );
        });

        // Capability reports arrive in play after the initial chunk stream has
        // started. Delay their required refresh, merge repeated requests, and
        // stagger different players so simultaneous joins cannot enqueue several
        // full tracking-view walks in the same tick.
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            UUID readyPlayerId = null;

            for (var entry : PENDING_LEVEL_REFRESHES.entrySet()) {
                int remaining = entry.getValue();
                if (remaining <= 0) {
                    readyPlayerId = entry.getKey();
                    break;
                }
                PENDING_LEVEL_REFRESHES.replace(entry.getKey(), remaining, remaining - 1);
            }

            if (readyPlayerId != null && PENDING_LEVEL_REFRESHES.remove(readyPlayerId) != null) {
                ServerPlayer player = server.getPlayerList().getPlayer(readyPlayerId);
                if (player != null) {
                    FarmersDelightPolymerPatch.LOGGER.info(
                            "Refreshing chunk view for {} after client profile negotiation",
                            player.getGameProfile().name()
                    );
                    PolymerUtils.reloadLevel(player);
                }
            }
        });

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            UUID playerId = handler.player.getUUID();
            RESOURCE_PACK_STATES.remove(playerId);
            CLIENT_CAPABILITIES.remove(playerId);
            PENDING_LEVEL_REFRESHES.remove(playerId);
        });
    }

    private static void scheduleLevelRefresh(ServerPlayer player) {
        UUID playerId = player.getUUID();
        if (PENDING_LEVEL_REFRESHES.putIfAbsent(playerId, LEVEL_REFRESH_DELAY_TICKS) == null) {
            FarmersDelightPolymerPatch.LOGGER.info(
                    "Scheduled a deferred chunk-view refresh for {} after client profile negotiation",
                    player.getGameProfile().name()
            );
        }
    }

    /**
     * Records a main-pack response while the player is still in configuration.
     * This phase has a GameProfile but no ServerPlayer, so the response must be
     * stored by UUID and consumed later by getVisualProfile(ServerPlayer).
     */
    public static void onConfigurationResourcePackResponse(UUID playerId,
                                                           ServerboundResourcePackPacket packet) {
        if (!PolymerResourcePackUtils.getMainUuid().equals(packet.id())) {
            return;
        }

        ResourcePackState next = toResourcePackState(packet.action());
        ResourcePackState previous = RESOURCE_PACK_STATES.put(playerId, next);
        if (previous != next) {
            FarmersDelightPolymerPatch.LOGGER.info(
                    "Polymer main resource-pack response during configuration for {}: {} (state {})",
                    playerId,
                    packet.action(),
                    next
            );
        }
    }

    /**
     * Records main-pack responses received after a ServerPlayer exists (for
     * example, when an administrator re-sends the pack during play).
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
        VisualProfile previousProfile = getVisualProfile(player);
        ResourcePackState next = toResourcePackState(packet.action());
        ResourcePackState previousState = RESOURCE_PACK_STATES.put(player.getUUID(), next);

        if (previousState != next) {
            FarmersDelightPolymerPatch.LOGGER.info(
                    "Polymer main resource-pack response from {}: {} (state {})",
                    player.getGameProfile().name(),
                    packet.action(),
                    next
            );
        }

        VisualProfile selectedProfile = getVisualProfile(player);
        if (previousProfile != selectedProfile) {
            FarmersDelightPolymerPatch.LOGGER.info(
                    "Visual profile changed for {} after resource-pack response: {} -> {}",
                    player.getGameProfile().name(),
                    previousProfile,
                    selectedProfile
            );
            scheduleLevelRefresh(player);
        }
    }

    private static ResourcePackState toResourcePackState(ServerboundResourcePackPacket.Action action) {
        return switch (action) {
            case ACCEPTED -> ResourcePackState.ACCEPTED;
            case DOWNLOADED -> ResourcePackState.DOWNLOADED;
            case SUCCESSFULLY_LOADED -> ResourcePackState.LOADED;
            case DECLINED -> ResourcePackState.DECLINED;
            case FAILED_DOWNLOAD, INVALID_URL, FAILED_RELOAD, DISCARDED -> ResourcePackState.FAILED;
        };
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

        long fingerprintStartNanos = System.nanoTime();
        FarmersDelightPolymerPatch.LOGGER.info(
                "Received client capability report from {}; calculating registry fingerprints",
                player.getGameProfile().name()
        );

        String serverFarmersDelightVersion = getLocalModVersion("farmersdelight");
        String serverPatchVersion = getLocalModVersion(FarmersDelightPolymerPatch.MOD_ID);

        boolean versionsMatch = !serverFarmersDelightVersion.equals("unknown")
                && !serverPatchVersion.equals("unknown")
                && serverFarmersDelightVersion.equals(payload.farmersDelightVersion())
                && serverPatchVersion.equals(payload.patchVersion());

        boolean blockRegistryMatches = RegistryLayoutFingerprint.calculateBlocks()
                .equals(payload.blockRegistryFingerprint());
        boolean blockEntityTypeRegistryMatches = RegistryLayoutFingerprint.calculateBlockEntityTypes()
                .equals(payload.blockEntityTypeRegistryFingerprint());
        boolean itemRegistryMatches = RegistryLayoutFingerprint.calculateItems()
                .equals(payload.itemRegistryFingerprint());
        boolean dataComponentRegistryMatches = RegistryLayoutFingerprint.calculateDataComponents()
                .equals(payload.dataComponentRegistryFingerprint());
        boolean entityTypeRegistryMatches = RegistryLayoutFingerprint.calculateEntityTypes()
                .equals(payload.entityTypeRegistryFingerprint());
        boolean particleRegistryMatches = RegistryLayoutFingerprint.calculateParticles()
                .equals(payload.particleRegistryFingerprint());

        VisualProfile previousProfile = getVisualProfile(player);
        ClientCapabilityReport report = new ClientCapabilityReport(
                payload.farmersDelightVersion(),
                payload.patchVersion(),
                payload.blockRegistryFingerprint(),
                payload.blockEntityTypeRegistryFingerprint(),
                payload.itemRegistryFingerprint(),
                payload.dataComponentRegistryFingerprint(),
                payload.entityTypeRegistryFingerprint(),
                payload.particleRegistryFingerprint(),
                versionsMatch,
                blockRegistryMatches,
                blockEntityTypeRegistryMatches,
                itemRegistryMatches,
                dataComponentRegistryMatches,
                entityTypeRegistryMatches,
                particleRegistryMatches
        );
        CLIENT_CAPABILITIES.put(player.getUUID(), report);

        long fingerprintElapsedMillis = (System.nanoTime() - fingerprintStartNanos) / 1_000_000L;
        VisualProfile selectedProfile = getVisualProfile(player);
        FarmersDelightPolymerPatch.LOGGER.info(
                "Client capability report from {}: Farmer's Delight {}, patch {}, fingerprints {} ms, versions match: {}, blocks: {}, block entities: {}, items: {}, components: {}, entities: {}, particles: {}, profile: {}",
                player.getGameProfile().name(),
                payload.farmersDelightVersion(),
                payload.patchVersion(),
                fingerprintElapsedMillis,
                versionsMatch,
                blockRegistryMatches,
                blockEntityTypeRegistryMatches,
                itemRegistryMatches,
                dataComponentRegistryMatches,
                entityTypeRegistryMatches,
                particleRegistryMatches,
                selectedProfile
        );

        if (previousProfile != selectedProfile) {
            // Re-map only after a genuine profile transition. Repeated capability
            // reports with an unchanged profile must not re-send every chunk.
            scheduleLevelRefresh(player);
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

    /**
     * Native block-entity passthrough requires matching block, block-entity type,
     * item and vanilla data-component layouts. Inventory stacks are part of BE packets.
     */
    public static boolean hasNativeBlockEntityCompatibility(ServerPlayer player) {
        ClientCapabilityReport report = getClientCapabilityReport(player);
        return report != null
                && report.versionsMatchServer()
                && report.registryLayoutMatchesServer()
                && report.blockEntityTypeRegistryMatchesServer();
    }

    public static boolean hasNativeBlockEntityCompatibility(PacketContext context) {
        ServerPlayer player = PolymerCommonUtils.getPlayer(context);
        return player != null && hasNativeBlockEntityCompatibility(player);
    }

    /** Selects the native compatibility gate appropriate for this state. */
    public static boolean hasNativeBlockCompatibility(BlockState state, ServerPlayer player) {
        return state.hasBlockEntity()
                ? hasNativeBlockEntityCompatibility(player)
                : hasNativeBlockCompatibility(player);
    }

    public static boolean hasNativeBlockCompatibility(BlockState state, PacketContext context) {
        ServerPlayer player = PolymerCommonUtils.getPlayer(context);
        return player != null && hasNativeBlockCompatibility(state, player);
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

    public static boolean hasNativeEntityCompatibility(ServerPlayer player) {
        ClientCapabilityReport report = getClientCapabilityReport(player);
        return report != null && report.versionsMatchServer()
                && report.entityTypeRegistryMatchesServer();
    }

    public static boolean hasNativeEntityCompatibility(PacketContext context) {
        ServerPlayer player = PolymerCommonUtils.getPlayer(context);
        return player != null && hasNativeEntityCompatibility(player);
    }

    public static boolean hasNativeParticleCompatibility(ServerPlayer player) {
        ClientCapabilityReport report = getClientCapabilityReport(player);
        return report != null && report.versionsMatchServer()
                && report.particleRegistryMatchesServer();
    }

    public static boolean hasNativeParticleCompatibility(PacketContext context) {
        ServerPlayer player = PolymerCommonUtils.getPlayer(context);
        return player != null && hasNativeParticleCompatibility(player);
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

        // An accepted Polymer pack carries the custom vanilla-blockstate model
        // variants. Prefer that native rendering path over virtual local-asset
        // models when the companion's registry layout is not fully compatible.
        if (getResourcePackState(player) == ResourcePackState.LOADED) {
            return VisualProfile.POLYMER_PACK;
        }

        if (hasMatchingLocalAssetsClientCandidate(player)) {
            return VisualProfile.LOCAL_ASSETS;
        }
        return VisualProfile.VANILLA;
    }

    public static VisualProfile getVisualProfile(PacketContext context) {
        ServerPlayer player = PolymerCommonUtils.getPlayer(context);
        return player == null ? VisualProfile.VANILLA : getVisualProfile(player);
    }

    public static boolean usesPolymerPack(ServerPlayer player) {
        return getResourcePackState(player) == ResourcePackState.LOADED;
    }

    public static boolean usesPolymerPack(PacketContext context) {
        ServerPlayer player = PolymerCommonUtils.getPlayer(context);
        return player != null && usesPolymerPack(player);
    }

    private static VisualProfile toVisualProfile(ResourcePackState state) {
        return state == ResourcePackState.LOADED ? VisualProfile.POLYMER_PACK : VisualProfile.VANILLA;
    }

    public record ClientCapabilityReport(
            String farmersDelightVersion,
            String patchVersion,
            String blockRegistryFingerprint,
            String blockEntityTypeRegistryFingerprint,
            String itemRegistryFingerprint,
            String dataComponentRegistryFingerprint,
            String entityTypeRegistryFingerprint,
            String particleRegistryFingerprint,
            boolean versionsMatchServer,
            boolean blockRegistryMatchesServer,
            boolean blockEntityTypeRegistryMatchesServer,
            boolean itemRegistryMatchesServer,
            boolean dataComponentRegistryMatchesServer,
            boolean entityTypeRegistryMatchesServer,
            boolean particleRegistryMatchesServer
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
