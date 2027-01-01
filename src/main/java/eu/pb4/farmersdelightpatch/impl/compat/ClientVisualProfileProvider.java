package eu.pb4.farmersdelightpatch.impl.compat;

import eu.pb4.farmersdelightpatch.impl.FarmersDelightPolymerPatch;
import eu.pb4.farmersdelightpatch.impl.config.TranslationConfig;
import eu.pb4.polymer.common.api.PolymerCommonUtils;
import eu.pb4.polymer.networking.api.server.PolymerHandshakeHandler;
import eu.pb4.polymer.networking.api.server.PolymerServerNetworking;
import eu.pb4.polymer.resourcepack.api.PolymerResourcePackUtils;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.FabricServerConfigurationPacketListenerImpl;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import vectorwing.farmersdelight.common.item.RottenTomatoItem;
import net.minecraft.server.network.ConfigurationTask;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import net.minecraft.world.level.block.state.BlockState;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;

import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Negotiates optional client capabilities before PLAY and stores the result
 * in Polymer's connection metadata. The play handler receives one immutable
 * resolved session before the first world packets are sent.
 */
public final class ClientVisualProfileProvider {
    private static final Identifier CAPABILITIES_METADATA = Identifier.fromNamespaceAndPath(
            FarmersDelightPolymerPatch.MOD_ID, "client_capabilities"
    );

    private static final Identifier PROFILE_METADATA = Identifier.fromNamespaceAndPath(
            FarmersDelightPolymerPatch.MOD_ID, "resolved_visual_profile"
    );

    private static volatile ServerCapabilities serverCapabilities;

    private ClientVisualProfileProvider() {
    }

