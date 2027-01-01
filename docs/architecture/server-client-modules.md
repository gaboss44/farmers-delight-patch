# Protocol, server and client module boundary

The Gradle build has three Loom modules:

- `:protocol` owns the shared configuration/play payloads and registry fingerprints. It builds a small Fabric mod that is nested once in the enhanced FD distribution and is available to both logical sides.
- `:server` builds the Polymer integration as the server-only nested mod `farmers-delight-server-enhanced`. It compiles against the original FD API and the protocol module. FactoryTools, SGUI and MixinSquared are nested inside this server-only mod.
- `:client` builds the optional `farmers-delight-patch-client` companion. It has direct compile-time project dependencies on `:protocol` and `:server`, but the source boundary permits only protocol types, Fabric/Minecraft APIs and the original FD API. Polymer and server implementation imports are rejected by the verification tasks.

## Single distributable JAR

The `:server:mergedJar` task takes the upstream Refabricated JAR and preserves its original classes, resources, data, mixin configuration, class tweaker and public API. It adds two nested mods to the original `farmersdelight` metadata:

- `farmers-delight-protocol`, with environment `*`, used by the optional companion on clients and by the server.
- `farmers-delight-server-enhanced`, with environment `server`, containing the Polymer integration and its server-only dependencies.

The outer artifact remains the mod with ID `farmersdelight`, so it replaces the upstream FD JAR instead of being installed beside it. The Polymer dependency belongs only to the nested server mod; clients can load the same distribution without Polymer. The regular `:server:remapJar` is only an internal nested artifact and is not the distributable JAR.

The server enhancement is additive: it uses FD's existing public API, registrations and classes, and layers behavior through its own initializer and server mixins. It does not modify the original FD API or bundle a second copy of FD inside the nested server mod.

## Client compile boundary

The client project depends directly on the protocol and server Gradle projects. The server project exposes the original FD dependency as API; server implementation dependencies remain internal. The companion does not package either project because the enhanced FD distribution already provides both runtime mods. It also generates its local item-model bridge assets from the exact merged distribution artifact.

The `:client:verifyClientApiBoundary` task rejects imports from the server implementation package and Polymer. The `:client:verifyNoPolymerDependency` task rejects Polymer from compile/runtime configurations.

## Capability protocol

The server and companion register the same configuration payload identifiers from `:protocol`. The report contains the protocol schema version, Farmer's Delight version and independent fingerprints for blocks, block entities, items, data components, entities and particles. It no longer compares the companion's release version with the server mod version: schema compatibility is governed by the protocol version.

The client responds during CONFIGURATION. The server validates the payload and freezes the selected profile after the configuration tasks, including Polymer AutoHost's resource-pack task, reach a terminal state. The resolved session is carried into PLAY; no profile renegotiation occurs during PLAY.

A client with matching FD version and registry fingerprints receives native FD content. A non-native client with the pack loaded receives the `POLYMER_PACK` profile; otherwise it receives `VANILLA`. Registry categories are checked independently for packet passthrough, while the full native profile requires all relevant registries to match.

## Why the client does not need Polymer

Polymer handles server-side representation and resource-pack machinery. The companion only reports client capability information over Fabric's standard networking API and bundles generated item-model bridge JSON for FD block models. The client module compiles against the server project only to obtain the original FD API surface; it does not import server implementation classes or Polymer.
