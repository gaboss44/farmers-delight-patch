package eu.pb4.farmersdelightpatch.impl.config;

import com.google.gson.*;
import eu.pb4.farmersdelightpatch.impl.compat.ClientTranslationsPayload;
import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider;
import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider.VisualProfile;
import eu.pb4.polymer.resourcepack.api.ResourcePackBuilder;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundUpdateAdvancementsPacket;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-owned translation overrides. Values are resolved per player locale and
 * delivered through the transport selected for that player's negotiated profile.
 */
public final class TranslationConfig {
    private static final Path CONFIG_FILE = FabricLoader.getInstance().getConfigDir()
            .resolve("farmers-delight-patch-translations.json");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Object LOCK = new Object();
    private static final List<String> DEFAULT_TARGETS = List.of("vanilla", "polymer_pack", "native", "local_assets");
    private static volatile Snapshot active = Snapshot.empty();

    private TranslationConfig() {
    }

    public static boolean initialize() {
        return reload();
    }

    /** Loads defaults, merges only missing keys, and atomically publishes the result. */
    public static boolean reload() {
        synchronized (LOCK) {
            try {
                Files.createDirectories(CONFIG_FILE.getParent());
                JsonObject defaults = readBundledDefaults();
                JsonObject root;
                if (Files.notExists(CONFIG_FILE)) {
                    root = defaults.deepCopy();
                    Files.writeString(CONFIG_FILE, GSON.toJson(root), StandardCharsets.UTF_8);
                } else {
                    JsonElement parsed = JsonParser.parseString(Files.readString(CONFIG_FILE, StandardCharsets.UTF_8));
                    if (!parsed.isJsonObject()) {
                        throw new IllegalArgumentException("Translation config root must be an object");
                    }
                    root = parsed.getAsJsonObject();
                    if (mergeMissing(root, defaults)) {
                        Files.writeString(CONFIG_FILE, GSON.toJson(root), StandardCharsets.UTF_8);
                    }
                }

                Snapshot candidate = parse(root);
                active = candidate;
                return true;
            } catch (Exception exception) {
                System.getLogger("farmers-delight-polymer-patch").log(System.Logger.Level.ERROR,
                        "Could not load translation config " + CONFIG_FILE + "; retaining previous translations.", exception);
                return false;
            }
        }
    }

    public static Path getConfigFile() {
        return CONFIG_FILE;
    }

    public static int getRuleCount() {
        Snapshot s = active;
        return s.items.size() + s.blocks.size() + s.entities.size() + s.particles.size() + s.advancements.size();
    }

    /**
     * Returns an item display name only for Farmer's Delight registry entries.
     * Block-items use their block translation rule when there is no item rule.
     */
    public static boolean hasItemTranslationRule(Identifier itemId) {
        if (!isFarmerDelightId(itemId)) {
            return false;
        }
        Snapshot s = active;
        return s.items.containsKey(itemId.toString()) || s.blocks.containsKey(itemId.toString());
    }

    public static String itemDisplayName(Identifier itemId, ServerPlayer player, VisualProfile profile) {
        if (!isFarmerDelightId(itemId) || player == null) {
            return null;
        }
        Snapshot s = active;
        TextEntry entry = s.items.get(itemId.toString());
        if (entry == null) {
            entry = s.blocks.get(itemId.toString());
        }
        return resolveForProfile(entry, player, profile);
    }

    public static void sendClientOverrides(ServerPlayer player) {
        VisualProfile profile = ClientVisualProfileProvider.getVisualProfile(player);
        if (profile != VisualProfile.NATIVE && profile != VisualProfile.LOCAL_ASSETS) {
            return;
        }
        if (!ServerPlayNetworking.canSend(player, ClientTranslationsPayload.TYPE)) {
            return;
        }
        Map<String, String> values = clientOverrides(player, profile);
        ServerPlayNetworking.send(player, new ClientTranslationsPayload(values));
    }

    private static Map<String, String> clientOverrides(ServerPlayer player, VisualProfile profile) {
        String locale = playerLocale(player);
        Snapshot s = active;
        Map<String, String> out = new TreeMap<>();
        addClientEntries(out, s.items, locale, profile);
        addClientEntries(out, s.blocks, locale, profile);
        addClientEntries(out, s.entities, locale, profile);
        addClientEntries(out, s.particles, locale, profile);
        for (AdvancementText text : s.advancements.values()) {
            addClientEntry(out, text.title, locale, profile);
            addClientEntry(out, text.description, locale, profile);
        }
        return Map.copyOf(out);
    }

