package eu.pb4.farmersdelightpatch.impl.profile;

import eu.pb4.farmersdelightpatch.impl.FarmersDelightPolymerPatch;
import eu.pb4.farmersdelightpatch.impl.content.AdaptiveContentRegistry;
import eu.pb4.farmersdelightpatch.mixin.ServerCommonPacketListenerAccessor;
import eu.pb4.farmersdelightpatch.protocol.FarmersDelightPatchProtocol.ClientCapabilitiesQueryPayload;
import eu.pb4.farmersdelightpatch.protocol.FarmersDelightPatchProtocol.ClientCapabilitiesResponsePayload;
import net.fabricmc.fabric.api.networking.v1.FabricServerConfigurationPacketListenerImpl;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ServerboundResourcePackPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.configuration.ServerboundFinishConfigurationPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ConfigurationTask;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.slf4j.Logger;

import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Owns the server-side negotiation lifecycle and the immutable profile resolution.
 * The profile is finalized by the configuration-listener mixin immediately before
 * Minecraft accepts the client's Finish Configuration packet.
 */
public final class ClientProfileNegotiation {
    private static final Logger LOGGER = FarmersDelightPolymerPatch.LOGGER;
    private static final String FARMERS_DELIGHT_MOD_ID = "farmersdelight";
    private static final ConfigurationTask.Type TASK_TYPE =
            new ConfigurationTask.Type("farmers-delight-patch:client_capabilities");
    private static final long RESPONSE_TIMEOUT_NANOS = TimeUnit.SECONDS.toNanos(10);

    private static final Map<Connection, NegotiationState> SESSIONS = new ConcurrentHashMap<>();
    private static final Map<Connection, ClientProfileResolution> RESOLUTIONS = new ConcurrentHashMap<>();

    private static volatile FarmersDelightVersion serverVersion;
    private static volatile ResourceCompatibilityCatalog catalog;

    private ClientProfileNegotiation() {
    }

    public static void initialize() {
        String rawServerVersion = FabricLoader.getInstance()
                .getModContainer(FARMERS_DELIGHT_MOD_ID)
                .orElseThrow(() -> new IllegalStateException(
                        "Farmer's Delight: Refabricated is required on the server"
                ))
                .getMetadata()
                .getVersion()
                .getFriendlyString();

        serverVersion = FarmersDelightVersion.parse(rawServerVersion)
                .orElseThrow(() -> new IllegalStateException(
                        "Unsupported Farmer's Delight version format on server: " + rawServerVersion
                ));
        catalog = ResourceCompatibilityCatalog.create(serverVersion);

        ServerConfigurationNetworking.registerGlobalReceiver(
                ClientCapabilitiesResponsePayload.TYPE,
                ClientProfileNegotiation::receiveCapabilities
        );
        ServerConfigurationConnectionEvents.CONFIGURE.register(ClientProfileNegotiation::beginConfiguration);
        ServerConfigurationConnectionEvents.DISCONNECT.register((listener, server) ->
                SESSIONS.remove(connectionOf(listener))
        );
        ServerPlayConnectionEvents.DISCONNECT.register((listener, server) ->
                RESOLUTIONS.remove(connectionOf(listener))
        );

        LOGGER.info(
                "Loaded Farmer's Delight compatibility catalogue: {} resources across {} categories; server version {} (numeric {})",
                catalog.resourceCount(),
                catalog.resources().size(),
                serverVersion.reportedValue(),
                serverVersion.dataVersion()
        );
    }

    private static Connection connectionOf(ServerCommonPacketListenerImpl listener) {
        return ((ServerCommonPacketListenerAccessor) listener).farmersdelightpatch$getConnection();
    }

    private static void beginConfiguration(
            ServerConfigurationPacketListenerImpl listener,
            MinecraftServer server
    ) {
        Connection connection = connectionOf(listener);
        NegotiationState state = SESSIONS.computeIfAbsent(connection, ignored -> new NegotiationState());
        RESOLUTIONS.remove(connection);

        boolean clientCanReceiveQuery = ServerConfigurationNetworking.canSend(
                listener,
                ClientCapabilitiesQueryPayload.TYPE
        );
        boolean serverCanReceiveResponse = ServerConfigurationNetworking.getReceived(listener)
                .contains(ClientCapabilitiesResponsePayload.ID);

        if (!clientCanReceiveQuery || !serverCanReceiveResponse) {
            // This also covers a client that has FD Refabricated but omitted the companion:
            // the server cannot safely infer that it can render native FD content.
            LOGGER.debug("Client has no complete Farmer's Delight companion protocol; using pack/vanilla fallback");
            return;
        }

        ((FabricServerConfigurationPacketListenerImpl) listener)
                .addTask(new ClientProfileConfigurationTask(state));
    }

