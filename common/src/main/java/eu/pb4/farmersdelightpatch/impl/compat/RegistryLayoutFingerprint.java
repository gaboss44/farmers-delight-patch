package eu.pb4.farmersdelightpatch.impl.compat;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Fingerprints registry numeric IDs that are required for safe native item and
 * block packets. A single global registry hash is too strict: unrelated
 * server-only registries must not disable native Farmer's Delight rendering.
 *
 * Each fingerprint still includes the complete selected registry, including
 * its size, entry identifiers, and numeric IDs. A mismatch therefore keeps
 * that category on the vanilla-safe Polymer representation.
 */
public final class RegistryLayoutFingerprint {
    private RegistryLayoutFingerprint() {
    }

    public static String calculateBlocks() {
        return calculate(BuiltInRegistries.BLOCK);
    }

    public static String calculateItems() {
        return calculate(BuiltInRegistries.ITEM);
    }

    public static String calculateDataComponents() {
        return calculate(BuiltInRegistries.DATA_COMPONENT_TYPE);
    }

    private static <T> String calculate(Registry<T> registry) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            append(digest, registry.key().identifier().toString());
            append(digest, Integer.toString(registry.size()));

            for (T entry : registry) {
                var identifier = registry.getKey(entry);
                append(digest, identifier == null ? "<unregistered>" : identifier.toString());
                append(digest, Integer.toString(registry.getId(entry)));
            }

            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is required by the Java runtime", exception);
        }
    }

    private static void append(MessageDigest digest, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        digest.update(ByteBuffer.allocate(Integer.BYTES).putInt(bytes.length).array());
        digest.update(bytes);
    }
}
