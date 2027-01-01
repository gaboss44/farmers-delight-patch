# Adaptive client compatibility

## Goal

Serve vanilla, resource-pack, and Fabric clients in one Farmer's Delight: Refabricated world without sending registry IDs, components, models, or entity types that a client cannot decode.

The gameplay implementation remains server-authoritative. A connection receives one immutable visual profile before entering PLAY; that profile only controls the representation sent to that player.

## Supported profiles

| Profile | Evidence at the end of CONFIGURATION | Representation |
| --- | --- | --- |
| `NATIVE` | Exact Farmer's Delight and companion versions, and all six registry fingerprints match (blocks, block entities, items, data components, entities, particles) | Original Farmer's Delight types and native client renderers |
| `POLYMER_PACK` | Polymer confirms that its main resource pack loaded successfully; takes precedence over a partial companion report | Vanilla-safe carriers with server-pack Farmer's Delight models and particle sprites |
| `LOCAL_ASSETS` | Exact Farmer's Delight and companion versions, no successfully loaded server pack, but one or more registry fingerprints do not match | Vanilla-safe carriers with the companion's locally installed Farmer's Delight item/block/particle assets and visual bridges |
| `VANILLA` | No exact companion version match and no successfully loaded server pack | Vanilla-safe carriers without Farmer's Delight model references |

The resolver checks the complete native profile first, then the successfully loaded Polymer pack, then the exact-version local-assets profile, and finally VANILLA. A client with a partial registry match never receives the full NATIVE profile. Packet adapters can still use category-specific passthrough only when the registries required by that particular packet match.

## Compatibility principles

- Unknown capability state fails closed to the vanilla-safe representation.
- The optional client companion is Polymer-free and reports only the protocol version, exact mod versions, and six registry-layout fingerprints.
- Resource-pack acceptance or download is not treated as successful application. The resolver uses Polymer's loaded/success state after its configuration tasks complete.
- Item identity, food/consume components, use remainders, block placement, and server-side behavior remain authoritative.
- Vanilla clients never receive Farmer's Delight registry IDs or custom item-model components.
- A proxy stack receives an FD identity marker in `minecraft:custom_data`, preventing client-side merging with genuine vanilla stacks that happen to use the same carrier.
- Static baked blocks use Polymer's shared reserved vanilla-state model carriers when every modeled state in a block has coverage. Partial allocation falls back for the whole block instead of mixing baked states with virtual displays.

## Protocol and profile lifecycle

1. The client companion registers two configuration payloads and computes its capability report once after client initialization. It does not depend on Polymer.
2. During CONFIGURATION, the server schedules an optional capability task only when the client supports both payload directions. A vanilla client does not wait for a companion response.
3. Polymer AutoHost and the other configuration tasks complete. The server reads the final Polymer main-pack status in `ServerConfigurationPacketListenerImpl.handleConfigurationFinished`, resolves the profile, and stores the immutable result in Polymer's connection metadata.
4. When the connection transitions to PLAY, the resolved session is copied to the play listener. Item/block/entity/particle adapters read that session; they do not query capability payloads or resolve the profile again.
5. A pack status change after PLAY does not renegotiate or change the connection's profile. A reconnect creates a new connection and performs a new CONFIGURATION resolution.

There is no resource-pack-response mixin that recalculates the profile during PLAY, no post-PLAY companion handshake, and no view refresh triggered by profile changes. This is intentional: the visual profile is a login-time connection property.

## Current code boundaries

- `ClientCompatInitializer`: registers the Polymer-free companion protocol and sends its cached report during CONFIGURATION.
- `ClientVisualProfileProvider`: owns the configuration task, connection metadata, immutable profile resolution, and category-specific compatibility predicates.
- `ServerConfigurationProfileMixin`: freezes the profile after configuration tasks have completed and before the connection enters PLAY.
- `PolyBaseItem` / `PolySkilletItem`: translate item stacks to matching vanilla carriers, preserve FOOD/CONSUMABLE/USE_REMAINDER, and add identity markers.
- `VanillaProxyFallbacks`, `VanillaSoundFallbacks`, and `ParticleProxyFallbacks`: explicit carrier tables; unknown FD registry entries fail validation rather than silently receiving unrelated defaults.
- Block adapters and `ClientBlockModelCarrierRegistry`: select baked vanilla blockstate carriers, state-safe property projection, or profile-gated model displays for content that cannot be represented by a baked state alone.

## Cake-food and Straw Bed visual overlays

Some vanilla states are a deliberate physical carrier rather than the final pack
model:

- Farmer's Delight feast and pie blocks are represented by the corresponding
  `minecraft:cake` bite state. Their destroy strength is 0.5F, matching the
  source blocks. A profile-gated per-block `BlockStateModel` display renders the
  original Farmer's Delight blockstate model and its serving/facing variants.
  The server does not create a fake BlockEntity, custom crack-stage entity, or
  manual particle stream. The regular vanilla destruction event is retained;
  its packet state selects a Polymer-reserved state that carries the original
  meal model and particle texture. Ordinary vanilla cakes and candle cakes keep
  their original blockstate models and particle textures.
