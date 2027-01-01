# Adaptive client profile test matrix

This document describes the manual integration tests for the first adaptive fallback implementation.

## Test server

Use a dedicated Fabric 26.4.1 server with:

- Fabric Loader 0.20.1
- Fabric API 0.170.0+26.4.1
- Farmer's Delight: Refabricated 26.4-3.6.33
- Polymer modules 0.19.1+26.4.1
- This patch, built from `feat/adaptive-client-profiles`

Use a fresh test world or a copy. Do not use a production world for first packet/interaction tests.

## Client profiles

| Client | Mods | Server pack | Expected profile |
| --- | --- | --- | --- |
| A | Vanilla 26.4.1 | Declined / absent | `VANILLA` |
| B | Vanilla 26.4.1 | Accepted/downloading, but not successfully loaded by the end of CONFIGURATION | `VANILLA` |
| C | Vanilla 26.4.1 | Successfully loaded before CONFIGURATION finishes | `POLYMER_PACK` |
| D | Exact Farmer's Delight + companion versions; all six fingerprints match | Declined / absent | `NATIVE` |
| E | Exact Farmer's Delight + companion versions; one or more fingerprints differ | Declined / absent | `VANILLA` (category-specific passthrough only where fingerprints match) |
| F | Companion report is partial/incompatible, but Polymer pack successfully loaded | Successfully loaded | `POLYMER_PACK` |

A pack user must not enter `POLYMER_PACK` based only on `ACCEPTED` or `DOWNLOADED`. The server freezes the decision once, after all CONFIGURATION tasks complete.

## Required checks

### 0. Mining authority and native progress

Use a Farmer's Delight beetroot crate whose client representation is configured as `minecraft:oak_planks`.

- Verify the vanilla client keeps its ordinary local crack stages from the first tick; there must be no one-frame switch to a virtual failure-texture overlay.
- Verify a matching-mod client with a compatible registry layout also uses local crack stages.
- With WTHIT's breaking-progress option enabled, verify the percentage/progress bar advances while mining this block.
- Repeat with a carrier whose destroy hardness or vanilla mining tags differ from the source state. The startup comparison must select the server-authoritative crack-stage path for that state.
- Change the held tool, haste/mining-fatigue status, underwater state and whether the player is airborne. The cached comparison must not run per-player or per-tick; player-specific modifiers remain part of Minecraft's ordinary mining formula.

### 1. Profile resolution and freeze

- Join with a client that declines the pack and has no exact-version companion report. Its first PLAY packets must already use `VANILLA`.
- Join with a client that accepts the pack. It must not be resolved as `POLYMER_PACK` while download/reload is pending.
- When `SUCCESSFULLY_LOADED` is confirmed before CONFIGURATION completes, the player enters PLAY already resolved as `POLYMER_PACK`; its first chunk packets must use the selected carrier/model representation.
- Join with exact companion versions and all six matching fingerprints, with the pack declined. The player enters PLAY as `NATIVE`.
- Join with exact companion versions but a deliberately mismatched registry fingerprint and the pack declined. The player enters PLAY as `VANILLA`; category-specific passthrough remains limited to packet types whose required fingerprints match.
- After entering PLAY, trigger a later resource-pack discard/failure. Verify that it does not renegotiate the profile, send a second companion handshake, or request a profile-driven view refresh. The connection keeps its frozen session; a reconnect performs a new resolution.
- Disconnect and reconnect. The new connection must receive a fresh CONFIGURATION resolution and must not inherit the prior connection's session.

### 2. Mixed clients in one world

Connect one vanilla client without the pack and one vanilla client with the successfully loaded pack. Stand both players near the same Farmer's Delight content.

Verify that:
- The pack client sees the existing Polymer presentation.
- The packless client sees vanilla block states instead of barrier/invisible placeholders.
- Farmer's Delight FactoryTools display entities are not spawned for the packless client.
- The two players can observe different representations of the same server-side block simultaneously.

### 3. Items

Inspect Farmer's Delight items in:
- Player inventory and hotbar
- Main hand and offhand
- Dropped item entities
- Cooking pot and cutting-board slots
- Skillet usage

