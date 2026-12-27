# Farmer's Delight Polymer Patch

A Polymer compatibility layer for Farmer's Delight: Refabricated, with an optional client companion.

## Separate artifacts

The project now builds two independent Fabric mods:

| Artifact | Install on | Polymer dependency |
|---|---|---|
| `farmers-delight-polymer-patch` | Dedicated server | Required |
| `farmers-delight-patch-client` | Modded client | Not required |

The client companion uses Fabric's standard custom-payload API to announce its Farmer's Delight version and independent fingerprints for Farmer's Delight block/item IDs and vanilla data-component IDs. It does not import Polymer classes or bundle Polymer libraries. A vanilla client does not need to install it.

The server module owns the Polymer conversion logic, resource-pack generation, visual profiles, configuration and commands. Its mixins are restricted to the server environment.

## Build

Run both artifacts:

```powershell
.\gradlew.bat clean build
```

Build only one side:

```powershell
.\gradlew.bat :server:build
.\gradlew.bat :client:build
```

The client build includes a dependency verification task that fails if Polymer becomes part of its compile/runtime graph.

## Installation

- Dedicated server: install the server artifact, Farmer's Delight: Refabricated, Fabric API and Polymer.
- Modded client: install the client companion, Farmer's Delight: Refabricated and Fabric API. Polymer is not needed.
- Vanilla client: no patch mod is required.

The client companion is optional. When the mod versions match, the server enables original Farmer's Delight block states only when the block registry IDs match, and original item stacks only when both item and data-component registry IDs match. Any incompatible category keeps the vanilla-safe local-assets proxy path; raw registry IDs are never sent on an unverified layout.
