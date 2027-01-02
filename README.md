# Farmer's Delight Polymer Patch

Three-module Fabric project for configuration-stage client capability negotiation and resource-level native compatibility selection.

## Modules

- **protocol** — shared Fabric networking payload types and codecs for the CONFIGURATION phase.
- **client** — optional companion installed alongside Farmer's Delight: Refabricated. It responds to the server's capability query with the installed FD Refabricated version.
- **server** — the Polymer patch, resource compatibility catalogue, connection profile negotiation and all original server-side resources/configuration.

The `protocol` project is embedded as a nested Fabric mod in both the client and server distributions. A separate protocol installation is not required.

## Capability negotiation

The server checks the configuration-phase payload declarations before sending its capability query. The query itself has no body. A client that has the companion responds with exactly one value: the installed Farmer's Delight: Refabricated version string. No registry hashes or resource lists are sent over the network.

A client with FD Refabricated but without the companion remains **unknown** to the server. The server never assumes that installing FD alone proves that native resource representations are available.

The negotiation is completed before the client enters `PLAY` and the result is stored per connection:

- **NATIVE** — the companion returned a valid FD Refabricated version. Native representation is then checked individually for each FD resource against its minimum version.
- **PACK** — no valid companion response was received, but a server resource pack reported `SUCCESSFULLY_LOADED` during configuration.
- **VANILLA** — no valid companion response and no successfully loaded server resource pack.

A capability query has a 10-second timeout. Missing, malformed or unsupported version responses fall back to PACK or VANILLA rather than blocking the connection indefinitely.

## Resource compatibility catalogue

The server dynamically enumerates FD Refabricated registry entries and groups them in deterministic order:

1. block
2. entity
3. item
4. particle
5. sound

Each category is then grouped by namespace and resource identifier. Each entry stores its minimum required FD version as a sortable numeric value. The reported version is parsed into Minecraft and FD version components, then packed into a base-1000 long so normal tuple ordering can be used for comparisons.

The current 26.4 catalogue baseline is `26.4-3.6.30`. The 3.6.31 and 3.6.32 changelogs list fixes and translation updates, not new registered FD resources. The catalogue builder exposes per-resource minimum-version overrides for future resources or changes that require a newer native client.

The per-resource selector returns NATIVE only when the client version satisfies that resource's minimum. Every incompatible or unknown resource uses the already-resolved PACK or VANILLA fallback.

## Scope of this stage

Implemented:

- shared CONFIGURATION payload registration and codecs;
- client companion initialization and FD version response;
- server-side capability query and timeout;
- per-resource compatibility catalogue and numeric version comparison;
- final profile selection before CONFIGURATION transitions into PLAY;
- configuration-stage detection of successfully loaded server resource packs.

Not implemented yet:

- adaptive Polymer block/item/entity/particle/sound representations;
- content delivery or switching between the selected representations;
- runtime profile reconfiguration during PLAY.

## Build

Use Java 25 and Gradle 9.8:

```sh
./gradlew build
```

Artifacts are generated under each module's `build/libs/` directory. The server artifact retains the original mod id `farmers-delight-polymer-patch`.

Farmer's Delight: Refabricated remains an external dependency. Polymer and the existing server-side integrations remain scoped to the `server` module.

## Adaptive typed content rules

The server module exposes direct, strongly typed static fields for Farmer's Delight blocks, items, entities, particles, and sounds. Each entry extends a common ResourceRule type, while the resource-specific rule types own their rendering and sending decisions. AdaptiveContentRegistry is only an identifier index for generic bridges that do not have a direct typed field.

BlockRule selects the original state for compatible native clients, the existing Polymer proxy for other clients, and gates FactoryTools virtual model elements so only clients that loaded the resource pack see those models. ItemRule sends the real ItemStack to native clients, the Polymer item and its custom model to pack clients, and a vanilla placeholder item when no pack is loaded. Entity, particle, and sound rules select their Polymer replacements per recipient.

CookingPotBlockRule is an example of a resource-specific rule: it exposes a menu view decision. Native clients use the original Farmer's Delight menu, pack clients use the custom SGUI with resource-pack textures, and no-pack clients use a text-and-vanilla-item GUI.

The companion and shared protocol modules declare Fabric entrypoints. The server initializes configuration negotiation before profile resolution, then builds the typed rule index after Farmer's Delight has registered its Polymer fallback overlays. Polymer's existing PacketContext callbacks are used as generic per-recipient sending bridges rather than adding one mixin for each packet family.