    private static void addClientEntries(Map<String, String> out, Map<String, TextEntry> entries,
                                         String locale, VisualProfile profile) {
        for (TextEntry entry : entries.values()) {
            addClientEntry(out, entry, locale, profile);
        }
    }

    private static void addClientEntry(Map<String, String> out, TextEntry entry, String locale,
                                       VisualProfile profile) {
        if (entry != null && accepts(entry.targets, profile)) {
            out.put(entry.key, resolve(entry, locale, active.defaultLocale));
        }
    }

    /** Writes Polymer-pack translations; Polymer merges this JSON with the upstream FD lang file. */
    public static void addResourcePackTranslations(ResourcePackBuilder builder) {
        Snapshot s = active;
        Map<String, JsonObject> byLocale = new TreeMap<>();
        Set<String> configuredLocales = new TreeSet<>();
        configuredLocales.add(s.defaultLocale);
        collectLocales(configuredLocales, s.items);
        collectLocales(configuredLocales, s.blocks);
        collectLocales(configuredLocales, s.entities);
        collectLocales(configuredLocales, s.particles);
        for (AdvancementText text : s.advancements.values()) {
            collectLocales(configuredLocales, text.title);
            collectLocales(configuredLocales, text.description);
        }
        addPackEntries(byLocale, s.items, configuredLocales);
        addPackEntries(byLocale, s.blocks, configuredLocales);
        addPackEntries(byLocale, s.entities, configuredLocales);
        addPackEntries(byLocale, s.particles, configuredLocales);
        for (AdvancementText text : s.advancements.values()) {
            addPackEntry(byLocale, text.title, configuredLocales);
            addPackEntry(byLocale, text.description, configuredLocales);
        }
        for (Map.Entry<String, JsonObject> locale : byLocale.entrySet()) {
            String path = "assets/farmersdelight/lang/" + locale.getKey() + ".json";
            JsonObject merged = new JsonObject();
            byte[] existing = builder.getDataOrSource(path);
            if (existing != null) {
                JsonElement parsed = JsonParser.parseString(new String(existing, StandardCharsets.UTF_8));
                if (parsed.isJsonObject()) {
                    merged = parsed.getAsJsonObject();
                }
            }
            // Server configuration intentionally wins over the mod's packaged default.
            for (Map.Entry<String, JsonElement> override : locale.getValue().entrySet()) {
                merged.add(override.getKey(), override.getValue().deepCopy());
            }
            builder.addStringData(path, GSON.toJson(merged));
        }
    }

    private static void addPackEntries(Map<String, JsonObject> byLocale, Map<String, TextEntry> entries,
                                       Set<String> configuredLocales) {
        for (TextEntry entry : entries.values()) {
            addPackEntry(byLocale, entry, configuredLocales);
        }
    }

    private static void collectLocales(Set<String> target, Map<String, TextEntry> entries) {
        for (TextEntry entry : entries.values()) {
            collectLocales(target, entry);
        }
    }

    private static void collectLocales(Set<String> target, TextEntry entry) {
        if (entry != null) {
            target.addAll(entry.locales.keySet());
        }
    }

    private static void addPackEntry(Map<String, JsonObject> byLocale, TextEntry entry,
                                     Set<String> configuredLocales) {
        if (entry == null || !entry.targets.contains(Target.POLYMER_PACK)) {
            return;
        }
        for (String locale : configuredLocales) {
            byLocale.computeIfAbsent(locale, ignored -> new JsonObject())
                    .addProperty(entry.key, resolve(entry, locale, active.defaultLocale));
        }
    }

