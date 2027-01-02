package eu.pb4.farmersdelightpatch.impl.content;

import eu.pb4.farmersdelightpatch.impl.profile.ClientProfileNegotiation.ClientContentProfile;
import eu.pb4.farmersdelightpatch.impl.profile.ClientProfileNegotiation.ClientProfileResolution;
import eu.pb4.farmersdelightpatch.impl.profile.ClientProfileNegotiation.ResourceCategory;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/** Generic lookup index; direct code should prefer the strongly typed static fields. */
public final class AdaptiveContentRegistry {
    private static final Map<ResourceCategory, Map<Identifier, ResourceRule<?>>> RULES =
            new EnumMap<>(ResourceCategory.class);
    private static boolean initialized;

    private AdaptiveContentRegistry() {}

    public static synchronized void initialize() {
        if (initialized) return;
        FarmersDelightBlocks.initialize();
        FarmersDelightItems.initialize();
        FarmersDelightEntities.initialize();
        FarmersDelightParticles.initialize();
        FarmersDelightSounds.initialize();
        initialized = true;
    }

    static synchronized void register(ResourceRule<?> rule) {
        Map<Identifier, ResourceRule<?>> entries =
                RULES.computeIfAbsent(rule.category(), ignored -> new HashMap<>());
        ResourceRule<?> previous = entries.putIfAbsent(rule.id(), rule);
        if (previous != null && previous != rule) {
            throw new IllegalStateException("Duplicate adaptive rule for " + rule.category() + "/" + rule.id());
        }
    }

    public static synchronized Optional<ResourceRule<?>> find(ResourceCategory category, Identifier id) {
        return Optional.ofNullable(RULES.getOrDefault(category, Map.of()).get(id));
    }

    public static synchronized <T extends ResourceRule<?>> Optional<T> find(
            ResourceCategory category, Identifier id, Class<T> ruleType
    ) {
        ResourceRule<?> rule = RULES.getOrDefault(category, Map.of()).get(id);
        return ruleType.isInstance(rule) ? Optional.of(ruleType.cast(rule)) : Optional.empty();
    }

    public static ClientContentProfile profileFor(
            ResourceCategory category, Identifier id, ClientProfileResolution resolution
    ) {
        ResourceRule<?> rule = find(category, id).orElse(null);
        if (rule != null) return rule.resolveProfile(resolution);
        return resolution == null ? ClientContentProfile.VANILLA : resolution.profileFor(category, id);
    }

    public static ClientContentProfile profileFor(ServerPlayer player, ResourceCategory category, Identifier id) {
        return profileFor(
                category, id,
                eu.pb4.farmersdelightpatch.impl.profile.ClientProfileNegotiation.getResolution(player).orElse(null)
        );
    }

    public static synchronized Map<ResourceCategory, Map<Identifier, ResourceRule<?>>> snapshot() {
        EnumMap<ResourceCategory, Map<Identifier, ResourceRule<?>>> copy = new EnumMap<>(ResourceCategory.class);
        RULES.forEach((category, rules) -> copy.put(category, Collections.unmodifiableMap(new HashMap<>(rules))));
        return Collections.unmodifiableMap(copy);
    }

    public static synchronized int size() {
        return RULES.values().stream().mapToInt(Map::size).sum();
    }
}
