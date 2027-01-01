# Protocol, server and client module boundary

The Gradle build has three Loom modules:

- `:protocol` is an internal shared-code module. It owns the configuration/play payloads and registry fingerprints; it is not a separately installed Fabric mod.
- `:server` builds the Polymer integration as the server-only nested mod `farmers-delight-server-enhanced`. It compiles against the original FD API and `:protocol`. FactoryTools, SGUI, MixinSquared and the protocol classes are packaged inside this server-only mod.
- `:client` builds the optional `farmers-delight-patch-client` companion. It has direct compile-time project dependencies on `:protocol` and `:server`, and compiles against the original FD Refabricated API. Its source boundary rejects server implementation and Polymer imports.

## Single distributable server JAR

The `:server:mergedJar` task takes the upstream Refabricated JAR and preserves its original classes, resources, data, mixin configuration, class tweaker and public API. It adds one nested mod to the original `farmersdelight` metadata:

- `farmers-delight-server-enhanced`, with environment `server`, containing the Polymer integration, shared protocol classes and server-only libraries.

The outer artifact remains the mod with ID `farmersdelight`, so it replaces the upstream FD JAR instead of being installed beside it. The Polymer dependency belongs only to the nested server mod; clients can load the same outer distribution without Polymer. The regular `:server:remapJar` is only an internal nested artifact and is not the distributable JAR.

The server enhancement is additive: it uses FD's existing public API, registrations and classes, and layers behavior through its own initializer and server mixins. It does not modify the original FD API or bundle a second copy of FD inside the nested server mod.

## Client compile and runtime boundary

The client project depends directly on the protocol and server Gradle projects. Its FD API comes from the same upstream Refabricated artifact/version used by the server project. The client JAR embeds the protocol classes, but does not package the server implementation. It never imports server implementation classes or Polymer.

The `:client:verifyClientApiBoundary` task rejects imports from the server implementation package and Polymer. The `:client:verifyNoPolymerDependency` task rejects Polymer from compile/runtime configurations.

## Capability protocol

The server enhancement and companion compile the same payload definitions from `:protocol`. The protocol classes are copied into both runtime artifacts: the server-only nested enhancement and the client companion. There is no separate `farmers-delight-protocol` mod ID to install.

The report contains the protocol schema version, Farmer's Delight version and independent fingerprints for blocks, block entities, items, data components, entities and particles. It no longer compares the companion's release version with the server mod version: schema compatibility is governed by the protocol version.

The client responds during CONFIGURATION. The server validates the payload and freezes the selected profile after the configuration tasks, including Polymer AutoHost's resource-pack task, reach a terminal state. The resolved session is carried into PLAY; no profile renegotiation occurs during PLAY.

A client with matching FD version and registry fingerprints receives native FD content. A non-native client with the pack loaded receives the `POLYMER_PACK` profile; otherwise it receives `VANILLA`. Registry categories are checked independently for packet passthrough, while the full native profile requires all relevant registries to match.

## Why the client does not need Polymer

Polymer handles server-side representation and resource-pack machinery. The companion only reports client capability information over Fabric's standard networking API and bundles generated item-model bridge JSON for FD block models. It compiles against the original FD API and shared protocol classes; it does not import server implementation classes or Polymer.
