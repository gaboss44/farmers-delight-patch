# Adaptive client compatibility

## Goal

Allow a Fabric server running Farmer's Delight: Refabricated and this Polymer patch to serve players with different client capabilities in the same world:

1. **Native client candidate** — has the same Farmer's Delight and patch versions and reports them through the optional companion handshake. This is only a capability report; native passthrough remains disabled until registry parity is proven.
2. **Polymer-pack client** — does not have Farmer's Delight, but accepts and successfully loads the server resource pack.
3. **Vanilla fallback client** — has neither Farmer's Delight nor the pack; receives vanilla-compatible item, block, entity, and UI representations wherever possible.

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
| NATIVE_CANDIDATE | Versioned companion payload reports the same Farmer's Delight and patch versions | Recorded for diagnostics only; visual mode remains VANILLA or POLYMER_PACK until registry parity is proven |
| POLYMER_PACK | Polymer pack status confirms successful load and the required assets are present | Existing Polymer overlays and generated assets |
| VANILLA | No positive native capability and no confirmed usable pack | Vanilla-safe fallbacks |

The first implementation does not activate native passthrough. A matching capability report is retained as a native-client candidate only. The active visual resolution is confirmed Polymer pack, otherwise vanilla. A timeout, disconnect, malformed payload, unsupported protocol, declined pack, failed pack, or ambiguous state resolves to vanilla.

The exact meaning and lifecycle of Polymer's resource-pack status must be verified against the pinned Polymer version before implementation. In particular, ACCEPTED or DOWNLOADED is not equivalent to a successfully applied pack.

## Proposed code boundaries

- ClientVisualProfile: immutable profile/capability value for one player.
- ClientVisualProfileProvider: owns per-player state, updates, timeouts, and cleanup on disconnect.
- ClientCapabilityPayload: versioned optional companion handshake payload.
- VisualResolver: central decision point for item, block, entity, and UI representations.
- Focused fallback providers: item names/models/components, block states and virtual elements, entity types/data, sounds/particles, and UI.

Avoid scattering profile checks through every registration mixin. Keep registration declarations descriptive and route packet-time decisions through a small set of audited adapters wherever the APIs allow it.

## Important technical gate: registry synchronization

The existing patch registers Polymer overlays, and Polymer's synced-object/registry-sync machinery can mark objects as server-only. Therefore, simply choosing the original Farmer's Delight object for a client that reports the mod may not work: the object may already be excluded from raw registry synchronization or represented through a Polymer entry.

Before implementing NATIVE_MOD, inspect the exact Polymer 0.19.1+26.4.1 registry-sync path and test whether a modded client can receive the original registry entries safely. If not, the design must use a supported per-client registry strategy or explicitly document that native clients are not yet supported. Do not bypass registry synchronization with ad-hoc packets.

## Implementation milestones

### 0. Baseline and API audit
- Build the untouched upstream fork against its pinned Minecraft 26.4.1 / Java 25 toolchain.
- Trace Polymer object registration, registry synchronization, item packet conversion, block updates, virtual entity visibility, and resource-pack status callbacks.
- Record which callbacks have player/packet context and which are global.
- Establish a reproducible three-client test setup.

### 1. Capability protocol and profile lifecycle
- Add a versioned optional client capability payload.
- Validate the exact negotiated protocol version and reported mod versions.
- Track the reported versions per player as a native-client candidate; do not enable native rendering yet.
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
- Ensure virtual display elements are shown only to profiles that can render them.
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
- Guaranteeing native-client rendering before the registry-sync gate is resolved.
- Adding a general-purpose client mod-list negotiation framework beyond the capabilities required by this patch.

## Version baseline

- Minecraft: 26.4.1
- Fabric Loader: 0.20.1
- Fabric API: 0.170.0+26.4.1
- Polymer modules: 0.19.1+26.4.1
- Java toolchain: 25
- Upstream baseline: 24661a4572df71f43585e83eb83b095a45ba3385

Keep this document updated as API audits and tests replace assumptions with verified behavior.