    private static void receiveCapabilities(
            ClientCapabilitiesResponsePayload payload,
            ServerConfigurationNetworking.Context context
    ) {
        ServerConfigurationPacketListenerImpl listener = context.packetListener();
        NegotiationState state = SESSIONS.get(connectionOf(listener));

        if (state == null || !state.acceptResponse(payload.farmersDelightVersion())) {
            LOGGER.debug("Ignoring unexpected or late Farmer's Delight capabilities response");
            return;
        }

        // Configuration payload handlers run on the network event loop. Completing a
        // configuration task must be handed back to the server thread.
        context.server().execute(() -> {
            if (!listener.isAcceptingMessages()) {
                return;
            }

            try {
                ((FabricServerConfigurationPacketListenerImpl) listener).completeTask(TASK_TYPE);
            } catch (IllegalStateException exception) {
                LOGGER.debug("Farmer's Delight capability task was no longer active", exception);
            }
        });
    }

    /**
     * Called as the vanilla configuration listener handles Finish Configuration.
     * The result is stored before the connection is allowed to transition into PLAY.
     */
    public static void resolveBeforePlay(ServerConfigurationPacketListenerImpl listener) {
        Connection connection = connectionOf(listener);
        NegotiationState state = SESSIONS.remove(connection);

        boolean packLoaded = state != null && state.hasLoadedResourcePack();
        String reportedVersion = state == null ? null : state.reportedVersion();
        Optional<FarmersDelightVersion> parsedVersion = FarmersDelightVersion.parse(reportedVersion);

        ClientContentProfile fallback = packLoaded
                ? ClientContentProfile.PACK
                : ClientContentProfile.VANILLA;
        ClientContentProfile profile = parsedVersion.isPresent()
                ? ClientContentProfile.NATIVE
                : fallback;

        ClientProfileResolution resolution = new ClientProfileResolution(
                profile,
                fallback,
                parsedVersion.orElse(null),
                catalog
        );
        RESOLUTIONS.put(connection, resolution);

        if (state != null && state.hasResponse() && parsedVersion.isEmpty()) {
            LOGGER.warn(
                    "Client reported an unsupported Farmer's Delight version '{}'; falling back to {}",
                    reportedVersion,
                    fallback
            );
        }

        if (profile == ClientContentProfile.NATIVE) {
            int compatible = catalog.compatibleResourceCount(parsedVersion.orElseThrow());
            LOGGER.info(
                    "Resolved client profile NATIVE for Farmer's Delight {}: {}/{} resources are natively compatible; fallback {}",
                    reportedVersion,
                    compatible,
                    catalog.resourceCount(),
                    fallback
            );
        } else {
            LOGGER.info(
                    "Resolved client profile {} (no verified native companion; resource pack loaded: {})",
                    profile,
                    packLoaded
            );
        }
    }

    /**
     * Records the vanilla resource-pack result during CONFIGURATION. A pack is considered
     * available only after Minecraft reports SUCCESSFULLY_LOADED, not merely ACCEPTED.
     */
    public static void recordResourcePackResponse(
            ServerConfigurationPacketListenerImpl listener,
            ServerboundResourcePackPacket packet
    ) {
        NegotiationState state = SESSIONS.computeIfAbsent(
                connectionOf(listener),
                ignored -> new NegotiationState()
        );
        state.recordResourcePackResponse(packet.id(), packet.action());
    }

    public static Optional<ClientProfileResolution> getResolution(Connection connection) {
        return Optional.ofNullable(RESOLUTIONS.get(connection));
    }

    public static Optional<ClientProfileResolution> getResolution(ServerPlayer player) {
        return getResolution(connectionOf(player));
    }

    private static Connection connectionOf(ServerPlayer player) {
        return ((ServerCommonPacketListenerAccessor) player.connection).farmersdelightpatch$getConnection();
    }