    /**
     * Rewrites the display components only for packless vanilla clients. Their
     * language registry cannot be extended by the server, but literal components
     * in this advancement packet are fully supported by the vanilla protocol.
     */
    public static Packet<?> translateVanillaAdvancements(Packet<?> packet, ServerPlayer player) {
        VisualProfile profile = ClientVisualProfileProvider.getVisualProfile(player);
        if (!(packet instanceof ClientboundUpdateAdvancementsPacket update)
                || (profile != VisualProfile.VANILLA && profile != VisualProfile.POLYMER_PACK)) {
            return packet;
        }
        List<ClientboundUpdateAdvancementsPacket.PositionedAdvancement> added = new ArrayList<>(update.added().size());
        boolean changed = false;
        for (ClientboundUpdateAdvancementsPacket.PositionedAdvancement positioned : update.added()) {
            AdvancementHolder holder = positioned.advancement();
            if (!isFarmerDelightId(holder.id())) {
                added.add(positioned);
                continue;
            }

            Advancement advancement = holder.value();
            Optional<DisplayInfo> display = advancement.display().map(info -> {
                AdvancementText rule = active.advancements.get(holder.id().toString());
                if (rule == null) {
                    return info;
                }
                String title = resolveForProfile(rule.title, player, profile);
                String description = resolveForProfile(rule.description, player, profile);
                if (title == null && description == null) {
                    return info;
                }
                return new DisplayInfo(
                        info.icon(),
                        title == null ? info.title() : Component.literal(title),
                        description == null ? info.description() : Component.literal(description),
                        info.background(), info.type(), info.showToast(), info.announceToChat(), info.hidden()
                );
            });

            if (display.equals(advancement.display())) {
                added.add(positioned);
                continue;
            }

            changed = true;
            Advancement translated = new Advancement(
                    advancement.parent(), display, advancement.rewards(), advancement.criteria(),
                    advancement.requirements(), advancement.sendsTelemetryEvent(), advancement.name()
            );
            added.add(new ClientboundUpdateAdvancementsPacket.PositionedAdvancement(
                    new AdvancementHolder(holder.id(), translated), positioned.x(), positioned.y()
            ));
        }

        return changed
                ? new ClientboundUpdateAdvancementsPacket(update.shouldReset(), added, update.removed(),
                        update.progress(), update.showAdvancements())
                : packet;
    }

    private static String resolveForProfile(TextEntry entry, ServerPlayer player, VisualProfile profile) {
        if (entry == null || player == null || !accepts(entry.targets, profile)) {
            return null;
        }
        return resolve(entry, playerLocale(player), active.defaultLocale);
    }

    private static boolean accepts(Set<Target> targets, VisualProfile profile) {
        return switch (profile) {
            case VANILLA -> targets.contains(Target.VANILLA);
            case POLYMER_PACK -> targets.contains(Target.POLYMER_PACK);
            case NATIVE -> targets.contains(Target.NATIVE);
            case LOCAL_ASSETS -> targets.contains(Target.LOCAL_ASSETS) || targets.contains(Target.NATIVE);
        };
    }

    private static boolean isFarmerDelightId(Identifier id) {
        return id != null && id.getNamespace().equals("farmersdelight");
    }

    private static String playerLocale(ServerPlayer player) {
        String locale = player.clientInformation().language();
        return normalizeLocale(locale == null || locale.isBlank() ? "en_us" : locale);
    }

    private static String resolve(TextEntry entry, String requestedLocale, String defaultLocale) {
        String locale = normalizeLocale(requestedLocale);
        String exact = entry.locales.get(locale);
        if (exact != null) {
            return exact;
        }

        // Minecraft clients may use regional locales not explicitly listed in the config.
        int separator = locale.indexOf('_');
        String language = separator < 0 ? locale : locale.substring(0, separator);
        if (!language.isBlank()) {
            String configuredFallback = active.languageFallbacks.get(language);
            if (configuredFallback != null) {
                String languageValue = entry.locales.get(configuredFallback);
                if (languageValue != null) {
                    return languageValue;
                }
            }
            if (defaultLocale.startsWith(language + "_")) {
                String languageDefault = entry.locales.get(defaultLocale);
                if (languageDefault != null) {
                    return languageDefault;
                }
            }
            for (Map.Entry<String, String> candidate : new TreeMap<>(entry.locales).entrySet()) {
                if (candidate.getKey().startsWith(language + "_")) {
                    return candidate.getValue();
                }
            }
        }

        return entry.locales.getOrDefault(defaultLocale, entry.defaultValue);
    }

    private static String normalizeLocale(String locale) {
        return locale.toLowerCase(Locale.ROOT).replace('-', '_');
    }

    private static JsonObject readBundledDefaults() throws Exception {
        try (InputStream stream = TranslationConfig.class.getResourceAsStream("/fdpatch-default-translations.json")) {
            if (stream == null) {
                throw new IllegalStateException("Missing fdpatch-default-translations.json in the mod jar");
            }
            JsonElement element = JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
            if (!element.isJsonObject()) {
                throw new IllegalArgumentException("Bundled translation defaults must be an object");
            }
            JsonObject defaults = element.getAsJsonObject();
            addMissingRegistryTranslations(defaults);
            return defaults;
        }
    }

