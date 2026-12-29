package eu.pb4.farmersdelightpatch.impl.compat;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Fingerprints the Farmer's Delight entries whose numeric IDs are sent to
 * clients. Every registry is checked independently so one mismatch does not
 * unnecessarily disable native rendering in another registry.
 */
public final class RegistryLayoutFingerprint {
    private RegistryLayoutFingerprint() {
    }

    public static String calculateBlocks() {
        return calculate(BuiltInRegistries.BLOCK, "farmersdelight");
    }

    public static String calculateItems() {
        return calculate(BuiltInRegistries.ITEM, "farmersdelight");
    }

    public static String calculateDataComponents() {
        // Include vanilla components and Farmer's Delight's custom components.
        // The raw IDs are included below, so insertions from other mods that shift
        // either namespace's indices also invalidate the native item passthrough.
        return calculate(BuiltInRegistries.DATA_COMPONENT_TYPE, "minecraft", "farmersdelight");
    }

    public static String calculateBlockEntityTypes() {
        return calculate(BuiltInRegistries.BLOCK_ENTITY_TYPE, "farmersdelight");
    }

    public static String calculateEntityTypes() {
        return calculate(BuiltInRegistries.ENTITY_TYPE, "farmersdelight");
    }

    public static String calculateParticles() {
        return calculate(BuiltInRegistries.PARTICLE_TYPE, "farmersdelight");
    }

    private static <T> String calculate(Registry<T> registry, String... namespaces) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            append(digest, registry.key().identifier().toString());

            int entryCount = 0;
            for (T entry : registry) {
                Identifier identifier = registry.getKey(entry);
                if (matchesNamespace(identifier, namespaces)) {
                    entryCount++;
                }
            }
            append(digest, Integer.toString(entryCount));

            for (T entry : registry) {
                Identifier identifier = registry.getKey(entry);
                if (!matchesNamespace(identifier, namespaces)) {
                    continue;
                }
                append(digest, identifier.toString());
                append(digest, Integer.toString(registry.getId(entry)));
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is required by the Java runtime", exception);
        }
    }

    private static boolean matchesNamespace(Identifier identifier, String[] namespaces) {
        if (identifier == null) {
            return false;
        }
        for (String namespace : namespaces) {
            if (identifier.getNamespace().equals(namespace)) {
                return true;
            }
        }
        return false;
    }

    private static void append(MessageDigest digest, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        digest.update(ByteBuffer.allocate(Integer.BYTES).putInt(bytes.length).array());
        digest.update(bytes);
    }
}
