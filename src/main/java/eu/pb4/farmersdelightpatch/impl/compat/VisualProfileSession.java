package eu.pb4.farmersdelightpatch.impl.compat;

/** Immutable, connection-local result of CONFIGURATION profile negotiation. */
public record VisualProfileSession(
        ClientVisualProfileProvider.ClientCapabilityReport capabilities,
        ClientVisualProfileProvider.VisualProfile profile,
        boolean polymerPackLoaded
) {
}