    /**
     * Returns the selected representation strategy for one resource. Unknown resources
     * conservatively use the already-resolved PACK or VANILLA fallback.
     */
    public static ClientContentProfile profileFor(
            Connection connection,
            ResourceCategory category,
            Identifier resourceId
    ) {
        return getResolution(connection)
                .map(resolution -> AdaptiveContentRegistry.profileFor(category, resourceId, resolution))
                .orElse(ClientContentProfile.VANILLA);
    }

    public enum ClientContentProfile {
        VANILLA,
        PACK,
        NATIVE
    }

    public enum ResourceCategory {
        BLOCK,
        ENTITY,
        ITEM,
        PARTICLE,
        SOUND
    }

    /**
     * Version tuple normalized to a sortable long. Each component occupies three
     * decimal digits in base 1000, similar in purpose to Minecraft's DataVersion:
     * it provides an ordering key for version-gated resource compatibility.
     */
    public record FarmersDelightVersion(
            int minecraftMajor,
            int minecraftMinor,
            int minecraftPatch,
            int modMajor,
            int modMinor,
            int modPatch,
            String reportedValue,
            long dataVersion
    ) implements Comparable<FarmersDelightVersion> {
        private static final Pattern VERSION_PATTERN = Pattern.compile(
                "^(?<mcMajor>\\d{1,3})\\.(?<mcMinor>\\d{1,3})" +
                "(?:\\.(?<mcPatch>\\d{1,3}))?-" +
                "(?<fdMajor>\\d{1,3})\\.(?<fdMinor>\\d{1,3})\\.(?<fdPatch>\\d{1,3})" +
                "(?:\\+[A-Za-z0-9][A-Za-z0-9._+-]*)?$"
        );

        public static Optional<FarmersDelightVersion> parse(String value) {
            if (value == null || value.isBlank() || value.length() > 128) {
                return Optional.empty();
            }

            Matcher matcher = VERSION_PATTERN.matcher(value);
            if (!matcher.matches()) {
                return Optional.empty();
            }

            int mcMajor = Integer.parseInt(matcher.group("mcMajor"));
            int mcMinor = Integer.parseInt(matcher.group("mcMinor"));
            int mcPatch = optionalComponent(matcher, "mcPatch");
            int fdMajor = Integer.parseInt(matcher.group("fdMajor"));
            int fdMinor = Integer.parseInt(matcher.group("fdMinor"));
            int fdPatch = Integer.parseInt(matcher.group("fdPatch"));

            long packed = mcMajor;
            packed = packed * 1_000L + mcMinor;
            packed = packed * 1_000L + mcPatch;
            packed = packed * 1_000L + fdMajor;
            packed = packed * 1_000L + fdMinor;
            packed = packed * 1_000L + fdPatch;

            return Optional.of(new FarmersDelightVersion(
                    mcMajor, mcMinor, mcPatch, fdMajor, fdMinor, fdPatch, value, packed
            ));
        }

        private static int optionalComponent(Matcher matcher, String name) {
            String value = matcher.group(name);
            return value == null ? 0 : Integer.parseInt(value);
        }

        @Override
        public int compareTo(FarmersDelightVersion other) {
            return Long.compare(dataVersion, other.dataVersion);
        }

        public boolean isAtLeast(FarmersDelightVersion minimum) {
            return dataVersion >= minimum.dataVersion;
        }
    }

    /**
     * Ordered catalogue: category -> namespace -> resource identifier -> minimum
     * numeric FD version. Every FD registry entry is included automatically.
     *
     * <p>Current 26.4 registry entries use the 3.6.30 baseline. The builder exposes
     * per-resource minimum overrides for future resources or changes that require a
     * newer native client.</p>
     */
    public static final class ResourceCompatibilityCatalog {
        public static final String FARMERS_DELIGHT_NAMESPACE = "farmersdelight";
        /**
         * First published 26.4 registry baseline. Releases 3.6.31 and 3.6.32
         * contain fixes/translations but no additional registered FD resources.
         * Add per-resource overrides when a future release introduces or changes
         * a resource in a way that requires a newer native client.
         */
        public static final String RESOURCE_BASELINE_VERSION = "26.4-3.6.30";

        private final Map<ResourceCategory, Map<String, Map<Identifier, Long>>> resources;

