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

**Native-client requirement for the first design:** a client must have Farmer's Delight and the same patch-side Polymer registration/layout available locally. The patch's current Fabric metadata uses a common `main` entrypoint and `environment: "*"`, but we still need a client launch test to confirm initialization and registry ordering on the exact 26.4.1 artifact combination. A client with Farmer's Delight alone must not be assumed compatible.

**Implemented resolution:** the active `NATIVE` visual profile is a native-assets profile, not raw registry passthrough. A matching companion report selects it based on exact Farmer's Delight and companion versions, even if this fingerprint differs. The server continues to send vanilla-safe registry objects: a vanilla carrier item with the local `ITEM_MODEL`, vanilla block-state proxies, and vanilla item-display stacks. The companion generates local item-model bridge assets for all Farmer's Delight block models so FactoryTools virtual displays can render them without Polymer or the server pack. The fingerprint remains diagnostic; raw modded registry passthrough stays disabled.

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

**Required approach:** track the exact `ServerboundResourcePackPacket.Action` for Polymer's main pack UUID with a small, isolated mixin/event. Consider the pack profile usable only after `SUCCESSFULLY_LOADED`. Keep `ACCEPTED` and `DOWNLOADED` in a pending state; reset to fallback on decline/failure/discard. Use Polymer's public status event for refresh notifications, but not as the sole source of the detailed state.

Relevant Polymer source:
- `PolymerResourcePackUtils.java`
- `polymer-common/.../ServerCommonPacketListenerImplMixin.java`
- `PolymerCommonUtils.java`
- `ConnectionMixin.java`

### 4. Virtual block visuals need a separate per-viewer design

The regular block-state replacement receives a `PacketContext`, but `BlockWithElementHolder#createElementHolder` does not receive a player. The resulting `ElementHolder` is associated with a block and maintains a set of watching players. It calls `VirtualElement.startWatching(ServerPlayer, ...)` separately for each watcher and supports predicate-filtered packet sends.

Implications:
- A profile-aware `getPolymerBlockState` can decide which real client block state is sent.
- It does not automatically decide whether custom display entities from the block model should spawn.
- A single element holder must not blindly spawn a custom model for vanilla clients that have no corresponding assets.
- Item stacks inside display elements still pass through Polymer's item conversion when serialized, but element existence/visibility needs its own explicit policy.

For cutting-board, skillet, and stove models, inspect FactoryTools' model/element implementation before choosing between a profile-aware element, a separate native/vanilla holder, or per-player holder visibility.

Relevant Polymer source:
- `BlockWithElementHolder.java`
- `ElementHolder.java`
- `VirtualElement.java`
- FactoryTools classes used by this repository

### 5. Specific gaps visible in the current patch

- `PolyBaseItem` and `PolySkilletItem` now select between configured vanilla fallbacks, the generated Polymer-pack presentation, and a native-assets presentation. The native-assets presentation uses a vanilla `Items.TRIAL_KEY` carrier and an `ITEM_MODEL` identifier from the installed Farmer's Delight assets; the original server-side item remains stored in Polymer metadata.
- `BaseFactoryBlock`, `WaterloggableFactoryBlock`, `StateCopyFactoryBlock`, `MapPolymerBlock`, and `PolymerFenceGateBlock` select vanilla-safe block states for native-assets clients, rather than sending the original modded block state.
- Stove, cutting-board, skillet, and regular FactoryTools block models are rendered through virtual item displays. The companion bundles 425 local item-model bridge assets, letting those displays resolve Farmer's Delight block models without the server pack.
- `RegUtilsMixin` registers all Farmer's Delight sound events through `PolymerSoundEvent.registerOverlay(event)`, which keeps the original sound event as the replacement. We need to audit each sound's resource-pack dependency and choose a vanilla fallback for packless clients where one exists.
- Block-entity types are registered with `PolymerBlockUtils.registerBlockEntity(type)`, whose default replacement is null. Polymer's packet patcher suppresses block-entity data when that replacement is null. This is suitable for clients using a vanilla block substitute, but native-client passthrough would require a profile-aware block-entity replacement and matching client registry support.
- Farmer's Delight data components are marked as Polymer/server-only by `PolymerComponent.registerDataComponent`. Any raw component pass-through must be capability-gated; otherwise convert or remove the component from the client stack.
- Mod entity types still use vanilla entity replacements (including `EntityTypes.SNOWBALL` for the generic overlays) in the native-assets profile. This deliberately avoids transmitting modded entity registry IDs.
- The custom cooking-pot UI and generated SGUI textures need explicit testing without the server pack; do not assume a visually customized UI is automatically a vanilla UI.

Relevant patch source:
- `RegUtilsMixin.java`
- `PolyBaseItem.java`
- `BaseFactoryBlock.java`
- `StoveModel.java`
- `CookingPotUi.java`
- `ResourcePackGenerator.java`

## Updated implementation order

1. **Keep the compiling upstream baseline.** No gameplay or registry behavior changes until the API assumptions above are tested.
2. **Implement a per-player profile provider** with conservative states: `UNKNOWN`, `VANILLA`, `PACK_PENDING`, `POLYMER_PACK`, and (only after client registry validation) `NATIVE_MOD`.
3. **Implement detailed main-pack response tracking** and test accept/download/load/failure/decline/reload transitions.
4. **Implement packless item, sound, and interface fallbacks** while preserving server-side item identity and interactions.
5. **Implement block fallbacks**, then separately gate/replace virtual block visuals for each viewer.
6. **Enable native passthrough only after a client-side registry parity test** proves the patch's local registration/reordering is compatible.
7. Add multi-client regression coverage: packless vanilla, vanilla with successfully loaded pack, patched Farmer's Delight client, and transition/reconnect cases.

## Acceptance criteria

- A player with no Farmer's Delight mod and no server pack can join and interact without unknown item/component/block-entity/sound IDs causing protocol or client errors.
- A player with the server pack sees the custom presentation only after the server receives the exact successful-load response.
- Players with different profiles can stand next to the same Farmer's Delight content without receiving representations intended for another profile.
- Server-side Farmer's Delight logic, inventories, recipes, block interactions, and persistence remain authoritative and unchanged.
- Native passthrough is disabled unless the client registry layout has been proven compatible.


## Capability report and profile selection

The patch registers a Fabric versioned payload (without adding Polymer to the client):

- Identifier: `farmers-delight-polymer-patch:client_capabilities`
- Protocol version: `3`
- Fields: exact Farmer's Delight version, exact client companion version, and a SHA-256 fingerprint of built-in registry identifiers in raw iteration order.
- The client sends only when the server advertises support for the payload channel through Fabric networking.
- The server compares both versions with its own loaded mod versions, recalculates the registry-layout fingerprint, stores a per-player `ClientCapabilityReport`, and selects the native-assets profile on exact version match.
- The server emits an INFO diagnostic showing version equality, registry-layout equality, and the selected visual profile.
- The report is removed on disconnect.

This is an explicit report from the optional companion; it is not an attempt to infer mod presence from a generic client connection. It does not send a full mod list. The companion remains Polymer-free and generates 425 local item-model bridge assets from the Farmer's Delight dependency during its build.

**Important:** the exact version match selects native local assets, not raw registry passthrough. The registry fingerprint can remain different because the server uses Polymer's global server-only entry ordering and the companion does not load Polymer. The server avoids that mismatch by sending vanilla carrier items and block states. Configured vanilla and Polymer-pack routes remain reserved for clients without an exact capability match.
