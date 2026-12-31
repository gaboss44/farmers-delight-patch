# Adaptive client compatibility

## Goal

Allow a Fabric server running Farmer's Delight: Refabricated and this Polymer patch to serve players with different client capabilities in the same world:

1. **Native-assets client** — has the exact Farmer's Delight and client-companion versions and reports them through the optional handshake. It renders item and block models from its locally installed Farmer's Delight assets, using vanilla-safe Polymer packet representations.
2. **Polymer-pack client** — has no compatible companion report but successfully loads the server resource pack.
3. **Vanilla fallback client** — has neither a compatible companion report nor a successfully loaded server pack; it receives the configured vanilla representations.

The gameplay implementation remains server-authoritative. Client profiles select only the representation sent to each player.

## Compatibility principles

- Unknown capability state must fail closed to the vanilla-safe representation.
- Never infer that a client has Farmer's Delight merely because it connects successfully.
- Do not treat resource-pack acceptance or download as proof that assets were applied. Prefer the strongest available loaded/success status, and handle later pack removal/failure.
- Do not send modded registry entries, components, translation keys, or model references to clients that cannot decode/render them.
- Preserve item identity and server-side behavior; visual fallback must not silently turn a functional Farmer's Delight item into a different gameplay item.
- Keep the existing default Polymer behavior intact until a profile has been positively established.
- The optional companion client component should be small and report only the capabilities this patch needs, not a full mod list.

## Proposed profile model

A per-player profile is resolved from explicit capability information and resource-pack state:

| Profile | Evidence | Representation |
| --- | --- | --- |
| NATIVE | Versioned companion payload reports exact Farmer's Delight and companion versions | Local Farmer's Delight item models and generated block-model bridges; vanilla carrier items and vanilla-safe block states; visual config ignored |
| POLYMER_PACK | No compatible companion report; Polymer pack status confirms successful load | Existing Polymer overlays and generated server-pack assets, including `polymer_pack` config |
| VANILLA | No compatible companion report and no confirmed usable pack | Configured vanilla-safe replacements |

The active resolver prioritizes an exact companion version match, then a successfully loaded Polymer pack, then the configured vanilla profile. An incompatible or absent companion does not block the pack profile. A declined/failed pack falls back to vanilla unless the exact companion report has already selected NATIVE.

The exact meaning and lifecycle of Polymer's resource-pack status must be verified against the pinned Polymer version before implementation. In particular, ACCEPTED or DOWNLOADED is not equivalent to a successfully applied pack.

## Proposed code boundaries

- ClientVisualProfile: immutable profile/capability value for one player.
- ClientVisualProfileProvider: owns per-player state, updates, timeouts, and cleanup on disconnect.
- ClientCapabilityPayload: versioned optional companion handshake payload.
- VisualResolver: central decision point for item, block, entity, and UI representations.
- Focused fallback providers: item names/models/components, block states and virtual elements, entity types/data, sounds/particles, and UI.

Avoid scattering profile checks through every registration mixin. Keep registration declarations descriptive and route packet-time decisions through a small set of audited adapters wherever the APIs allow it.

## Cake-food and Straw Bed visual overlays

Some vanilla states are a deliberate physical carrier rather than the final pack
model:

- Farmer's Delight feast and pie blocks are represented by the corresponding
  `minecraft:cake` bite state. Their destroy strength is 0.5F, matching the
  source blocks. A pack-only per-block `BlockStateModel` display renders the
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

For feast/pie blocks, the display is visual only: the client calculates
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

For eligible simple block items, the client-facing vanilla BlockItem receives vanilla's DataComponents.BLOCK_STATE (BlockItemStateProperties) so its ordinary placement prediction selects the same reserved baked model. States with placement-context properties (orientation, neighbor connections, waterlogging, bed occupancy and similar values) are intentionally excluded; their existing vanilla analogue keeps control of placement and the authoritative server block update supplies the correct model afterward.

The cooking pot remains a special textured-head carrier, Straw Bed uses the bed pool, and feast/pie blocks retain the physical vanilla cake state plus per-block visual display to preserve cake outline, collision and destroy speed. No global vanilla cake, bed or other blockstate files are rewritten.