For clients that successfully load the Polymer pack, verify that:
- Block items such as tomato seeds, the stove, cutting board and skillet show their Farmer's Delight item models.
- Eligible simple block items use the reserved vanilla carrier BlockItem plus vanilla minecraft:block_state properties so their baked model can be predicted. Directional, connected, waterlogged, bed, cooking-pot and feast/pie items retain their existing safe analogues because their placement depends on world context.
- The item names resolve to Farmer's Delight translations supplied by the loaded pack.
- For eligible static carriers, inspect the outgoing minecraft:block_state component and verify the client predicts the baked model before the authoritative block update.
- Tomato crop and stove blocks use the generated Polymer models from the first chunk packets of a `POLYMER_PACK` connection.

For packless clients, verify that:
- Every displayed item uses a vanilla item ID.
- Food uses the vanilla food fallback; thrown tomatoes use a snowball fallback; block items use their configured vanilla equivalents.
- Names are readable literal names rather than unresolved `item.farmersdelight.*` translation keys.
- Server-side item identity, count, recipes, use behavior, and persistence remain unchanged.

### 4. Blocks and virtual models

Inspect at least:
- Cutting board
- Skillet
- Stove
- Cooking pot
- Fence-like Farmer's Delight blocks
- Rope fence gates
- Rice / wild rice
- Canvas signs
- Feast and pie blocks
- Safety net

For packless clients, verify there are no invisible barrier substitutions and no floating virtual display elements. Check placement, breaking, collision, interaction, waterlogged states, chunk unload/reload, and player movement.

#### Virtual mining-stage overlays

With a vanilla client that has successfully loaded the Polymer pack, hold the attack button on Farmer's Delight blocks that use FactoryTools virtual models (including stove, cutting board, skillet, rice and fence-like overlays). Verify that:
- The crack overlay appears immediately and advances through all ten stages without a missing-texture checkerboard.
- The overlay follows the block being mined when switching targets.
- Releasing attack, aborting, breaking the block, or leaving range removes the virtual overlay.
- A second vanilla client with the pack sees only its own mining overlay, not the miner's personal progress.
- A client without the pack does not receive the FactoryTools custom stage model.

#### Block-breaking particles

With a vanilla client that has no Farmer's Delight or companion mods and declines the Polymer pack, break each representative Farmer's Delight block, including fence/pane and waterlogged variants. The breaking particles must use the same vanilla-safe block representation as the visible block; no missing-texture or missing-item-model particles should appear. Repeat with a successfully loaded Polymer pack and a compatible companion client to verify their profile-specific block appearance is retained.

#### Cake-style food blocks

For each supported feast/pie block (including roast chicken, stuffed pumpkin,
honey-glazed ham, shepherd's pie, gleaming salad, rice-roll medley, cheesecake
and chocolate pie), verify:

- A pack client sees the corresponding Farmer's Delight block model and the
  model follows facing and servings/bites changes.
- A packless client sees a vanilla cake whose bite count follows the source.
- A normal vanilla cake retains its ordinary texture for both pack and packless
  clients.
- The physical 0.5F cake state remains the world carrier. Verify native crack progress and the feast/pie display together; if the particle-only baked carrier differs in hardness, ensure any server-stage behavior is coherent and does not produce doubled crack overlays.
- Inspect whether the cake's native crack overlay remains visible over the
  per-block Farmer's Delight display. The display is not itself a blockstate;
  do not conceal a renderer limitation by adding server-driven crack stages.
- The vanilla destruction event produces particles using the meal texture for
  pack clients, and ordinary cake particles for packless clients.

#### Straw Bed

- A pack client receives a reserved vanilla bed state whose blockstate variant
  renders the Farmer's Delight Straw Bed model; a packless client sees an
  ordinary red bed.
- Existing red beds retain their normal vanilla block and particle textures.
- Both bed parts preserve facing, bed outline, collision and interaction. The bed item must not carry fixed facing or occupancy properties that override normal placement.
- Client-side crack stages and destruction are predicted directly on the
  reserved bed state with the vanilla bed's destroy speed; pack break particles
  use the Straw Bed particle texture.
