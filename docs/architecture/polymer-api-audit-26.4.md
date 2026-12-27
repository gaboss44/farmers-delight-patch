# Polymer 26.4 API audit

Audit scope: the APIs used by this patch, against the Polymer `dev/26.4` source tree inspected at commit `cd144e3ae309595bbaa0b7281a8c18124fd4afab`. The project currently declares Polymer modules `0.19.1+26.4.1` and targets Minecraft `26.4.1`. Before depending on implementation details, verify that the resolved Maven artifacts match this source revision.

## Executive result

The adaptive visual layer is feasible for packet-time item and block replacements: Polymer provides per-recipient `PacketContext` callbacks. The difficult boundary is native-client registry compatibility, not the basic visual replacement API.

The resource-pack API also exposes a coarse boolean, not a reliable "successfully loaded" state. A strict pack profile needs to track the exact resource-pack response action.

## Findings

### 1. Per-player item and block replacement is supported

- `PolymerItem#getPolymerItem(ItemStack, PacketContext)` chooses an item representation for the target recipient.
- `PolymerItem#getPolymerItemModel`, `modifyBasePolymerItemStack`, `getPolymerItemStack`, and tooltip hooks can alter model and client-stack presentation for that recipient.
- `PolymerBlock#getPolymerBlockState(BlockState, PacketContext)` receives a nullable packet context and can select a block state per recipient.
- `BlockMapper` is stored on the player's packet listener and can be set/reset per player. Its default-mapper event is also created with a packet context.
- `PolymerEntity#getPolymerEntityType(PacketContext)` is likewise designed to select an entity type per recipient.

This means the first implementation should put profile decisions in a narrow set of Polymer adapters instead of changing authoritative Farmer's Delight gameplay objects.

Relevant Polymer source:
- `PolymerItem.java`
- `PolymerBlock.java`
- `BlockMapper.java`
- `PolymerEntity.java`

### 2. Registry synchronization is global and is the native-client gate

The current registration methods are not per-player:

- `PolymerSyncedObject.setSyncedObject(registry, object, overlay)` installs the overlay and calls `RegistrySyncUtils.setServerEntry(registry, object)`.
- `PolymerItem.registerOverlay` and `PolymerBlock.registerOverlay` also mark their entries server-side-only.
- `RegistrySyncUtils.setServerEntry` stores a global flag on the registry entry. It has no player argument.
- The Registry Sync Manipulator's `MappedRegistryMixin` reorders all non-server entries before server entries during registry freeze.
- Its Fabric Registry Sync integration suppresses a registry's MODDED attribute when the registry status is `WITH_SERVER_ONLY` and removes server entries from the registry map. Those operations are based on global registry state, not a particular player's negotiated profile.

Therefore, a runtime branch in `getPolymerItem` or `getPolymerBlockState` is not by itself enough to make an arbitrary Farmer's Delight client safe. A client that receives the original modded item/block IDs must already have a compatible local registry layout.

`canSyncRawToClient(PacketContext)` is useful but should not be mistaken for a per-player switch for the Registry Sync Manipulator. In the inspected code it is used by Polymer's registry-holder serialization path, tag filtering, and selected component transformations. The Registry Sync Manipulator's global server-entry filtering does not call it.

**Registry safety boundary:** a client with Farmer's Delight must not receive original modded item/block IDs just because it has the mod. The server marks those registry entries server-only and Polymer RSM globally reorders them. The companion is intentionally Polymer-free, so its fingerprint can differ.

**Implemented resolution:** the native-assets profile is not arbitrary registry passthrough. A matching companion report is checked category by category. Original Farmer's Delight block states are sent only when block registry IDs match. For blocks with block entities, passthrough is additionally gated by matching Farmer's Delight block-entity type IDs and matching item/data-component IDs, because the native block-entity renderer consumes inventory stacks from update packets. `RegUtilsMixin` exposes the original block-entity type only to a client that passes that stronger check; Polymer continues to suppress its packets for every other viewer. The companion generates local item-model bridge assets for proxy paths that still need FactoryTools virtual displays. The server does not raw-sync modded registry entries to vanilla clients.

Relevant Polymer source:
- `PolymerSyncedObject.java`
- `PolymerItem.java`
- `PolymerBlock.java`
- `RegistrySyncUtils.java`
- `MappedRegistryMixin.java` in polymer-reg-sync-manipulator
- `fabricSync_RegistrySyncManagerMixin.java`
- `RegistryMixin.java` in polymer-core

### 3. Resource-pack state is too coarse for profile selection

The inspected Polymer implementation stores resource-pack state as a boolean per UUID:

