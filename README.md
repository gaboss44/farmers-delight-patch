# Farmer's Delight Polymer Patch

A Polymer compatibility layer for Farmer's Delight: Refabricated, with an optional client companion.

## Separate artifacts

The project builds two independent Fabric mods:

| Artifact | Install on | Polymer dependency |
|---|---|---|
| `farmers-delight-polymer-patch` | Dedicated server | Required |
| `farmers-delight-patch-client` | Modded client | Not required |

The client companion announces its Farmer's Delight and patch versions and independently fingerprints the block, block-entity, item, data-component, entity and particle registries. It does not import Polymer classes or bundle Polymer libraries. A vanilla client does not need to install it.

## Fixed compatibility behavior

Visual delivery is no longer configurable per resource or profile:

- A client with matching native registries receives the original Farmer's Delight content for those resource categories, whether or not it accepted the server pack.
- Other clients receive fixed vanilla analogues. Food stacks keep their food and consumable components; placeable items use analogous vanilla block items. A marker is added to `minecraft:custom_data` so analogue stacks do not merge with genuine vanilla stacks.
- When the Polymer pack is loaded, those same vanilla item and block carriers use Farmer's Delight models. Static block geometry uses real vanilla `BlockState` carriers and generated blockstate variants wherever a safe state exists. Straw Bed uses a reserved vanilla bed state with the Farmer's Delight block model directly in its blockstate variant. Cake-style meals retain a vanilla cake state for outline, collision and destroy speed, with a per-block visual display because changing the generic cake model would also change ordinary cakes. No global red-bed, cake or candle-cake model variants are replaced.
- Mining is client-predicted for non-native viewers. The server validates the break and corrects state when necessary. Break particles use the same mapped block state.
- The cooking pot opens a vanilla 9-slot chest-style screen for non-native viewers, backed by its real server inventory and result-slot logic. Cabinets already use a vanilla 27-slot chest menu. Native clients keep the original mod menu.
- FactoryTools display elements are used for placed feasts/pies and for the LOCAL_ASSETS Straw Bed profile. They are per-block visual overlays, not fake BlockEntities. In the Polymer-pack profile, Straw Bed uses a real reserved bed blockstate model, so the vanilla bed outline and crack-stage renderer apply directly to the Farmer's Delight model.
- Entity and particle registry compatibility is checked independently. Non-native entities use a vanilla projectile analogue; the pack can render the original item model on the projectile. Mod particles use vanilla particle analogues or item-model sprites from the pack.

The only editable server configuration is `config/farmers-delight-patch-translations.json`. Its translation-key rules can provide locale values and choose the transports that receive those translations; they do not change item, block, entity or particle representations.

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

The companion's registry handshake is category-specific. Original block states require matching block IDs; blocks with block entities additionally require matching block-entity types, item and data-component IDs. Original item stacks, entities and particles each require their own compatible registries. An incompatible category stays on its safe analogue path; unverified registry IDs are never sent.

## Resource-pack handling

The Polymer main pack is optional. A client that successfully loads it receives the same vanilla carriers with custom models; a client that declines or fails to load it receives the fixed vanilla analogues without custom models. The pack response is tracked during the login configuration phase, before a `ServerPlayer` exists, and carried into play.