    public static void register() {
        // CONFIGURATION payloads are deliberately independent from Polymer's own
        // handshake. This companion remains Polymer-free on the client.
        PayloadTypeRegistry.clientboundConfiguration().register(
                ClientCapabilitiesRequestPayload.TYPE, ClientCapabilitiesRequestPayload.CODEC
        );
        PayloadTypeRegistry.serverboundConfiguration().register(
                ClientCapabilitiesPayload.TYPE, ClientCapabilitiesPayload.CODEC
        );
        ServerConfigurationNetworking.registerGlobalReceiver(
                ClientCapabilitiesPayload.TYPE, ClientVisualProfileProvider::onClientCapabilities
        );

        ServerConfigurationConnectionEvents.CONFIGURE.register(
                ClientVisualProfileProvider::addCapabilityTask
        );

        // Registry layouts are calculated once after all built-in registrations
        // have completed, not once per incoming player.
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            long start = System.nanoTime();
            serverCapabilities = createServerCapabilities();
            FarmersDelightPolymerPatch.LOGGER.info(
                    "Prepared Farmer's Delight client capability fingerprints in {} ms",
                    TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start)
            );
        });

        // INIT runs as the connection enters PLAY, before its normal join/world
        // stream. Both capabilities and AutoHost's final pack status are now
        // available on the same Connection object.
        ServerPlayConnectionEvents.INIT.register((handler, server) -> {
            ServerPlayer player = handler.player;
            // CONFIGURATION has already frozen this decision on the Connection.
            // PLAY only copies the immutable result into the play listener.
            VisualProfileSession session = readResolvedSession(handler);
            ((VisualProfileConnection) handler).farmersDelightPatch$setVisualProfileSession(session);

            FarmersDelightPolymerPatch.LOGGER.info(
                    "Visual compatibility ready for {}: main pack {}, profile {}",
                    player.getGameProfile().name(),
                    session.polymerPackLoaded() ? "loaded" : "unavailable",
                    session.profile()
            );
        });

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            // Translation overrides are still a PLAY payload, but their target
            // profile is already resolved and no negotiation packet is needed.
            TranslationConfig.sendClientOverrides(handler.player);
        });
    }

    /**
     * Resolves the final profile while the connection is still in CONFIGURATION.
     * This runs from handleConfigurationFinished, after every configuration task
     * (including Polymer AutoHost's resource-pack task) has reached a terminal state.
     * The decision is stored on Polymer's Connection metadata so it survives the
     * configuration-to-play listener transition without a UUID cache or PLAY handshake.
     */
    public static void resolveDuringConfiguration(ServerConfigurationPacketListenerImpl listener,
                                                   net.minecraft.server.MinecraftServer server) {
        // Freeze this connection's choice on the first completed configuration phase.
        // Later configuration cycles reuse the original result; PLAY never renegotiates.
        if (PolymerServerNetworking.getMetadata(listener, PROFILE_METADATA, CompoundTag.TYPE) != null) {
            return;
        }

        ClientCapabilityReport report = readCapabilityReport(listener);
        boolean packLoaded = PolymerResourcePackUtils.hasMainPack(listener);
        VisualProfile selected = resolveProfile(report, packLoaded);

        CompoundTag resolved = new CompoundTag();
        resolved.putString("profile", selected.name());
        resolved.putBoolean("pack_loaded", packLoaded);
        PolymerHandshakeHandler.of(server, listener).setMetadataValue(PROFILE_METADATA, resolved);

        FarmersDelightPolymerPatch.LOGGER.info(
                "Resolved Farmer's Delight visual profile during CONFIGURATION: pack {}, profile {}",
                packLoaded ? "loaded" : "unavailable",
                selected
        );
    }

    private static void addCapabilityTask(ServerConfigurationPacketListenerImpl listener,
                                          net.minecraft.server.MinecraftServer server) {
        // Never send a custom payload to an unmodified client. Both directions
        // must be advertised before adding a task that waits for the response.
        if (!ServerConfigurationNetworking.canSend(listener, ClientCapabilitiesRequestPayload.TYPE)
                || !ServerConfigurationNetworking.getReceived(listener).contains(ClientCapabilitiesPayload.TYPE.id())) {
            return;
        }

        ((FabricServerConfigurationPacketListenerImpl) listener).addTask(new CapabilityNegotiationTask());
    }

    private static void onClientCapabilities(ClientCapabilitiesPayload payload,
                                             ServerConfigurationNetworking.Context context) {
        ServerConfigurationPacketListenerImpl listener = context.packetListener();
        context.server().execute(() -> {
            if (!listener.isAcceptingMessages()) {
                return;
            }

            ClientCapabilityReport report = validate(payload);
            CompoundTag stored = report == null ? new CompoundTag() : toTag(report);

            // Polymer owns the Connection metadata map and carries it across the
            // configuration -> play listener transition. No UUID map, extra
            // connection mixin, or post-join synchronization packet is required.
            PolymerHandshakeHandler.of(context.server(), listener)
                    .setMetadataValue(CAPABILITIES_METADATA, stored);

            try {
                ((FabricServerConfigurationPacketListenerImpl) listener)
                        .completeTask(CapabilityNegotiationTask.TYPE);
            } catch (IllegalStateException exception) {
                // A duplicate/late report must not interrupt the connection.
                FarmersDelightPolymerPatch.LOGGER.debug(
                        "Ignoring duplicate Farmer's Delight capability response during configuration"
                );
            }
        });
    }

    private static final class CapabilityNegotiationTask implements ConfigurationTask {
        private static final Type TYPE = new Type(
                FarmersDelightPolymerPatch.MOD_ID + ":client_capabilities"
        );

        @Override
        public void start(Consumer<Packet<?>> sender) {
            sender.accept(ServerConfigurationNetworking.createClientboundPacket(
                    new ClientCapabilitiesRequestPayload()
            ));
        }

        @Override
        public Type type() {
            return TYPE;
        }
    }

    private static ServerCapabilities getServerCapabilities() {
        ServerCapabilities cached = serverCapabilities;
        if (cached != null) {
            return cached;
        }

        synchronized (ClientVisualProfileProvider.class) {
            cached = serverCapabilities;
            if (cached == null) {
                cached = createServerCapabilities();
                serverCapabilities = cached;
            }
            return cached;
        }
    }

    private static ServerCapabilities createServerCapabilities() {
        return new ServerCapabilities(
                getLocalModVersion("farmersdelight"),
                getLocalModVersion(FarmersDelightPolymerPatch.MOD_ID),
                RegistryLayoutFingerprint.calculateBlocks(),
                RegistryLayoutFingerprint.calculateBlockEntityTypes(),
                RegistryLayoutFingerprint.calculateItems(),
                RegistryLayoutFingerprint.calculateDataComponents(),
                RegistryLayoutFingerprint.calculateEntityTypes(),
                RegistryLayoutFingerprint.calculateParticles()
        );
    }

    private static ClientCapabilityReport validate(ClientCapabilitiesPayload payload) {
        if (payload.protocolVersion() != ClientCapabilitiesPayload.PROTOCOL_VERSION) {
            FarmersDelightPolymerPatch.LOGGER.warn(
                    "Ignoring incompatible client capability protocol {} (expected {})",
                    payload.protocolVersion(),
                    ClientCapabilitiesPayload.PROTOCOL_VERSION
            );
            return null;
        }

        ServerCapabilities server = getServerCapabilities();
        boolean versionsMatch = !"unknown".equals(server.farmersDelightVersion())
                && !"unknown".equals(server.patchVersion())
                && server.farmersDelightVersion().equals(payload.farmersDelightVersion())
                && server.patchVersion().equals(payload.patchVersion());

        return new ClientCapabilityReport(
                payload.farmersDelightVersion(),
                payload.patchVersion(),
                payload.blockRegistryFingerprint(),
                payload.blockEntityTypeRegistryFingerprint(),
                payload.itemRegistryFingerprint(),
                payload.dataComponentRegistryFingerprint(),
                payload.entityTypeRegistryFingerprint(),
                payload.particleRegistryFingerprint(),
                versionsMatch,
                server.blockRegistryFingerprint().equals(payload.blockRegistryFingerprint()),
                server.blockEntityTypeRegistryFingerprint().equals(payload.blockEntityTypeRegistryFingerprint()),
                server.itemRegistryFingerprint().equals(payload.itemRegistryFingerprint()),
                server.dataComponentRegistryFingerprint().equals(payload.dataComponentRegistryFingerprint()),
                server.entityTypeRegistryFingerprint().equals(payload.entityTypeRegistryFingerprint()),
                server.particleRegistryFingerprint().equals(payload.particleRegistryFingerprint())
        );
    }

    private static CompoundTag toTag(ClientCapabilityReport report) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("valid", true);
        tag.putString("fd_version", report.farmersDelightVersion());
        tag.putString("patch_version", report.patchVersion());
        tag.putString("blocks_fingerprint", report.blockRegistryFingerprint());
        tag.putString("block_entities_fingerprint", report.blockEntityTypeRegistryFingerprint());
        tag.putString("items_fingerprint", report.itemRegistryFingerprint());
        tag.putString("components_fingerprint", report.dataComponentRegistryFingerprint());
        tag.putString("entities_fingerprint", report.entityTypeRegistryFingerprint());
        tag.putString("particles_fingerprint", report.particleRegistryFingerprint());
        tag.putBoolean("versions_match", report.versionsMatchServer());
        tag.putBoolean("blocks_match", report.blockRegistryMatchesServer());
        tag.putBoolean("block_entities_match", report.blockEntityTypeRegistryMatchesServer());
        tag.putBoolean("items_match", report.itemRegistryMatchesServer());
        tag.putBoolean("components_match", report.dataComponentRegistryMatchesServer());
        tag.putBoolean("entities_match", report.entityTypeRegistryMatchesServer());
        tag.putBoolean("particles_match", report.particleRegistryMatchesServer());
        return tag;
    }

    private static ClientCapabilityReport fromTag(CompoundTag tag) {
        if (tag == null || !tag.getBooleanOr("valid", false)) {
            return null;
        }

        return new ClientCapabilityReport(
                tag.getStringOr("fd_version", ""),
                tag.getStringOr("patch_version", ""),
                tag.getStringOr("blocks_fingerprint", ""),
                tag.getStringOr("block_entities_fingerprint", ""),
                tag.getStringOr("items_fingerprint", ""),
                tag.getStringOr("components_fingerprint", ""),
                tag.getStringOr("entities_fingerprint", ""),
                tag.getStringOr("particles_fingerprint", ""),
                tag.getBooleanOr("versions_match", false),
                tag.getBooleanOr("blocks_match", false),
                tag.getBooleanOr("block_entities_match", false),
                tag.getBooleanOr("items_match", false),
                tag.getBooleanOr("components_match", false),
                tag.getBooleanOr("entities_match", false),
                tag.getBooleanOr("particles_match", false)
        );
    }

    private static ClientCapabilityReport readCapabilityReport(ServerCommonPacketListenerImpl listener) {
        return fromTag(PolymerServerNetworking.getMetadata(
                listener, CAPABILITIES_METADATA, CompoundTag.TYPE
        ));
    }

    private static VisualProfileSession readResolvedSession(ServerCommonPacketListenerImpl listener) {
        ClientCapabilityReport report = readCapabilityReport(listener);
        CompoundTag resolved = PolymerServerNetworking.getMetadata(
                listener, PROFILE_METADATA, CompoundTag.TYPE
        );
        if (resolved == null) {
            // Fail closed if a connection reaches PLAY without the config finalizer.
            return new VisualProfileSession(report, VisualProfile.VANILLA, false);
        }

        VisualProfile profile;
        try {
            profile = VisualProfile.valueOf(resolved.getStringOr("profile", VisualProfile.VANILLA.name()));
        } catch (IllegalArgumentException exception) {
            profile = VisualProfile.VANILLA;
        }
        return new VisualProfileSession(report, profile, resolved.getBooleanOr("pack_loaded", false));
    }

    private static VisualProfile resolveProfile(ClientCapabilityReport report, boolean packLoaded) {
        if (report != null && report.versionsMatchServer() && report.registryLayoutMatchesServer()) {
            return VisualProfile.NATIVE;
        }
        if (packLoaded) {
            return VisualProfile.POLYMER_PACK;
        }
        if (report != null && report.versionsMatchServer()) {
            return VisualProfile.LOCAL_ASSETS;
        }
        return VisualProfile.VANILLA;
    }

    private static VisualProfileSession getSession(ServerPlayer player) {
        if (player.connection instanceof VisualProfileConnection holder) {
            VisualProfileSession session = holder.farmersDelightPatch$getVisualProfileSession();
            if (session != null) {
                return session;
            }
        }

        // Never infer or re-resolve a profile during PLAY. A missing frozen
        // session is a safe VANILLA connection, not a reason to renegotiate.
        return readResolvedSession(player.connection);
    }

    public static ClientCapabilityReport getClientCapabilityReport(ServerPlayer player) {
        return getSession(player).capabilities();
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
     * Native block-entity passthrough also requires matching block-entity type,
     * item and data-component layouts because inventories are sent in BE packets.
     */
    public static boolean hasNativeBlockEntityCompatibility(ServerPlayer player) {
        ClientCapabilityReport report = getClientCapabilityReport(player);
        return report != null
                && report.versionsMatchServer()
                && report.blockEntityPacketLayoutMatchesServer();
    }

    public static boolean hasNativeBlockEntityCompatibility(PacketContext context) {
        ServerPlayer player = PolymerCommonUtils.getPlayer(context);
        return player != null && hasNativeBlockEntityCompatibility(player);
    }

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

    /**
     * Registry compatibility for an item includes the registries its behavior
     * references. BlockItems point at a concrete block ID; rotten tomatoes spawn
     * a custom entity. Do not passthrough either item merely because the item
     * registry itself happens to match.
     */
    public static boolean hasNativeItemCompatibility(Item item, ServerPlayer player) {
        ClientCapabilityReport report = getClientCapabilityReport(player);
        if (report == null || !report.versionsMatchServer()
                || !report.itemRegistryMatchesServer()
                || !report.dataComponentRegistryMatchesServer()) {
            return false;
        }

        if (item instanceof BlockItem && !report.blockRegistryMatchesServer()) {
            return false;
        }
        if (item instanceof RottenTomatoItem && !report.entityTypeRegistryMatchesServer()) {
            return false;
        }
        return true;
    }

    public static boolean hasNativeItemCompatibility(Item item, PacketContext context) {
        ServerPlayer player = PolymerCommonUtils.getPlayer(context);
        return player != null && hasNativeItemCompatibility(item, player);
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

    public static ResourcePackState getResourcePackState(ServerPlayer player) {
        return getSession(player).polymerPackLoaded() ? ResourcePackState.LOADED : ResourcePackState.NOT_REQUESTED;
    }

    public static VisualProfile getVisualProfile(ServerPlayer player) {
        return getSession(player).profile();
    }

    public static VisualProfile getVisualProfile(PacketContext context) {
        ServerPlayer player = PolymerCommonUtils.getPlayer(context);
        return player == null ? VisualProfile.VANILLA : getVisualProfile(player);
    }

    public static boolean usesPolymerPack(ServerPlayer player) {
        return getSession(player).polymerPackLoaded();
    }

    public static boolean usesPolymerPack(PacketContext context) {
        ServerPlayer player = PolymerCommonUtils.getPlayer(context);
        return player != null && usesPolymerPack(player);
    }

    private static String getLocalModVersion(String modId) {
        return FabricLoader.getInstance().getModContainer(modId)
                .map(container -> container.getMetadata().getVersion().getFriendlyString())
                .orElse("unknown");
    }

    private record ServerCapabilities(
            String farmersDelightVersion,
            String patchVersion,
            String blockRegistryFingerprint,
            String blockEntityTypeRegistryFingerprint,
            String itemRegistryFingerprint,
            String dataComponentRegistryFingerprint,
            String entityTypeRegistryFingerprint,
            String particleRegistryFingerprint
    ) {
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
        /**
         * NATIVE is a whole-client profile: every registry whose IDs or payload
         * layouts can carry Farmer's Delight content must match the server.
         */
        public boolean registryLayoutMatchesServer() {
            return blockRegistryMatchesServer
                    && blockEntityTypeRegistryMatchesServer
                    && itemRegistryMatchesServer
                    && dataComponentRegistryMatchesServer
                    && entityTypeRegistryMatchesServer
                    && particleRegistryMatchesServer;
        }

        /**
         * Block entity payloads can contain block states and item stacks, so
         * their passthrough requires only the registries actually embedded in
         * those packets, not unrelated entity/particle registries.
         */
        public boolean blockEntityPacketLayoutMatchesServer() {
            return blockRegistryMatchesServer
                    && blockEntityTypeRegistryMatchesServer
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