- `PolymerResourcePackUtils.hasMainPack(...)` reads that boolean for Polymer's main pack UUID.
- Polymer's `ServerCommonPacketListenerImplMixin` maps `SUCCESSFULLY_LOADED`, `DOWNLOADED`, and `ACCEPTED` to `true`.
- `DECLINED`, `FAILED_DOWNLOAD`, `INVALID_URL`, `FAILED_RELOAD`, and `DISCARDED` map to `false`.
- `PolymerCommonUtils.ON_RESOURCE_PACK_STATUS_CHANGE` exposes only old/new booleans, not the original response action.

Consequently `hasMainPack` can become true before the pack has been applied. It is not sufficient evidence for a profile that depends on custom textures/models being available.

**Implemented approach:** the patch tracks the exact `ServerboundResourcePackPacket.Action` for Polymer's main pack UUID in both login phases. `ResourcePackConfigurationStatusMixin` captures AutoHost's configuration-phase response using `ServerConfigurationPacketListenerImpl.playerProfile().id()` because no `ServerPlayer` exists yet; `ResourcePackStatusMixin` continues to handle packs re-sent during play. The state is keyed by player UUID and retained through the transition into play. The Polymer-pack profile is usable only after `SUCCESSFULLY_LOADED`; `ACCEPTED` and `DOWNLOADED` remain pending. Decline/failure/discard selects VANILLA. A version-matched companion profile has priority over every pack status.

Relevant Polymer source:
- `PolymerResourcePackUtils.java`
- `polymer-common/.../ServerCommonPacketListenerImplMixin.java`
- `PolymerCommonUtils.java`
- `ConnectionMixin.java`

### 4. Virtual block visuals need a separate per-viewer design

The regular block-state replacement receives a `PacketContext`, but `BlockWithElementHolder#createElementHolder` does not receive a player. The resulting `ElementHolder` is associated with a block and maintains a set of watching players. It calls `VirtualElement.startWatching(ServerPlayer, ...)` separately for each watcher and supports predicate-filtered packet sends.

Implications and implementation:
- A profile-aware `getPolymerBlockState` uses the original Farmer's Delight block state when the block registry IDs match. For states with block entities it requires the block, block-entity type, item and data-component fingerprints to match. Other viewers use their configured proxy states and virtual models.
- `FarmerDelightVirtualElementVisibilityMixin` suppresses a virtual display when the client receives the original block state, preventing a duplicate overlay. For a native block-entity state, the stricter registry gate guarantees that Polymer permits its native block-entity type and inventory packets; unverified viewers retain the proxy display.
- The client companion generates 425 model bridge assets under `assets/farmersdelight/items/-/block/`. These wrappers point at Farmer's Delight's local `block/*.json` models and are used only when the block proxy path is necessary.
- Item stacks inside displays use `minecraft:trial_key` plus `ITEM_MODEL`, so the packet only references vanilla registry entries even though the rendered model comes from the local mod assets.

Relevant Polymer source:
- `BlockWithElementHolder.java`
- `ElementHolder.java`
- `VirtualElement.java`
- FactoryTools classes used by this repository

### 5. Specific gaps visible in the current patch

- `PolyBaseItem` and `PolySkilletItem` send the original Farmer's Delight item when item and data-component registry IDs match. Otherwise, version-matched clients use a vanilla `Items.TRIAL_KEY` carrier plus the local `ITEM_MODEL`; the original server-side item remains authoritative.
- `BaseFactoryBlock`, `WaterloggableFactoryBlock`, `StateCopyFactoryBlock`, `MapPolymerBlock`, and `PolymerFenceGateBlock` send original block states when their relevant compatibility gate passes. Non-BE blocks need block-registry parity; BE blocks need block, BE-type, item and data-component parity.
- Stove, cutting-board, skillet, and regular FactoryTools block models are rendered through virtual item displays. The companion bundles 425 local item-model bridge assets, letting those displays resolve Farmer's Delight block models without the server pack.
- `RegUtilsMixin` maps Farmer's Delight sound events to vanilla sound IDs for VANILLA and NATIVE; POLYMER_PACK clients may receive the original IDs when their server pack supplies the sound assets.
- Farmer's Delight block-entity types use a per-viewer Polymer replacement: the original type is returned only when the client reports matching block, BE-type, item and data-component registry IDs; all other viewers receive `null`, so Polymer suppresses their BE packets. This lets a verified native client use the original stove, cutting-board and skillet renderers without exposing modded BE payloads to vanilla or partially compatible clients.
- Farmer's Delight data components are marked as Polymer/server-only by `PolymerComponent.registerDataComponent`. The native-assets profile uses Polymer's stack conversion and does not raw-sync those components. The original server stack is retained in Polymer metadata.
- Mod entity types still use vanilla entity replacements (including `EntityTypes.SNOWBALL` for the generic overlays) in the native-assets profile. This deliberately avoids transmitting modded entity registry IDs.
- The custom cooking-pot UI and generated SGUI textures need explicit testing without the server pack; do not assume a visually customized UI is automatically a vanilla UI.