        private ResourceCompatibilityCatalog(
                Map<ResourceCategory, Map<String, Map<Identifier, Long>>> source
        ) {
            EnumMap<ResourceCategory, Map<String, Map<Identifier, Long>>> categories =
                    new EnumMap<>(ResourceCategory.class);

            for (ResourceCategory category : ResourceCategory.values()) {
                Map<String, Map<Identifier, Long>> namespaces = source.get(category);
                if (namespaces == null) {
                    categories.put(category, Map.of());
                    continue;
                }

                TreeMap<String, Map<Identifier, Long>> sortedNamespaces = new TreeMap<>();
                namespaces.forEach((namespace, ids) -> {
                    TreeMap<Identifier, Long> sortedIds =
                            new TreeMap<>(Comparator.comparing(Identifier::toString));
                    sortedIds.putAll(ids);
                    sortedNamespaces.put(namespace, Collections.unmodifiableMap(sortedIds));
                });
                categories.put(category, Collections.unmodifiableMap(sortedNamespaces));
            }

            this.resources = Collections.unmodifiableMap(categories);
        }

        public static ResourceCompatibilityCatalog create(FarmersDelightVersion serverVersion) {
            FarmersDelightVersion resourceBaseline = FarmersDelightVersion.parse(RESOURCE_BASELINE_VERSION)
                    .orElseThrow(() -> new IllegalStateException(
                            "Invalid Farmer's Delight resource baseline: " + RESOURCE_BASELINE_VERSION
                    ));
            if (!serverVersion.isAtLeast(resourceBaseline)) {
                throw new IllegalStateException(
                        "Server Farmer's Delight version " + serverVersion.reportedValue()
                                + " is older than the compatibility catalogue baseline "
                                + RESOURCE_BASELINE_VERSION
                );
            }

            return builder(resourceBaseline)
                    .register(ResourceCategory.BLOCK, BuiltInRegistries.BLOCK)
                    .register(ResourceCategory.ENTITY, BuiltInRegistries.ENTITY_TYPE)
                    .register(ResourceCategory.ITEM, BuiltInRegistries.ITEM)
                    .register(ResourceCategory.PARTICLE, BuiltInRegistries.PARTICLE_TYPE)
                    .register(ResourceCategory.SOUND, BuiltInRegistries.SOUND_EVENT)
                    .build();
        }

        public static Builder builder(FarmersDelightVersion defaultMinimumVersion) {
            return new Builder(defaultMinimumVersion);
        }

        public Map<ResourceCategory, Map<String, Map<Identifier, Long>>> resources() {
            return resources;
        }

        public OptionalLong minimumVersion(ResourceCategory category, Identifier id) {
            Map<String, Map<Identifier, Long>> namespaces = resources.get(category);
            if (namespaces == null) {
                return OptionalLong.empty();
            }

            Map<Identifier, Long> entries = namespaces.get(id.getNamespace());
            if (entries == null) {
                return OptionalLong.empty();
            }

            Long version = entries.get(id);
            return version == null ? OptionalLong.empty() : OptionalLong.of(version);
        }

        public boolean supportsNatively(
                ResourceCategory category,
                Identifier id,
                FarmersDelightVersion clientVersion
        ) {
            OptionalLong minimum = minimumVersion(category, id);
            return minimum.isPresent() && clientVersion.dataVersion() >= minimum.getAsLong();
        }

        public int resourceCount() {
            return resources.values().stream()
                    .flatMap(namespaceMap -> namespaceMap.values().stream())
                    .mapToInt(Map::size)
                    .sum();
        }

        public int compatibleResourceCount(FarmersDelightVersion clientVersion) {
            return resources.values().stream()
                    .flatMap(namespaceMap -> namespaceMap.values().stream())
                    .flatMap(namespace -> namespace.entrySet().stream())
                    .mapToInt(entry -> clientVersion.dataVersion() >= entry.getValue() ? 1 : 0)
                    .sum();
        }

        public static final class Builder {
            private final long defaultMinimumVersion;
            private final EnumMap<ResourceCategory, Map<String, Map<Identifier, Long>>> resources =
                    new EnumMap<>(ResourceCategory.class);

            private Builder(FarmersDelightVersion defaultMinimumVersion) {
                this.defaultMinimumVersion = defaultMinimumVersion.dataVersion();
            }