## Registry synchronization

The server patch marks every Farmer's Delight entry in a static built-in registry as server-only through Polymer's bundled Registry Sync Manipulator (RSM). The mixin runs at `MappedRegistry.register` and is restricted to registries that are the exact instances exposed by `BuiltInRegistries.REGISTRY`; dynamic world/data registries are deliberately excluded.

This closes gaps left by visual overlays: entries such as menu types, recipe serializers/types, triggers, loot serializers, placement modifiers, and other static registry entries are also excluded from Fabric's registry-sync map. Polymer RSM moves marked entries behind ordinary entries before registry freeze, while Fabric's client remapper assigns local-only entries to the tail when they are absent from the server map. A vanilla client therefore receives no unknown `farmersdelight:*` entries during initial registry synchronization.

The native-assets profile still requires matching Farmer's Delight and companion versions plus the registry-layout fingerprint checks before raw modded packets can be considered safe. This registry-sync filter does not make dynamic data registries or arbitrary modded payloads safe for vanilla clients.

## Implementation milestones

### 0. Baseline and API audit
- Build the untouched upstream fork against its pinned Minecraft 26.4.1 / Java 25 toolchain.
- Trace Polymer object registration, registry synchronization, item packet conversion, block updates, virtual entity visibility, and resource-pack status callbacks.
- Record which callbacks have player/packet context and which are global.
- Establish a reproducible three-client test setup.

### 1. Capability protocol and profile lifecycle
- Add a versioned optional client capability payload.
- Validate the exact negotiated protocol version and reported mod versions.
- Track the reported versions per player and select the native-assets profile when the exact versions match.
- Track pending/confirmed/unsupported states per player.
- Reset to safe fallback on timeout, disconnect, malformed payload, or pack failure.
- Add diagnostics that explain why a profile was selected without exposing sensitive client data.

### 2. Item fallbacks
- Audit every Farmer's Delight item representation and component sent to vanilla clients.
- Ensure fallback items use vanilla-known item IDs, components, models, and literal/translatable names that vanilla clients can resolve.
- Preserve server-side item identity and behavior through server-side stack handling.
- Test inventory, held item, dropped item, equipment, recipes, and containers.

### 3. Block and virtual representation
- Audit all block overlays and block-entity data.
- Replace invisible or misleading fallback states (for example, barrier-based visuals) where a reasonable vanilla state exists.
- Ensure virtual display elements are shown to Polymer-pack and native-assets profiles; native-assets block-model bridges ship in the client companion.
- Verify placement, breaking, interaction, collision, block updates, chunk reload, and player movement.

### 4. Entities, effects, and interfaces
- Audit entity type substitutions, metadata, equipment, sounds, and particles.
- Provide a functional vanilla inventory/interface path for cooking interactions when custom visuals are unavailable.
- Ensure optional Polydex integration does not leak unavailable client assets or translations.

### 5. Integration and regression tests
Run all profiles simultaneously against the same server and world:
- Vanilla 26.4.1 client, no mods, no server pack.
- Vanilla 26.4.1 client, no mods, Polymer pack enabled and successfully loaded.
- Fabric 26.4.1 client with compatible Farmer's Delight and the optional companion component.

For every relevant item/block/entity/UI, verify both visual correctness and gameplay behavior. Include pack decline, delayed response, pack removal, reconnect, and client without the companion component.

## Non-goals for the first iteration

- Supporting multiple Minecraft versions in one build.
- Replacing Farmer's Delight's gameplay logic.
- Sending raw modded registry IDs or modded data components to the native-assets client profile.
- Adding a general-purpose client mod-list negotiation framework beyond the capabilities required by this patch.

## Version baseline

- Minecraft: 26.4.1
- Fabric Loader: 0.20.1
- Fabric API: 0.170.0+26.4.1
- Polymer modules: 0.19.1+26.4.1
- Java toolchain: 25
- Upstream baseline: 24661a4572df71f43585e83eb83b095a45ba3385

Keep this document updated as API audits and tests replace assumptions with verified behavior.