Relevant patch source:
- `RegUtilsMixin.java`
- `PolyBaseItem.java`
- `BaseFactoryBlock.java`
- `StoveModel.java`
- `CookingPotUi.java`
- `ResourcePackGenerator.java`

### Source-aware block-break effects

The previous patch opted every Farmer's Delight overlay into FactoryTools' `CustomBreakingParticleBlock` hook. FactoryTools intercepts `Block.spawnDestroyByEntityParticles` on the server, plays the break sound, and broadcasts custom particles to nearby viewers without excluding the breaker. The client also executes the normal local prediction, so the actor sees a second, delayed copy. The additional `ProfileAwareBlockBreakParticlesMixin` repeated that manual broadcast with profile-specific particles; it is no longer needed.

The current adapter marker, `PolymerSafeBreakParticles`, extends only Polymer's `PolymerBlock` API and supplies `getPolymerBreakEventBlockState`. This lets vanilla keep its regular `PARTICLES_AND_SOUND_DESTROY_BLOCK` level event, whose source-aware delivery is already split between local prediction for the actor and server delivery to other viewers. Polymer's `ClientboundLevelEventPacketMixin` transforms the embedded block state per recipient. For `POLYMER_PACK`, the adapter may select a reserved vanilla host whose generated model points to the original Farmer's Delight block model, preserving its particle texture; other profiles use their normal Polymer block replacement. No custom server-wide particle or break-sound packet is emitted by this patch.

### FactoryTools virtual mining-stage texture atlas

FactoryTools renders its ten mining crack stages as an `ItemDisplayElement` whose item model is bridged from `factorytools:block/special/destroy_stage_<stage>`. Those generated models originally reference `minecraft:block/destroy_stage_<stage>`.

Minecraft's modern resource-pack format separates the `blocks` and `items` atlases, and every texture used by a single item model must resolve from one atlas. Because the mining-stage overlay is rendered as an item display, referencing a block-atlas sprite can make the stage model fail to bake even though the final block-break event has a valid profile-adapted state.

The patch now prepares all ten mining stages during Polymer's `RESOURCE_PACK_AFTER_INITIAL_CREATION_EVENT`:
- Copies each vanilla `textures/block/destroy_stage_<stage>.png` to the patch's `textures/item` folder.
- Adds each copied texture explicitly to `assets/minecraft/atlases/items.json` using a `minecraft:single` source.
- Replaces FactoryTools' generated stage model with a vanilla `minecraft:block/cube_all` model whose only texture comes from the item atlas.
- Forces FactoryTools' `VirtualDestroyStage` static initialization before pack creation so its item-model bridge is registered before Polymer runs its pre-finish bridge task.

This is deliberately separate from `PolymerBlock#getPolymerBreakEventBlockState`: that hook adapts the final destruction-event particle state, while the FactoryTools overlay is a different virtual item display driven by `BREAKING_PROGRESS_UPDATE`.

The pack build logs whether all ten source textures were found and all stage models were prepared. A successful build still needs a live `POLYMER_PACK` client test to confirm the overlays render correctly through all ten stages.

### Native vs. server-authoritative mining and WTHIT

Polymer's `PolymerBlock#handleMiningOnServer` defaults to `true`. For every overlay block this makes Polymer enforce server-side mining: it temporarily applies a negative `BLOCK_BREAK_SPEED` to suppress the client's local `MultiPlayerGameMode.destroyProgress`, calculates progress on the server, and publishes `BREAKING_PROGRESS_UPDATE` events. FactoryTools listens to that event to render its virtual `VirtualDestroyStage` overlay.

That behavior explains three symptoms from one cause:
- The client can show a brief predicted crack stage before the server's mining-prevention attribute arrives.
- The native local crack stage then stops; if FactoryTools' virtual stage model/texture fails, the overlay changes to the missing-model/texture appearance.
- WTHIT's vanilla breaking-progress provider reads the client-side `MultiPlayerGameMode.destroyProgress`, so it reports zero while Polymer has disabled local prediction.

The patch's `PolymerSafeBreakParticles#handleMiningOnServer` now supports per-resource/per-profile policies. The default `auto` mode asks the player's active `BlockMapper` for the exact state sent to that client, then compares the server and client states' `getDestroyProgress(player, level, pos)` values using the current tool, attributes and environment. If the values match within tolerance, it leaves mining to vanilla client/server flow. If they differ, it preserves Polymer's server-authoritative path. `server` and explicit `client` modes are also configurable. This avoids replacing all mining with client prediction and avoids relying on the virtual crack texture for simple, behavior-equivalent proxies.

