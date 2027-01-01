package eu.pb4.farmersdelightpatch.client.compat;

import java.util.Map;

/** Thread-safe snapshot of server-supplied translations for the current connection. */
public final class ClientTranslationStore {
    private static volatile Map<String, String> translations = Map.of();

    private ClientTranslationStore() {
    }

    public static void replace(Map<String, String> values) {
        translations = Map.copyOf(values);
    }

    public static String get(String key) {
        return translations.get(key);
    }

    public static boolean contains(String key) {
        return translations.containsKey(key);
    }

    public static void clear() {
        translations = Map.of();
    }
}
