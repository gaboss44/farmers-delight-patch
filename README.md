# Farmer's Delight Refabricated — Enhanced distribution

This project produces one replacement JAR for Farmer's Delight Refabricated, plus an optional client companion. The replacement keeps the original public Farmer's Delight API and mod ID; the Polymer integration is a nested, server-only Fabric mod rather than a separate patch JAR.

## Modules and artifacts

| Module / artifact | Role | Runtime |
|---|---|---|
| `:protocol` | Shared configuration/play payloads and registry fingerprints | Internal library module; its classes are embedded in both server and client artifacts |
| `:server` | Polymer compatibility layer, adaptive profiles, fallback representations and server mixins | Nested as `farmers-delight-server-enhanced`; loaded only on servers |
| `:client` | Optional capability reporter and local model bridges | Separate client companion; no Polymer dependency |

The main artifact is `server/build/libs/farmers-delight-enhanced-26.4-3.6.33+refabricated.jar`. It is the mod with ID `farmersdelight` and contains the original FD Refabricated classes, assets, data, original mixins and class tweaker unchanged, together with one nested server-enhancement mod. The server enhancement contains the shared protocol classes.

The nested server enhancement includes FactoryTools, SGUI and MixinSquared. Polymer remains an external server dependency because it is a shared platform used by other mods; the client side does not load or require it. No separate `farmers-delight-polymer-patch.jar` is required.

## API boundary

- The server enhancement builds on FD's existing registrations and public API. It adds its behavior through a separate server-only mod and mixins; it does not modify or replace FD API classes.
- The client project has direct compile-time project dependencies on `:protocol` and `:server`, and compiles against the same original FD Refabricated API coordinate. It does not import server implementation or Polymer classes. A verification task enforces this boundary.
- The protocol module owns the shared payload definitions and fingerprints. Its classes are embedded into the server enhancement and client companion, so no separate protocol mod must be installed. Its versioned payload schema is independent of the companion artifact version.
- The client companion packages the `:protocol` classes but not the `:server` implementation. The local model-bridge generator reads the exact merged distribution JAR.

## Adaptive client compatibility

Visual delivery is resolved and frozen during CONFIGURATION:

- A client with matching FD version and registry layouts receives native FD content.
- Other clients receive fixed vanilla analogues. Food stacks keep their food and consumable components; placeable items use analogous vanilla block items. A marker is added to `minecraft:custom_data` so analogue stacks do not merge with genuine vanilla stacks.
- When Polymer confirms the resource pack is loaded, those same vanilla item and block carriers use FD models. Static block geometry uses real vanilla `BlockState` carriers and generated blockstate variants wherever a safe state exists.
- Pack-client mining remains client-predicted when the baked carrier matches destroy hardness, correct-tool requirements and vanilla mineable tags. Only mismatches use FactoryTools' server-authoritative crack stage.
- The cooking pot opens a vanilla 9-slot chest-style screen for non-native viewers, backed by its real server inventory and result-slot logic. Cabinets use a vanilla 27-slot chest menu. Native clients keep the original mod menu.
- Entity and particle registry compatibility is checked independently. Non-native entities use a vanilla projectile analogue; mod particles use vanilla particle analogues or item-model sprites from the pack.

The only editable server configuration is `config/farmers-delight-patch-translations.json`. It controls translation-key overrides, not item, block, entity or particle representations.

## Build

Run all modules and create the distributable artifacts:

```powershell
.\gradlew.bat clean build
```

The main replacement distribution can be built directly with:

```powershell
.\gradlew.bat :server:mergedJar
```

Build the optional companion with:

```powershell
.\gradlew.bat :client:build
```

The server module's regular `:server:remapJar` output is an internal nested mod and must not be installed separately. Install the `:server:mergedJar` output instead.

## Installation

- Dedicated server: install the enhanced distribution JAR (it replaces the original FD jar), Fabric API and Polymer with its required modules. Do not install the original FD jar or an old standalone Polymer Patch jar alongside it.
- Modded client: install Farmer's Delight Refabricated (the original client JAR or the enhanced distribution JAR), Fabric API and the optional client companion. The companion embeds the protocol classes; Polymer is not required on clients.
- Vanilla client: no FD or companion mod is required.

The companion's registry handshake is category-specific. Original block states require matching block IDs; blocks with block entities additionally require matching block-entity types, item and data-component IDs. Original item stacks, entities and particles each require their own compatible registries. An incompatible category stays on its safe analogue path; unverified registry IDs are never sent.

## Baked block carriers and mining

All registered FD blocks are inspected through FactoryTools' baked BlockStateModelManager. For source states with a resolvable model, the server enhancement reserves a vanilla carrier through Polymer's public PolymerBlockResourceUtils API and stores the state mapping. It uses the shared allocator rather than creating a separate BlockResourceCreator.

Carrier candidates are ranked by destroy hardness inside the existing shape-compatible pool family. Full opaque carriers are never used for partial source blocks. The startup comparison also checks correct-tool requirements and vanilla mineable tags; only mismatches need server-authoritative crack progress. See [the carrier audit](docs/architecture/baked-block-carriers.md) for the block-family inventory and exceptions.

## Resource-pack handling

The Polymer main pack is optional. A client that successfully loads it receives the same vanilla carriers with custom models; a client that declines or fails to load it receives the fixed vanilla analogues without custom models. The pack response is tracked during the login configuration phase, before a `ServerPlayer` exists, and carried into play.