The native protocol does not carry an arbitrary per-position destroy-time value. It carries the block state; each vanilla client calculates break progress from its local block definition and current player/tool state. A chosen vanilla replacement therefore determines the client-side break behavior. `auto` validates whether that behavior agrees with the server rather than assuming a configured block name is sufficient.

Relevant source:
- Polymer `PolymerBlock#handleMiningOnServer` and `PolymerBlockUtils#shouldMineServerSide`
- Polymer `ServerPlayerGameModeMixin`
- WTHIT `MultiPlayerGameModeMixin` and `BreakProgressProvider`
- Minecraft `BlockState#getDestroyProgress`

### Placement sound prediction

Polymer's `isIgnoringBlockInteractionPlaySoundExceptedEntity` hook deliberately opts the actor back into the server's block-interaction sound. The old `PolyBaseItem` implementation returned true for every Farmer's Delight `BlockItem`, including profiles where the client receives a real placeable `BlockItem` and predicts the placement sound. It now checks the item Polymer actually gives that client: placeable block-item representations use the normal vanilla exclusion, while inert carriers such as `minecraft:trial_key` retain the server sound because the client cannot predict a placement sound from them. Fence-gate sounds use the same rule based on the block state actually sent to that player.

### Block-state update scope

Polymer does not reload the world or resend the full chunk after each placement. Normal vanilla single-block or section-block update packets still carry the authoritative state; Polymer maps them to the viewer's representation and delays Polymer block updates until the relevant block-change acknowledgement/sequence. Separately, Polymer's `send_blocks_around_clicked` server option defaults to true and sends updates for the six face-adjacent positions around a click to refresh neighbor-dependent visuals. This is a small local correction, not a full synchronization.

### Placement/destruction swing echo

During Farmer's Delight block-item placement and block destruction, the patch scopes a marker around the server's `ServerPlayerGameMode` action. Its packet filter suppresses only swing-animation packets whose entity ID is the receiving player's own ID. Other players still receive the animation, and unrelated interactions are not filtered. The scope is cleared in `finally` blocks.

## Current implementation status

1. A per-player resolver uses exact Farmer's Delight and companion versions plus independent block, item, data-component and block-entity type registry fingerprints. Ordinary native block states require block-registry parity; native block-entity states require all four registry categories. A partially compatible client keeps proxy representations only for the categories that did not pass their gate.
2. Resource-pack actions are tracked during both AutoHost's configuration-phase delivery and later play-phase re-sends. The state is stored by profile UUID, survives configuration-to-play transition, and refreshes the initial world when the player joins with a successfully loaded pack.
3. Items use the original mod item when both item and data-component registry IDs match. Otherwise, LOCAL_ASSETS uses a vanilla carrier with the local Farmer's Delight `ITEM_MODEL`; POLYMER_PACK uses the generated server pack and its config rules; VANILLA uses configured fallback items.
4. Placed blocks use original mod states when the block registry layout matches. Block-entity blocks additionally require matching BE type, item and data-component layouts before their native block states and update packets are sent. Other viewers use profile-specific proxy states plus viewer-gated virtual models.
5. Sounds, particles, and entity types use vanilla registry replacements outside the Polymer-pack profile. Modded registry passthrough remains disabled.
6. A multi-client runtime test is still required for packless vanilla, vanilla with a successfully loaded pack, and the exact-version companion client, including item inventory/drop/place, block displays, pack rejection, and reconnect transitions.

## Capability report and profile selection

The patch registers a Fabric versioned payload (without adding Polymer to the client):

- Identifier: `farmers-delight-polymer-patch:client_capabilities`
- Protocol version: `3`
- Fields: exact Farmer's Delight version, exact client companion version, and independent SHA-256 fingerprints for the block, item, and data-component registries. Each fingerprint includes the selected namespace's entry identifiers and numeric registry IDs; unrelated namespaces are ignored unless they shift a relevant ID.
- The client sends only when the server advertises support for the payload channel through Fabric networking.
- The server compares both versions with its own loaded mod versions and compares each registry independently. `ClientCapabilityReport` stores the per-category results so an item-registry mismatch does not unnecessarily disable native block states.
- The server emits INFO diagnostics for configuration/play resource-pack responses, the retained main-pack state at join, and the selected visual profile.
- The report is removed on disconnect.

This is an explicit report from the optional companion; it is not an attempt to infer mod presence from a generic client connection. It does not send a full mod list. The companion remains Polymer-free and generates 425 local item-model bridge assets from the Farmer's Delight dependency during its build.

**Important:** version equality alone does not authorize raw registry passthrough. Each item/block category is enabled only after the relevant numeric registry IDs match. The companion remains Polymer-free; if Polymer's server-only ordering changes a relevant ID, only that category falls back to a vanilla-safe carrier/proxy. Configured vanilla and Polymer-pack routes remain reserved for clients without exact mod-version capability.
