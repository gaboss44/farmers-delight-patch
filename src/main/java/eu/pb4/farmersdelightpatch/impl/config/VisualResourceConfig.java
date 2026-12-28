package eu.pb4.farmersdelightpatch.impl.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import eu.pb4.farmersdelightpatch.impl.compat.ClientVisualProfileProvider.VisualProfile;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.Reader;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

/**
 * Server-owned, per-resource visual delivery rules.
 *
 * The live snapshot is immutable and replaced only after the whole file has
 * parsed and validated successfully. Packet callbacks can therefore read it
 * without locks while an administrator reloads the file.
 */
public final class VisualResourceConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger("farmers-delight-polymer-patch");
    private static final Path CONFIG_FILE = FabricLoader.getInstance().getConfigDir()
            .resolve("farmers-delight-polymer-patch.json");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Object RELOAD_LOCK = new Object();

    private static final String DEFAULT_CONFIG = """
            {
              "schema_version": 2,
              "items": {
                "farmersdelight:tomato_seeds": {
                  "vanilla": {
                    "replacement": "minecraft:wheat_seeds",
                    "display_name": "Tomato Seeds"
                  },
                  "polymer_pack": {
                    "replacement": "minecraft:trial_key"
                  }
                },
                "farmersdelight:wild_tomatoes": {
                  "vanilla": {
                    "replacement": "minecraft:azure_bluet",
                    "display_name": "Wild Tomatoes"
                  },
                  "polymer_pack": {
                    "replacement": "minecraft:trial_key"
                  }
                },
                "farmersdelight:stove": {
                  "vanilla": {
                    "replacement": "minecraft:smoker",
                    "display_name": "Stove"
                  },
                  "polymer_pack": {
                    "replacement": "minecraft:trial_key"
                  }
                },
                "farmersdelight:cutting_board": {
                  "vanilla": {
                    "replacement": "minecraft:oak_trapdoor",
                    "display_name": "Cutting Board"
                  },
                  "polymer_pack": {
                    "replacement": "minecraft:trial_key"
                  }
                },
                "farmersdelight:skillet": {
                  "vanilla": {
                    "replacement": "minecraft:iron_ingot",
                    "display_name": "Skillet"
                  },
                  "polymer_pack": {
                    "replacement": "minecraft:trial_key"
                  }
                }
              },
              "blocks": {
                "farmersdelight:tomatoes": {
                  "vanilla": {
                    "replacement": "minecraft:wheat",
                    "model_enabled": false
                  },
                  "polymer_pack": {
                    "model_enabled": true
                  }
                },
                "farmersdelight:budding_tomatoes": {
                  "vanilla": {
                    "replacement": "minecraft:wheat",
                    "model_enabled": false
                  },
                  "polymer_pack": {
                    "model_enabled": true
                  }
                },
                "farmersdelight:wild_tomatoes": {
                  "vanilla": {
                    "replacement": "minecraft:azure_bluet",
                    "model_enabled": false
                  },
                  "polymer_pack": {
                    "model_enabled": true
                  }
                },
                "farmersdelight:stove": {
                  "vanilla": {
                    "replacement": "minecraft:smoker",
                    "model_enabled": false
                  },
                  "polymer_pack": {
                    "model_enabled": true
                  }
                },
                "farmersdelight:beetroot_crate": {
                  "vanilla": {
                    "replacement": "minecraft:oak_planks",
                    "properties": {
                      "mining": {
                        "mode": "auto"
                      }
                    }
                  },
                  "polymer_pack": {
                    "replacement": "minecraft:oak_planks",
                    "model_enabled": true,
                    "properties": {
                      "mining": {
                        "mode": "client"
                      }
                    }
                  },
                  "native": {
                    "properties": {
                      "mining": {
                        "mode": "auto"
                      }
                    }
                  }
                }
              },
              "entities": {},
              "particles": {
                "farmersdelight:star": {
                  "vanilla": {
                    "replacement": "minecraft:firework"
                  },
                  "polymer_pack": {
                    "replacement": "minecraft:firework"
                  }
                }
              }
            }
            """;

    private static volatile Snapshot active = Snapshot.empty();

    private VisualResourceConfig() {
    }

    /** Creates the first config file and loads its initial snapshot. */
    public static boolean initialize() {
        try {
            Files.createDirectories(CONFIG_FILE.getParent());
            JsonObject defaults = readBundledDefaults();
            if (Files.notExists(CONFIG_FILE)) {
                Files.writeString(CONFIG_FILE, GSON.toJson(defaults), StandardCharsets.UTF_8);
            } else {
                JsonElement parsed = JsonParser.parseString(Files.readString(CONFIG_FILE, StandardCharsets.UTF_8));
                if (!parsed.isJsonObject()) {
                    throw new IllegalArgumentException("Visual config root must be an object");
                }
                JsonObject existing = parsed.getAsJsonObject();
                boolean changed = migrateVersionOne(existing);
                changed |= mergeMissing(existing, defaults);
                if (changed) {
                    Files.writeString(CONFIG_FILE, GSON.toJson(existing), StandardCharsets.UTF_8);
                }
            }
        } catch (Exception exception) {
            LOGGER.error("Could not merge bundled visual defaults into {}.", CONFIG_FILE, exception);
            return false;
        }
        return reload();
    }

    /**
     * Version 1 used a FactoryTools display entity for the Polymer-pack model.
     * Version 2 renders the model directly through the vanilla BlockState.
     * Upgrade generated v1 defaults so they select that direct state and allow
     * the client to run its native mining clock. Explicit server/client modes
     * other than the old "auto" value are preserved.
     */
    private static boolean migrateVersionOne(JsonObject root) {
        JsonElement versionElement = root.get("schema_version");
        int version = versionElement != null && versionElement.isJsonPrimitive()
                ? versionElement.getAsInt() : 1;
        if (version >= 2) {
            return false;
        }
        if (version != 1) {
            throw new IllegalArgumentException("Cannot migrate visual config schema_version " + version);
        }

        JsonObject blocks = categoryObject(root, "blocks");
        for (Map.Entry<String, JsonElement> entry : blocks.entrySet()) {
            if (!entry.getValue().isJsonObject()) {
                continue;
            }
            JsonObject profiles = entry.getValue().getAsJsonObject();
            JsonElement packElement = profiles.get("polymer_pack");
            if (packElement == null || !packElement.isJsonObject()) {
                continue;
            }

            JsonObject pack = packElement.getAsJsonObject();
            pack.addProperty("model_enabled", true);
            migrateMiningMode(profiles, "vanilla");
            migrateMiningMode(profiles, "polymer_pack");
        }

        root.addProperty("schema_version", 2);
        LOGGER.info("Migrated visual config {} from schema v1 to v2: Polymer-pack blocks now use native blockstate models and client-predicted mining.", CONFIG_FILE);
        return true;
    }

    private static void migrateMiningMode(JsonObject profiles, String profileName) {
        JsonElement profileElement = profiles.get(profileName);
        if (profileElement == null || !profileElement.isJsonObject()) {
            return;
        }
        JsonObject profile = profileElement.getAsJsonObject();
        JsonObject properties = categoryObject(profile, "properties");
        JsonObject mining = categoryObject(properties, "mining");
        String mode = optionalString(mining, "mode");
        if (mode == null || mode.equals("auto")) {
            mining.addProperty("mode", "client");
        }
    }

    private static JsonObject readBundledDefaults() throws Exception {
        try (InputStream stream = VisualResourceConfig.class.getResourceAsStream("/fdpatch-default-visual-config.json")) {
            if (stream == null) {
                JsonObject legacy = JsonParser.parseString(DEFAULT_CONFIG).getAsJsonObject();
                addMissingRegistryRules(legacy);
                return legacy;
            }
            JsonElement parsed = JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
            if (!parsed.isJsonObject()) {
                throw new IllegalArgumentException("Bundled visual defaults must be an object");
            }
            JsonObject defaults = parsed.getAsJsonObject();
            addMissingRegistryRules(defaults);
            return defaults;
        }
    }

    /**
     * Adds editable default entries for every registered Farmer's Delight
     * resource, including resources that do not have a standalone lang key.
     * This keeps the generated config complete when FD adds registry entries.
     */
    private static void addMissingRegistryRules(JsonObject root) {
        JsonObject items = categoryObject(root, "items");
        BuiltInRegistries.ITEM.forEach(item -> {
            Identifier id = BuiltInRegistries.ITEM.getKey(item);
            if (id != null && "farmersdelight".equals(id.getNamespace())) {
                if (!items.has(id.toString())) {
                    items.add(id.toString(), defaultVisualRule(false, true));
                }
            }
        });

        JsonObject blocks = categoryObject(root, "blocks");
        BuiltInRegistries.BLOCK.forEach(block -> {
            Identifier id = BuiltInRegistries.BLOCK.getKey(block);
            if (id != null && "farmersdelight".equals(id.getNamespace()) && !blocks.has(id.toString())) {
                blocks.add(id.toString(), defaultVisualRule(true, false));
            }
        });

        JsonObject entities = categoryObject(root, "entities");
        BuiltInRegistries.ENTITY_TYPE.forEach(entity -> {
            Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(entity);
            if (id != null && "farmersdelight".equals(id.getNamespace()) && !entities.has(id.toString())) {
                entities.add(id.toString(), defaultVisualRule(false, false));
            }
        });

        JsonObject particles = categoryObject(root, "particles");
        BuiltInRegistries.PARTICLE_TYPE.forEach(particle -> {
            Identifier id = BuiltInRegistries.PARTICLE_TYPE.getKey(particle);
            if (id != null && "farmersdelight".equals(id.getNamespace()) && !particles.has(id.toString())) {
                particles.add(id.toString(), defaultVisualRule(false, false));
            }
        });
    }

    private static JsonObject categoryObject(JsonObject root, String name) {
        JsonElement current = root.get(name);
        if (current == null || !current.isJsonObject()) {
            JsonObject created = new JsonObject();
            root.add(name, created);
            return created;
        }
        return current.getAsJsonObject();
    }

    private static JsonObject defaultVisualRule(boolean block, boolean item) {
        JsonObject result = new JsonObject();
        JsonObject vanilla = new JsonObject();
        JsonObject polymerPack = new JsonObject();
        JsonObject nativeProfile = new JsonObject();

        if (block) {
            addDefaultMining(vanilla, "client");
            addDefaultMining(polymerPack, "client");
            addDefaultMining(nativeProfile, "auto");
            polymerPack.addProperty("model_enabled", true);
        }
        if (item) {
            polymerPack.addProperty("replacement", "minecraft:trial_key");
        }

        result.add("vanilla", vanilla);
        result.add("polymer_pack", polymerPack);
        result.add("native", nativeProfile);
        return result;
    }

    private static void addDefaultMining(JsonObject profile, String mode) {
        JsonObject properties = new JsonObject();
        JsonObject mining = new JsonObject();
        mining.addProperty("mode", mode);
        properties.add("mining", mining);
        profile.add("properties", properties);
    }

    private static boolean mergeMissing(JsonObject target, JsonObject defaults) {
        boolean changed = false;
        for (Map.Entry<String, JsonElement> entry : defaults.entrySet()) {
            JsonElement current = target.get(entry.getKey());
            if (current == null) {
                target.add(entry.getKey(), entry.getValue().deepCopy());
                changed = true;
            } else if (current.isJsonObject() && entry.getValue().isJsonObject()) {
                changed |= mergeMissing(current.getAsJsonObject(), entry.getValue().getAsJsonObject());
            }
        }
        return changed;
    }

    /**
     * Loads and validates the complete config. A bad edit never replaces the
     * currently active snapshot.
     */
    public static boolean reload() {
        synchronized (RELOAD_LOCK) {
            try {
                Files.createDirectories(CONFIG_FILE.getParent());
                if (Files.notExists(CONFIG_FILE)) {
                    Files.writeString(CONFIG_FILE, DEFAULT_CONFIG, StandardCharsets.UTF_8);
                    LOGGER.info("Created visual delivery config at {}", CONFIG_FILE);
                }

                JsonElement parsed;
                try (Reader reader = Files.newBufferedReader(CONFIG_FILE, StandardCharsets.UTF_8)) {
                    parsed = JsonParser.parseReader(reader);
                }

                if (parsed == null || !parsed.isJsonObject()) {
                    throw new IllegalArgumentException("The config root must be a JSON object");
                }

                Snapshot candidate = parse(parsed.getAsJsonObject());
                active = candidate;
                LOGGER.info("Loaded visual delivery config: {} item, {} block, {} entity and {} particle rules from {}",
                        candidate.items().size(), candidate.blocks().size(), candidate.entities().size(),
                        candidate.particles().size(), CONFIG_FILE);
                return true;
            } catch (Exception exception) {
                LOGGER.error("Could not reload visual delivery config at {}. The previous settings remain active.",
                        CONFIG_FILE, exception);
                return false;
            }
        }
    }

    public static Path getConfigFile() {
        return CONFIG_FILE;
    }

    public static int getRuleCount() {
        Snapshot snapshot = active;
        return snapshot.items().size() + snapshot.blocks().size()
                + snapshot.entities().size() + snapshot.particles().size();
    }

    public static Item itemReplacement(Identifier resourceId, VisualProfile profile, Item fallback) {
        String targetId = replacement(Kind.ITEM, resourceId, profile);
        if (targetId == null) {
            return fallback;
        }

        Item target = BuiltInRegistries.ITEM.getValue(Identifier.parse(targetId));
        return target == null || target == Items.AIR ? fallback : target;
    }

    public static Identifier itemModel(Identifier resourceId, VisualProfile profile) {
        String model = value(Kind.ITEM, resourceId, profile, Field.MODEL);
        return model == null ? null : Identifier.tryParse(model);
    }

    public static String itemDisplayName(Identifier resourceId, VisualProfile profile) {
        return value(Kind.ITEM, resourceId, profile, Field.DISPLAY_NAME);
    }

    public static BlockState blockReplacement(Identifier resourceId, VisualProfile profile,
                                              BlockState originalState, BlockState fallbackState) {
        String targetId = replacement(Kind.BLOCK, resourceId, profile);
        if (targetId == null) {
            return fallbackState;
        }

        Block target = BuiltInRegistries.BLOCK.getValue(Identifier.parse(targetId));
        if (target == null) {
            return fallbackState;
        }

        return target.defaultBlockState().withPropertiesOf(originalState);
    }

    /**
     * Returns a defensive copy of the extensible, per-resource/per-profile
     * properties object. Resource-specific consumers validate and interpret
     * only the keys they own.
     */
    public static JsonObject properties(ResourceKind kind, Identifier resourceId, VisualProfile profile) {
        VisualProfile configProfile = profile == VisualProfile.LOCAL_ASSETS ? VisualProfile.NATIVE : profile;
        ProfileRule rule = findRule(toKind(kind), resourceId, configProfile);
        return rule == null ? new JsonObject() : rule.properties().deepCopy();
    }

    /**
     * Controls whether a Polymer block delegates crack progression to vanilla
     * client prediction or keeps Polymer's authoritative server-side mining.
     */
    public static MiningSettings blockMiningSettings(Identifier resourceId, VisualProfile profile) {
        VisualProfile configProfile = profile == VisualProfile.LOCAL_ASSETS ? VisualProfile.VANILLA : profile;
        ProfileRule rule = findRule(Kind.BLOCK, resourceId, configProfile);
        return rule == null || rule.miningSettings() == null
                ? defaultMiningSettings(configProfile)
                : rule.miningSettings();
    }

    private static Kind toKind(ResourceKind kind) {
        return switch (kind) {
            case ITEM -> Kind.ITEM;
            case BLOCK -> Kind.BLOCK;
            case ENTITY -> Kind.ENTITY;
            case PARTICLE -> Kind.PARTICLE;
        };
    }

    public static boolean isBlockModelEnabled(Identifier resourceId, VisualProfile profile, boolean defaultValue) {
        ProfileRule rule = findRule(Kind.BLOCK, resourceId, profile);
        return rule == null || rule.modelEnabled() == null ? defaultValue : rule.modelEnabled();
    }

    public static EntityType<?> entityReplacement(Identifier resourceId, VisualProfile profile,
                                                  EntityType<?> fallback) {
        String targetId = replacement(Kind.ENTITY, resourceId, profile);
        if (targetId == null) {
            return fallback;
        }

        EntityType<?> target = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse(targetId));
        return target == null ? fallback : target;
    }

    public static ParticleOptions particleReplacement(Identifier resourceId, VisualProfile profile,
                                                       ParticleOptions fallback) {
        String targetId = replacement(Kind.PARTICLE, resourceId, profile);
        if (targetId == null) {
            return fallback;
        }

        ParticleType<?> target = BuiltInRegistries.PARTICLE_TYPE.getValue(Identifier.parse(targetId));
        return target instanceof ParticleOptions options ? options : fallback;
    }

    private static String replacement(Kind kind, Identifier resourceId, VisualProfile profile) {
        return value(kind, resourceId, profile, Field.REPLACEMENT);
    }

    private static String value(Kind kind, Identifier resourceId, VisualProfile profile, Field field) {
        ProfileRule rule = findRule(kind, resourceId, profile);
        if (rule == null) {
            return null;
        }

        return switch (field) {
            case REPLACEMENT -> rule.replacement();
            case MODEL -> rule.model();
            case DISPLAY_NAME -> rule.displayName();
        };
    }

    private static ProfileRule findRule(Kind kind, Identifier resourceId, VisualProfile profile) {
        if (resourceId == null || profile == null) {
            return null;
        }

        Snapshot snapshot = active;
        Map<String, ResourceRule> category = switch (kind) {
            case ITEM -> snapshot.items();
            case BLOCK -> snapshot.blocks();
            case ENTITY -> snapshot.entities();
            case PARTICLE -> snapshot.particles();
        };

        ResourceRule rule = category.get(resourceId.toString());
        return rule == null ? null : rule.profiles().get(profile);
    }

    private static Snapshot parse(JsonObject root) {
        JsonElement versionElement = root.get("schema_version");
        if (versionElement == null || !versionElement.isJsonPrimitive()
                || !versionElement.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("Missing numeric schema_version");
        }

        int version = versionElement.getAsInt();
        if (version != 1 && version != 2) {
            throw new IllegalArgumentException("Unsupported schema_version " + version + "; expected 1 or 2");
        }

        return new Snapshot(
                readCategory(root, "items"),
                readCategory(root, "blocks"),
                readCategory(root, "entities"),
                readCategory(root, "particles")
        );
    }

    private static Map<String, ResourceRule> readCategory(JsonObject root, String categoryName) {
        JsonElement categoryElement = root.get(categoryName);
        if (categoryElement == null) {
            return Map.of();
        }
        if (!categoryElement.isJsonObject()) {
            throw new IllegalArgumentException("'" + categoryName + "' must be a JSON object");
        }

        Kind kind = switch (categoryName) {
            case "items" -> Kind.ITEM;
            case "blocks" -> Kind.BLOCK;
            case "entities" -> Kind.ENTITY;
            case "particles" -> Kind.PARTICLE;
            default -> throw new IllegalArgumentException("Unknown resource category: " + categoryName);
        };
        Map<String, ResourceRule> rules = new HashMap<>();
        for (Map.Entry<String, JsonElement> entry : categoryElement.getAsJsonObject().entrySet()) {
            Identifier resourceId = Identifier.tryParse(entry.getKey());
            if (resourceId == null) {
                throw new IllegalArgumentException("Invalid resource identifier in " + categoryName + ": " + entry.getKey());
            }
            if (!entry.getValue().isJsonObject()) {
                throw new IllegalArgumentException("Rule for " + entry.getKey() + " must be a JSON object");
            }

            Map<VisualProfile, ProfileRule> profiles = new EnumMap<>(VisualProfile.class);
            for (Map.Entry<String, JsonElement> profileEntry : entry.getValue().getAsJsonObject().entrySet()) {
                VisualProfile profile = parseProfile(profileEntry.getKey());
                if (!profileEntry.getValue().isJsonObject()) {
                    throw new IllegalArgumentException("Profile '" + profileEntry.getKey() + "' for "
                            + entry.getKey() + " must be a JSON object");
                }

                JsonObject profileJson = profileEntry.getValue().getAsJsonObject();
                String replacement = optionalString(profileJson, "replacement");
                String model = optionalString(profileJson, "model");
                String displayName = optionalString(profileJson, "display_name");
                Boolean modelEnabled = optionalBoolean(profileJson, "model_enabled");
                JsonObject properties = optionalObject(profileJson, "properties", entry.getKey());
                MiningSettings miningSettings = kind == Kind.BLOCK
                        ? parseMiningSettings(properties, entry.getKey(), profileEntry.getKey())
                        : null;
                if (kind != Kind.BLOCK && properties.has("mining")) {
                    throw new IllegalArgumentException("'properties.mining' is only valid for blocks: " + entry.getKey());
                }

                validateIdentifier(replacement, "replacement", entry.getKey());
                validateIdentifier(model, "model", entry.getKey());
                if (replacement != null && profile != VisualProfile.NATIVE
                        && !"minecraft".equals(Identifier.parse(replacement).getNamespace())) {
                    throw new IllegalArgumentException("Profile '" + profileEntry.getKey()
                            + "' must use a minecraft: replacement for " + entry.getKey()
                            + "; only the reserved native profile may target modded registry entries");
                }
                if (displayName != null && (displayName.isBlank() || displayName.length() > 256)) {
                    throw new IllegalArgumentException("display_name for " + entry.getKey()
                            + " must contain between 1 and 256 characters");
                }

                profiles.put(profile, new ProfileRule(replacement, model, displayName, modelEnabled,
                        properties, miningSettings));
            }

            rules.put(entry.getKey(), new ResourceRule(Map.copyOf(profiles)));
        }

        return Map.copyOf(rules);
    }

    private static JsonObject optionalObject(JsonObject object, String key, String resourceId) {
        JsonElement element = object.get(key);
        if (element == null || element.isJsonNull()) {
            return new JsonObject();
        }
        if (!element.isJsonObject()) {
            throw new IllegalArgumentException("'" + key + "' for " + resourceId + " must be an object");
        }
        return element.getAsJsonObject().deepCopy();
    }

    private static MiningSettings parseMiningSettings(JsonObject properties, String resourceId, String profileName) {
        MiningMode fallbackMode = profileName.equals("native") ? MiningMode.AUTO : MiningMode.CLIENT;
        MiningSettings fallback = new MiningSettings(fallbackMode, 0.000001f);
        JsonElement miningElement = properties.get("mining");
        if (miningElement == null || miningElement.isJsonNull()) {
            return fallback;
        }
        if (!miningElement.isJsonObject()) {
            throw new IllegalArgumentException("'properties.mining' for " + resourceId + " must be an object");
        }

        JsonObject mining = miningElement.getAsJsonObject();
        String modeName = optionalString(mining, "mode");
        MiningMode mode = modeName == null ? fallbackMode : switch (modeName) {
            case "auto" -> MiningMode.AUTO;
            case "server" -> MiningMode.SERVER;
            case "client" -> MiningMode.CLIENT;
            default -> throw new IllegalArgumentException("Unknown mining mode '" + modeName
                    + "' for " + resourceId + " (" + profileName + "); use auto, server or client");
        };

        float tolerance = 0.000001f;
        JsonElement toleranceElement = mining.get("progress_tolerance");
        if (toleranceElement != null && !toleranceElement.isJsonNull()) {
            if (!toleranceElement.isJsonPrimitive() || !toleranceElement.getAsJsonPrimitive().isNumber()) {
                throw new IllegalArgumentException("'progress_tolerance' for " + resourceId + " must be numeric");
            }
            tolerance = toleranceElement.getAsFloat();
            if (!Float.isFinite(tolerance) || tolerance < 0.0f || tolerance > 0.01f) {
                throw new IllegalArgumentException("'progress_tolerance' for " + resourceId
                        + " must be between 0 and 0.01");
            }
        }
        return new MiningSettings(mode, tolerance);
    }

    private static VisualProfile parseProfile(String name) {
        return switch (name) {
            case "vanilla" -> VisualProfile.VANILLA;
            case "polymer_pack" -> VisualProfile.POLYMER_PACK;
            case "native" -> VisualProfile.NATIVE;
            default -> throw new IllegalArgumentException("Unknown visual profile '" + name
                    + "'; use vanilla, polymer_pack or native");
        };
    }

    private static void validateIdentifier(String value, String field, String resourceId) {
        if (value != null && Identifier.tryParse(value) == null) {
            throw new IllegalArgumentException("Invalid " + field + " identifier '" + value
                    + "' in rule " + resourceId);
        }
    }

    private static String optionalString(JsonObject object, String key) {
        JsonElement element = object.get(key);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("'" + key + "' must be a string");
        }
        return element.getAsString();
    }

    private static Boolean optionalBoolean(JsonObject object, String key) {
        JsonElement element = object.get(key);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isBoolean()) {
            throw new IllegalArgumentException("'" + key + "' must be a boolean");
        }
        return element.getAsBoolean();
    }

    public enum ResourceKind {
        ITEM,
        BLOCK,
        ENTITY,
        PARTICLE
    }

    private static MiningSettings defaultMiningSettings(VisualProfile profile) {
        return new MiningSettings(
                profile == VisualProfile.NATIVE ? MiningMode.AUTO : MiningMode.CLIENT,
                0.000001f
        );
    }

    public enum MiningMode {
        AUTO,
        SERVER,
        CLIENT
    }

    public record MiningSettings(MiningMode mode, float progressTolerance) {
    }

    private enum Kind {
        ITEM,
        BLOCK,
        ENTITY,
        PARTICLE
    }

    private enum Field {
        REPLACEMENT,
        MODEL,
        DISPLAY_NAME
    }

    private record ProfileRule(String replacement, String model, String displayName, Boolean modelEnabled,
                               JsonObject properties, MiningSettings miningSettings) {
    }

    private record ResourceRule(Map<VisualProfile, ProfileRule> profiles) {
    }

    private record Snapshot(Map<String, ResourceRule> items,
                            Map<String, ResourceRule> blocks,
                            Map<String, ResourceRule> entities,
                            Map<String, ResourceRule> particles) {
        private static Snapshot empty() {
            return new Snapshot(Map.of(), Map.of(), Map.of(), Map.of());
        }
    }
}