- Straw Bed uses a Polymer-reserved vanilla bed state as its world carrier for
  pack clients. The reserved state is selected from the normal bed pool with
  matching facing/head-foot properties, so vanilla bed outline, collision,
  interaction and 0.2F destroy strength remain in the blockstate. Its generated
  blockstate variant points directly at the Farmer's Delight Straw Bed model;
  vanilla crack stages therefore render over the real bed model without an
  extra display entity. A local-assets companion without the pack uses a
  per-block model display over an ordinary red-bed state. The normal red-bed
  blockstate file is never rewritten, and ordinary red beds retain their
  vanilla model/particle textures.

For feast/pie blocks, the display is visual only and is shown only to POLYMER_PACK and LOCAL_ASSETS clients: the client calculates
crack stages and destruction from the real vanilla cake state and the current
player/tool state. Vanilla's crack overlay is still associated with that cake
carrier; this implementation does not synthesize a second crack overlay for
the display model. Straw Bed is different: the pack profile receives the
reserved bed state itself with the Straw Bed block model, so native bed crack
stages render on the custom model. Neither path sends artificial mining
progress or particle packets.

## Baked vanilla block carriers

See [baked-block-carriers.md](baked-block-carriers.md) for the adapter-family audit, hardness ranking and culling safeguards. In brief, static baked states are extracted from FactoryTools' BlockStateModelManager and mapped to states reserved through Polymer's public shared resource-pack API.

The registry chooses carriers only within shape-compatible families. It never assigns a partial model to a full opaque carrier, because that would make neighboring faces disappear through normal block face culling. Destroy hardness, correct-tool requirements and four vanilla mining tags are compared once at startup and cached. Pack clients use normal predicted crack stages for matching carriers; only mismatches use FactoryTools' server-authoritative stage.

For eligible simple block items with a complete baked carrier mapping, the client-facing vanilla BlockItem receives vanilla's DataComponents.BLOCK_STATE (BlockItemStateProperties) so its ordinary placement prediction selects the same reserved baked model. States with placement-context properties (orientation, neighbor connections, waterlogging, bed occupancy and similar values) are intentionally excluded; their existing vanilla analogue keeps control of placement and the authoritative server block update supplies the correct model afterward.

The cooking pot remains a special textured-head carrier, Straw Bed uses the bed pool, and feast/pie blocks retain the physical vanilla cake state plus per-block visual display to preserve cake outline, collision and destroy speed. No global vanilla cake, bed or other blockstate files are rewritten.

## Registry synchronization

The server patch marks every Farmer's Delight entry in a static built-in registry as server-only through Polymer's bundled Registry Sync Manipulator (RSM). The mixin runs at `MappedRegistry.register` and is restricted to registries that are the exact instances exposed by `BuiltInRegistries.REGISTRY`; dynamic world/data registries are deliberately excluded.

This closes gaps left by visual overlays: entries such as menu types, recipe serializers/types, triggers, loot serializers, placement modifiers, and other static registry entries are also excluded from Fabric's registry-sync map. Polymer RSM moves marked entries behind ordinary entries before registry freeze, while Fabric's client remapper assigns local-only entries to the tail when they are absent from the server map. A vanilla client therefore receives no unknown `farmersdelight:*` entries during initial registry synchronization.

The NATIVE profile still requires matching Farmer's Delight and companion versions plus all six registry-layout fingerprint checks before raw modded packets can be considered safe. This registry-sync filter does not make dynamic data registries or arbitrary modded payloads safe for vanilla clients.

## Validation status

CI has verified that the server and client artifacts compile with the pinned Java 25 toolchain. That verifies source/API integration only. The mixed-client rendering and gameplay matrix in `docs/testing/adaptive-client-profile-matrix.md` remains a manual integration requirement; successful compilation must not be reported as proof of in-game rendering, mining, or interaction behavior.

## Non-goals for the first iteration

- Supporting multiple Minecraft versions in one build.
- Replacing Farmer's Delight's gameplay logic.
- Sending raw modded registry IDs or modded data components to a client that has not passed the relevant category-specific registry checks.
- Adding a general-purpose client mod-list negotiation framework beyond the capabilities required by this patch.

## Version baseline

- Minecraft: 26.4.1
- Fabric Loader: 0.20.1
- Fabric API: 0.170.0+26.4.1
- Polymer modules: 0.19.1+26.4.1
- Java toolchain: 25
- Upstream baseline: 24661a4572df71f43585e83eb83b095a45ba3385

Keep this document updated as API audits and tests replace assumptions with verified behavior.
