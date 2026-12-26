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
 * Produces a stable fingerprint of built-in registry layouts.
 *
 * The fingerprint includes registry identifiers, registry sizes, and entry
 * identifiers in raw registry iteration order. It is intentionally strict:
 * additional or differently ordered modded entries invalidate the candidate
 * rather than risking a mismatched numeric registry ID on the client.
 */
public final class RegistryLayoutFingerprint {
    private RegistryLayoutFingerprint() {
    }

    public static String calculate() {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");

            for (Registry<?> registry : BuiltInRegistries.REGISTRY) {
                appendRegistry(digest, registry);
            }

            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is required by the Java runtime", exception);
        }
    }

    private static <T> void appendRegistry(MessageDigest digest, Registry<T> registry) {
        append(digest, registry.key().identifier().toString());
        append(digest, Integer.toString(registry.size()));

        for (T entry : registry) {
            Identifier identifier = registry.getKey(entry);
            append(digest, identifier == null ? "<unregistered>" : identifier.toString());
        }
    }

    private static void append(MessageDigest digest, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        digest.update(ByteBuffer.allocate(Integer.BYTES).putInt(bytes.length).array());
        digest.update(bytes);
    }
}
