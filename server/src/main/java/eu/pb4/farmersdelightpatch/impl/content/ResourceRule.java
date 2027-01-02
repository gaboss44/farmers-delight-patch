package eu.pb4.farmersdelightpatch.impl.content;

import eu.pb4.farmersdelightpatch.impl.profile.ClientProfileNegotiation;
import eu.pb4.farmersdelightpatch.impl.profile.ClientProfileNegotiation.ClientContentProfile;
import eu.pb4.farmersdelightpatch.impl.profile.ClientProfileNegotiation.ClientProfileResolution;
import eu.pb4.farmersdelightpatch.impl.profile.ClientProfileNegotiation.FarmersDelightVersion;
import eu.pb4.farmersdelightpatch.impl.profile.ClientProfileNegotiation.ResourceCategory;
import eu.pb4.polymer.common.api.PolymerCommonUtils;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

import java.util.Objects;

/** Typed, per-registry-entry compatibility and presentation rule. */
public abstract class ResourceRule<T> {
    public static final String DEFAULT_NATIVE_VERSION = "26.4-3.6.30";
    private static final FarmersDelightVersion DEFAULT_MINIMUM =
            FarmersDelightVersion.parse(DEFAULT_NATIVE_VERSION)
                    .orElseThrow(() -> new ExceptionInInitializerError("Invalid default FD compatibility version"));

    private final T resource;
    private final Identifier id;
    private final ResourceCategory category;
    private final FarmersDelightVersion minimumNativeVersion;

    protected ResourceRule(T resource, Identifier id, ResourceCategory category) {
        this(resource, id, category, DEFAULT_MINIMUM);
    }

    protected ResourceRule(T resource, Identifier id, ResourceCategory category, String minimumNativeVersion) {
        this(resource, id, category, FarmersDelightVersion.parse(minimumNativeVersion)
                .orElseThrow(() -> new IllegalArgumentException("Invalid minimum native version: " + minimumNativeVersion)));
    }

    protected ResourceRule(T resource, Identifier id, ResourceCategory category, FarmersDelightVersion minimumNativeVersion) {
        this.resource = Objects.requireNonNull(resource, "resource");
        this.id = Objects.requireNonNull(id, "id");
        this.category = Objects.requireNonNull(category, "category");
        this.minimumNativeVersion = Objects.requireNonNull(minimumNativeVersion, "minimumNativeVersion");
    }

    public final T resource() { return this.resource; }
    public final Identifier id() { return this.id; }
    public final ResourceCategory category() { return this.category; }
    public final FarmersDelightVersion minimumNativeVersion() { return this.minimumNativeVersion; }

    /** Upgrades a connection to NATIVE only when this resource's own minimum is met. */
    public final ClientContentProfile resolveProfile(ClientProfileResolution resolution) {
        if (resolution == null) return ClientContentProfile.VANILLA;
        if (resolution.profile() == ClientContentProfile.NATIVE
                && resolution.clientVersion() != null
                && resolution.clientVersion().isAtLeast(this.minimumNativeVersion)) {
            return ClientContentProfile.NATIVE;
        }
        return resolution.fallbackProfile();
    }

    public final boolean isNativelyCompatible(ClientProfileResolution resolution) {
        return this.resolveProfile(resolution) == ClientContentProfile.NATIVE;
    }

    public final ClientContentProfile resolveFor(ServerPlayer player) {
        return AdaptiveContentRegistry.profileFor(
                this.category, this.id, ClientProfileNegotiation.getResolution(player).orElse(null)
        );
    }

    protected final ClientContentProfile resolveFor(PacketContext context) {
        ServerPlayer player = PolymerCommonUtils.getPlayer(context);
        return player == null ? ClientContentProfile.VANILLA : this.resolveFor(player);
    }

    /** Resource identifier exposed to model/view providers. */
    public Identifier resourceModelId() {
        return this.id;
    }
}