- A partial-registry companion without the server pack remains on the vanilla-safe
  fallback and receives no Polymer-generated model bridges.
- No global red-bed blockstate variant is replaced and no custom mining-stage
  or particle synchronization is sent.

#### CanvasSign physical carrier and texture layer

For every available CanvasSign background color, test standing, wall, hanging and wall-hanging blocks:

- Confirm the transmitted world block is the matching vanilla spruce sign family, never sugar cane, weeping vines, tripwire, sapling or another generic pool state.
- Verify vanilla sign outline, collision, rotation/facing, support behavior and destroy time.
- Confirm non-native block-entity packets use vanilla sign / hanging-sign types and preserve front/back sign text.
- With the Polymer pack loaded, verify the corresponding colored CanvasSign item model appears on the placed block; with the pack declined, verify a normal spruce sign appears without missing-model references.
- Verify inventory items are transmitted as vanilla spruce sign items, with their original Farmer's Delight item models only in confirmed pack/local-assets profiles.
- Test standing rotation, wall facing, hanging attachment, breaking particles, sign editing, chunk unload/reload and reconnect.
- Test a matching NATIVE client separately; it must retain the original CanvasSign block and block-entity types and must not receive the virtual texture layer.

### 5. Sounds

Test stove, skillet, cutting board, cooking pot, cabinet, fence gate, food, and rotten tomato sounds. Verify the selected adapter's vanilla-safe sound event for non-native viewers and the original event for compatible native clients; do not infer sound-registry compatibility from the item/block fingerprint.

### 6. Cooking pot interface

For packless clients:
- The generic 9x3 inventory opens without custom font/background assets.
- Progress uses a vanilla clock item.
- Heat state uses vanilla campfire/furnace items.
- Ingredient/result items use their vanilla Polymer representations.
- Tooltips contain readable names and container text.
- Closing the UI returns/cleans up the original Farmer's Delight menu correctly.

For `POLYMER_PACK` clients, the existing custom SGUI layout should remain unchanged. clients without a successfully loaded pack keep vanilla-safe container content without Farmer's Delight model references.

## Native block and block-entity compatibility

The companion reports exact mod versions and six independent registry fingerprints: blocks, block entities, items, data components, entities and particles. Ordinary native block-state passthrough requires a matching Farmer's Delight block registry. Native block-entity passthrough additionally requires matching Farmer's Delight block-entity type IDs and matching item/data-component IDs, because the client renderer reads inventory items from the block-entity update payload. The server returns the original BE type only to a client that passes this stronger check; Polymer continues to suppress the payload for every other viewer.

With the exact-version companion client, test stove, cutting board and skillet:
- WTHIT must identify the real Farmer's Delight block, not a campfire or trapdoor proxy.
- Outline and collision must match the native block shape immediately on placement and after the server block update.
- Native client renderers must display the stove/grill model and its food items.
- Insert/remove food, cooking progress, lit-state changes, breaking, chunk unload/reload and reconnect must update without duplicate virtual displays.
- A client with a deliberately mismatched BE-type/item/component layout must stay on the proxy path and must not receive native BE packets.

Do not treat a successful Gradle build as proof of this runtime path. Record live results separately after testing with a dedicated server and a matching client.

## Build

From the project root:

```powershell
.\gradlew.bat clean build
```

The integration test results should be recorded separately from a successful Gradle compilation. Compilation alone does not prove correct client rendering or gameplay behavior.

### Vanilla item-model fallback assertion

For every Farmer's Delight item sent to a client in the `VANILLA` profile, verify both:
- the transmitted item identifier is a vanilla item;
- the transmitted `minecraft:item_model` component is absent or references a vanilla model.

A vanilla fallback item ID with a leftover `farmersdelight:...` item-model component is a failure: the client can still render a missing-model placeholder. The patch now overrides `PolymerItem#getPolymerItemModel` to return `null` in the vanilla profile while retaining the original model selection for confirmed Polymer-pack clients.
