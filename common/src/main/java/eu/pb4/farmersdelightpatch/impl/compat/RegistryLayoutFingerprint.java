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
        return calculate(BuiltInRegistries.DATA_COMPONENT_TYPE, "minecraft");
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

    private static <T> String calculate(Registry<T> registry, String namespace) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            append(digest, registry.key().identifier().toString());

            int entryCount = 0;
            for (T entry : registry) {
                Identifier identifier = registry.getKey(entry);
                if (identifier != null && identifier.getNamespace().equals(namespace)) {
                    entryCount++;
                }
            }
            append(digest, Integer.toString(entryCount));

            for (T entry : registry) {
                Identifier identifier = registry.getKey(entry);
                if (identifier == null || !identifier.getNamespace().equals(namespace)) {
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

    private static void append(MessageDigest digest, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        digest.update(ByteBuffer.allocate(Integer.BYTES).putInt(bytes.length).array());
        digest.update(bytes);
    }
}