    /**
     * Adds an editable fallback name for any newly registered Farmer's Delight
     * item/block/entity/particle that has no upstream language entry yet.
     */
    private static void addMissingRegistryTranslations(JsonObject root) {
        JsonObject items = translationCategory(root, "items");
        JsonObject blocks = translationCategory(root, "blocks");
        BuiltInRegistries.ITEM.forEach(item -> {
            Identifier id = BuiltInRegistries.ITEM.getKey(item);
            if (isFarmerDelightId(id) && !items.has(id.toString()) && !blocks.has(id.toString())) {
                String value = defaultDisplayName(id);
                items.add(id.toString(), defaultTextEntry("item." + id.getNamespace() + "." + id.getPath(), value));
            }
        });

        BuiltInRegistries.BLOCK.forEach(block -> {
            Identifier id = BuiltInRegistries.BLOCK.getKey(block);
            if (isFarmerDelightId(id) && !blocks.has(id.toString())) {
                String value = defaultDisplayName(id);
                blocks.add(id.toString(), defaultTextEntry("block." + id.getNamespace() + "." + id.getPath(), value));
            }
        });

        JsonObject entities = translationCategory(root, "entities");
        BuiltInRegistries.ENTITY_TYPE.forEach(entity -> {
            Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(entity);
            if (isFarmerDelightId(id) && !entities.has(id.toString())) {
                entities.add(id.toString(), defaultTextEntry(
                        "entity." + id.getNamespace() + "." + id.getPath(), defaultDisplayName(id),
                        "polymer_pack", "native", "local_assets"));
            }
        });

        JsonObject particles = translationCategory(root, "particles");
        BuiltInRegistries.PARTICLE_TYPE.forEach(particle -> {
            Identifier id = BuiltInRegistries.PARTICLE_TYPE.getKey(particle);
            if (isFarmerDelightId(id) && !particles.has(id.toString())) {
                particles.add(id.toString(), defaultTextEntry(
                        "particle." + id.getNamespace() + "." + id.getPath(), defaultDisplayName(id),
                        "polymer_pack", "native", "local_assets"));
            }
        });
    }

    private static JsonObject translationCategory(JsonObject root, String name) {
        JsonElement existing = root.get(name);
        if (existing == null || !existing.isJsonObject()) {
            JsonObject created = new JsonObject();
            root.add(name, created);
            return created;
        }
        return existing.getAsJsonObject();
    }

    private static JsonObject defaultTextEntry(String key, String value, String... targets) {
        JsonObject entry = new JsonObject();
        entry.addProperty("key", key);
        entry.addProperty("default", value);
        JsonObject locales = new JsonObject();
        locales.addProperty("en_us", value);
        entry.add("locales", locales);
        JsonArray sendTo = new JsonArray();
        String[] selected = targets.length == 0
                ? new String[]{"vanilla", "polymer_pack", "native", "local_assets"}
                : targets;
        for (String target : selected) {
            sendTo.add(target);
        }
        entry.add("send_to", sendTo);
        return entry;
    }

    private static String defaultDisplayName(Identifier id) {
        String[] words = id.getPath().replace('_', ' ').split(" +");
        StringBuilder name = new StringBuilder();
        for (String word : words) {
            if (word.isEmpty()) {
                continue;
            }
            if (!name.isEmpty()) {
                name.append(' ');
            }
            name.append(Character.toUpperCase(word.charAt(0)));
            if (word.length() > 1) {
                name.append(word.substring(1));
            }
        }
        return name.isEmpty() ? id.toString() : name.toString();
    }

    private static boolean mergeMissing(JsonObject target, JsonObject defaults) {
        boolean changed = false;
        for (Map.Entry<String, JsonElement> entry : defaults.entrySet()) {
            JsonElement existing = target.get(entry.getKey());
            if (existing == null) {
                target.add(entry.getKey(), entry.getValue().deepCopy());
                changed = true;
            } else if (existing.isJsonObject() && entry.getValue().isJsonObject()) {
                changed |= mergeMissing(existing.getAsJsonObject(), entry.getValue().getAsJsonObject());
            }
        }
        return changed;
    }

