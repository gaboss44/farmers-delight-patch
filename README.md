# Farmer's Delight Polymer Patch

This repository is organized as a three-module Fabric project for adaptive client profiles.

## Modules

- **protocol** — shared configuration-stage networking payloads and wire formats. It depends on Fabric API and Farmer's Delight: Refabricated.
- **client** — optional client companion installed alongside Farmer's Delight: Refabricated. It responds to the server's capability query with the installed Farmer's Delight version.
- **server** — the server-side Polymer patch. It owns the compatibility catalogue, profile negotiation and all server-side resources/configuration.

The `protocol` project is embedded as a nested Fabric mod in both the client and server distributions. A separate protocol installation is therefore not required.

## Configuration-stage capability negotiation

The server advertises a capability query only when the client declares support for that payload. A client with the companion replies with the Farmer's Delight: Refabricated version string; no registry hashes or resource lists are transmitted.

A client without the companion is deliberately treated as unknown, even when Farmer's Delight itself may be installed. The server falls back to:

- `PACK` when a server resource pack was successfully loaded;
- `VANILLA` otherwise.

A valid companion response selects the `NATIVE` profile. The server builds an ordered catalogue of Farmer's Delight resources grouped by block, entity, item, particle and sound, then by namespace and identifier. Each resource has a numeric minimum version. The bootstrap default is the installed server mod version, which is conservative; individual minima can be lowered through the catalogue builder when historical introduction versions are verified.

The server finalizes and stores the resolution while handling the configuration-finished packet, before the connection enters `PLAY`. Resource-specific resolution returns `NATIVE` only when the reported version meets that resource's minimum; otherwise it returns the already-selected `PACK` or `VANILLA` fallback.

## Development

The project keeps one version set for all modules. Build all modules from the repository root:

```sh
./gradlew build
```

Artifacts are generated in each module's `build/libs/` directory. The `server` artifact retains the original mod id, `farmers-delight-polymer-patch`.

Farmer's Delight: Refabricated remains an external dependency. Polymer and the existing server-side integrations remain scoped to the `server` module.

This stage implements the shared protocol, configuration negotiation, version validation and profile resolution only. Adaptive Polymer representations and resource delivery are intentionally not implemented yet.