            public Builder register(ResourceCategory category, Registry<?> registry) {
                for (Identifier id : registry.keySet()) {
                    if (!FARMERS_DELIGHT_NAMESPACE.equals(id.getNamespace())) {
                        continue;
                    }

                    resources.computeIfAbsent(category, ignored -> new TreeMap<>())
                            .computeIfAbsent(id.getNamespace(), ignored -> new TreeMap<>())
                            .putIfAbsent(id, defaultMinimumVersion);
                }
                return this;
            }

            public Builder minimumVersion(
                    ResourceCategory category,
                    Identifier id,
                    FarmersDelightVersion minimumVersion
            ) {
                Map<String, Map<Identifier, Long>> namespaces = resources.get(category);
                Map<Identifier, Long> entries =
                        namespaces == null ? null : namespaces.get(id.getNamespace());
                if (entries == null || !entries.containsKey(id)) {
                    throw new IllegalArgumentException(
                            "Unknown Farmer's Delight resource: " + category + "/" + id
                    );
                }

                entries.put(id, minimumVersion.dataVersion());
                return this;
            }

            public ResourceCompatibilityCatalog build() {
                return new ResourceCompatibilityCatalog(resources);
            }
        }
    }

    public record ClientProfileResolution(
            ClientContentProfile profile,
            ClientContentProfile fallbackProfile,
            FarmersDelightVersion clientVersion,
            ResourceCompatibilityCatalog catalog
    ) {
        public ClientContentProfile profileFor(ResourceCategory category, Identifier id) {
            if (profile == ClientContentProfile.NATIVE
                    && clientVersion != null
                    && catalog.supportsNatively(category, id, clientVersion)) {
                return ClientContentProfile.NATIVE;
            }
            return fallbackProfile;
        }

        public boolean supportsNatively(ResourceCategory category, Identifier id) {
            return profileFor(category, id) == ClientContentProfile.NATIVE;
        }
    }

    private static final class NegotiationState {
        private final Set<UUID> loadedResourcePacks = ConcurrentHashMap.newKeySet();
        private volatile boolean queryStarted;
        private volatile boolean queryTimedOut;
        private volatile long queryStartedAtNanos;
        private volatile String reportedVersion;

        private void startQuery() {
            queryStartedAtNanos = System.nanoTime();
            queryStarted = true;
        }

        private synchronized boolean acceptResponse(String version) {
            if (!queryStarted || queryTimedOut || reportedVersion != null) {
                return false;
            }
            reportedVersion = version;
            return true;
        }

        private boolean hasTimedOut() {
            if (queryStarted && !queryTimedOut && reportedVersion == null
                    && System.nanoTime() - queryStartedAtNanos >= RESPONSE_TIMEOUT_NANOS) {
                queryTimedOut = true;
            }
            return queryTimedOut;
        }

        private synchronized void recordResourcePackResponse(
                UUID packId,
                ServerboundResourcePackPacket.Action action
        ) {
            switch (action) {
                case SUCCESSFULLY_LOADED -> loadedResourcePacks.add(packId);
                case DECLINED, FAILED_DOWNLOAD, FAILED_RELOAD, INVALID_URL, DISCARDED ->
                        loadedResourcePacks.remove(packId);
                case ACCEPTED, DOWNLOADED -> {
                    // Intermediate states do not prove that the pack was applied.
                }
            }
        }

        private boolean hasLoadedResourcePack() {
            return !loadedResourcePacks.isEmpty();
        }

        private String reportedVersion() {
            return reportedVersion;
        }

        private boolean hasResponse() {
            return reportedVersion != null;
        }
    }

    private static final class ClientProfileConfigurationTask implements ConfigurationTask {
        private final NegotiationState state;

        private ClientProfileConfigurationTask(NegotiationState state) {
            this.state = state;
        }

        @Override
        public void start(Consumer<Packet<?>> connection) {
            state.startQuery();
            connection.accept(ServerConfigurationNetworking.createClientboundPacket(
                    ClientCapabilitiesQueryPayload.INSTANCE
            ));
        }

        @Override
        public boolean tick() {
            // A silent/broken companion must not block joining indefinitely.
            return state.hasTimedOut();
        }

        @Override
        public ConfigurationTask.Type type() {
            return TASK_TYPE;
        }
    }
}