    private static Snapshot parse(JsonObject root) {
        if (!root.has("schema_version") || root.get("schema_version").getAsInt() != 1) {
            throw new IllegalArgumentException("Unsupported or missing translation schema_version; expected 1");
        }
        String defaultLocale = normalizeLocale(root.has("default_locale")
                ? root.get("default_locale").getAsString() : "en_us");
        if (!defaultLocale.matches("[a-z]{2,3}(_[a-z0-9]{2,4})?")) {
            throw new IllegalArgumentException("Invalid default_locale: " + defaultLocale);
        }
        return new Snapshot(
                readCategory(root, "items"),
                readCategory(root, "blocks"),
                readCategory(root, "entities"),
                readCategory(root, "particles"),
                readAdvancements(root),
                defaultLocale,
                readLanguageFallbacks(root)
        );
    }

    private static Map<String, String> readLanguageFallbacks(JsonObject root) {
        JsonObject object = optionalObject(root, "language_fallbacks");
        Map<String, String> result = new HashMap<>();
        for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
            String language = entry.getKey().toLowerCase(Locale.ROOT);
            if (!language.matches("[a-z]{2,3}")) {
                throw new IllegalArgumentException("language_fallbacks keys must be ISO-style language codes: " + entry.getKey());
            }
            if (!entry.getValue().isJsonPrimitive() || !entry.getValue().getAsJsonPrimitive().isString()) {
                throw new IllegalArgumentException("language_fallbacks." + language + " must be a locale string");
            }
            String locale = normalizeLocale(entry.getValue().getAsString());
            if (!locale.matches("[a-z]{2,3}(_[a-z0-9]{2,4})?")) {
                throw new IllegalArgumentException("Invalid language fallback locale for " + language + ": " + locale);
            }
            result.put(language, locale);
        }
        return Map.copyOf(result);
    }

    private static Map<String, TextEntry> readCategory(JsonObject root, String category) {
        JsonObject object = optionalObject(root, category);
        Map<String, TextEntry> out = new HashMap<>();
        for (Map.Entry<String, JsonElement> item : object.entrySet()) {
            Identifier id = Identifier.tryParse(item.getKey());
            if (!isFarmerDelightId(id)) {
                throw new IllegalArgumentException(category + " resource IDs must use the farmersdelight namespace: " + item.getKey());
            }
            if (!item.getValue().isJsonObject()) {
                throw new IllegalArgumentException(category + "." + item.getKey() + " must be an object");
            }
            TextEntry value = readText(item.getValue().getAsJsonObject(), category + "." + item.getKey());
            validateComponentKey(category, value.key);
            out.put(id.toString(), value);
        }
        return Map.copyOf(out);
    }

    private static Map<String, AdvancementText> readAdvancements(JsonObject root) {
        JsonObject object = optionalObject(root, "advancements");
        Map<String, AdvancementText> out = new HashMap<>();
        for (Map.Entry<String, JsonElement> item : object.entrySet()) {
            Identifier id = Identifier.tryParse(item.getKey());
            if (!isFarmerDelightId(id)) {
                throw new IllegalArgumentException("advancements resource IDs must use farmersdelight namespace: " + item.getKey());
            }
            if (!item.getValue().isJsonObject()) {
                throw new IllegalArgumentException("advancements." + item.getKey() + " must be an object");
            }
            JsonObject entry = item.getValue().getAsJsonObject();
            TextEntry title = entry.has("title") ? readText(entry.getAsJsonObject("title"), item.getKey() + ".title") : null;
            TextEntry description = entry.has("description") ? readText(entry.getAsJsonObject("description"), item.getKey() + ".description") : null;
            if (title == null && description == null) {
                throw new IllegalArgumentException("Advancement " + item.getKey() + " must define title and/or description");
            }
            if (title != null) validateComponentKey("advancement title", title.key);
            if (description != null) validateComponentKey("advancement description", description.key);
            out.put(id.toString(), new AdvancementText(title, description));
        }
        return Map.copyOf(out);
    }

    private static TextEntry readText(JsonObject object, String location) {
        String key = requiredString(object, "key", location);
        String defaultValue = requiredString(object, "default", location);
        if (key.length() > 256 || defaultValue.length() > 1024 || defaultValue.isBlank()) {
            throw new IllegalArgumentException(location + " key/default has an invalid length or an empty default");
        }

        Map<String, String> locales = new HashMap<>();
        if (object.has("locales")) {
            JsonObject localeObject = optionalObject(object, "locales");
            for (Map.Entry<String, JsonElement> entry : localeObject.entrySet()) {
                String locale = normalizeLocale(entry.getKey());
                if (!locale.matches("[a-z]{2,3}(_[a-z0-9]{2,4})?")) {
                    throw new IllegalArgumentException(location + ".locales has an invalid locale: " + entry.getKey());
                }
                if (!entry.getValue().isJsonPrimitive() || !entry.getValue().getAsJsonPrimitive().isString()) {
                    throw new IllegalArgumentException(location + ".locales." + locale + " must be a string");
                }
                String value = entry.getValue().getAsString();
                if (value.isBlank() || value.length() > 1024) {
                    throw new IllegalArgumentException(location + ".locales." + locale + " must contain 1..1024 characters");
                }
                locales.put(locale, value);
            }
        }

        Set<Target> targets = location.startsWith("entities.") || location.startsWith("particles.")
                ? EnumSet.of(Target.POLYMER_PACK, Target.NATIVE, Target.LOCAL_ASSETS)
                : EnumSet.allOf(Target.class);
        if (object.has("send_to")) {
            JsonElement element = object.get("send_to");
            if (!element.isJsonArray() || element.getAsJsonArray().isEmpty()) {
                throw new IllegalArgumentException(location + ".send_to must be a non-empty array");
            }
            targets.clear();
            for (JsonElement value : element.getAsJsonArray()) {
                if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
                    throw new IllegalArgumentException(location + ".send_to values must be strings");
                }
                String targetName = value.getAsString();
                if (targetName.equals("vanilla")
                        && (location.startsWith("entities.") || location.startsWith("particles."))) {
                    System.getLogger("farmers-delight-polymer-patch").log(System.Logger.Level.WARNING,
                            "Ignoring unsupported send_to=vanilla for " + location
                                    + "; vanilla has no language-dictionary protocol for entities or particles.");
                    continue;
                }
                targets.add(switch (targetName) {
                    case "vanilla" -> Target.VANILLA;
                    case "polymer_pack" -> Target.POLYMER_PACK;
                    case "native" -> Target.NATIVE;
                    case "local_assets" -> Target.LOCAL_ASSETS;
                    default -> throw new IllegalArgumentException("Unknown translation send_to target: " + targetName);
                });
            }
        }
        return new TextEntry(key, defaultValue, Map.copyOf(locales), Set.copyOf(targets));
    }

    private static void validateComponentKey(String category, String key) {
        String prefix = switch (category) {
            case "items" -> "item.farmersdelight.";
            case "blocks" -> "block.farmersdelight.";
            case "entities" -> "entity.farmersdelight.";
            case "particles" -> "particle.farmersdelight.";
            case "advancement title", "advancement description" -> "advancements.farmersdelight.";
            default -> throw new IllegalArgumentException("Unknown translation category: " + category);
        };
        if (!key.startsWith(prefix)) {
            throw new IllegalArgumentException("Translation key for " + category
                    + " must start with '" + prefix + "'. Vanilla component keys are never overridden: " + key);
        }
    }

    private static String requiredString(JsonObject object, String key, String location) {
        JsonElement element = object.get(key);
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException(location + "." + key + " must be a string");
        }
        return element.getAsString();
    }

    private static JsonObject optionalObject(JsonObject object, String key) {
        JsonElement element = object.get(key);
        if (element == null) return new JsonObject();
        if (!element.isJsonObject()) throw new IllegalArgumentException(key + " must be an object");
        return element.getAsJsonObject();
    }

    private enum Target {
        VANILLA, POLYMER_PACK, NATIVE, LOCAL_ASSETS
    }

    private record TextEntry(String key, String defaultValue, Map<String, String> locales, Set<Target> targets) {
    }

    private record AdvancementText(TextEntry title, TextEntry description) {
    }

    private record Snapshot(Map<String, TextEntry> items, Map<String, TextEntry> blocks,
                            Map<String, TextEntry> entities, Map<String, TextEntry> particles,
                            Map<String, AdvancementText> advancements, String defaultLocale,
                            Map<String, String> languageFallbacks) {
        private static Snapshot empty() {
            return new Snapshot(Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), "en_us", Map.of());
        }
    }
}
