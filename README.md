# Farmer's Delight Polymer Patch

This repository is organized as a three-module Fabric project for adaptive client profiles.

## Modules

- **protocol** — shared networking types and wire-format definitions. It compiles against Fabric API and Farmer's Delight: Refabricated.
- **client** — optional client companion installed alongside Farmer's Delight: Refabricated. It will use the shared protocol during the configuration phase.
- **server** — the server-side Polymer patch. The existing patch implementation, mixins, resources and server dependencies live here.

The `protocol` project is embedded as a nested Fabric mod in both the client and server distributions. A separate protocol installation is therefore not required.

## Development

The project keeps one version set for all modules. Build all modules from the repository root:

```sh
./gradlew build
```

Artifacts are generated in each module's `build/libs/` directory. The `server` artifact retains the original mod id, `farmers-delight-polymer-patch`.

Farmer's Delight: Refabricated remains an external dependency. Polymer and the existing server-side integrations remain scoped to the `server` module.

This commit establishes project structure and build configuration only. Networking, client initialization, profile negotiation and adaptive content delivery are intentionally not implemented yet.
