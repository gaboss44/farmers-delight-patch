# Server/client module boundary

The build is split into two Loom subprojects:

- `:server` produces `farmers-delight-polymer-patch`. It compiles the existing Polymer implementation, packages generated resource-pack assets, and installs its mixins only in a server environment.
- `:client` produces `farmers-delight-patch-client`. It compiles only the client capability entrypoint and protocol/fingerprint classes. Its dependencies are Fabric Loader, Fabric API, Minecraft and Farmer's Delight; Polymer is intentionally absent.

The existing Polymer implementation remains under `src/main/java` and its resource-pack assets under `src/main/resources` during this extraction step. The `server` project explicitly consumes those source roots. Shared protocol classes live under `common/src/main/java`; the server compiles them alongside its implementation, while the client compiles only those shared classes plus `client/src/main/java`. Fabric descriptors and mixin metadata are owned by their respective subprojects.

## Capability protocol

Both artifacts register the same Fabric custom payload identifier using `PayloadTypeRegistry.serverboundPlay()` (the Minecraft 26.4 API name; 1.21.x used `playC2S()`). The client sends only when the connected server advertises that channel (`ClientPlayNetworking.canSend`). The payload includes a protocol version, Farmer's Delight version, client companion version and a strict built-in registry fingerprint.

The server validates the protocol and exact Farmer's Delight/companion versions before selecting a profile. A version match selects the native-assets profile even when the full registry fingerprint differs: this profile uses vanilla carrier items, vanilla-safe block states, and local item-model assets rather than sending modded registry IDs. The registry fingerprint remains diagnostic; raw modded registry passthrough stays disabled. Without a compatible report, a successfully loaded Polymer pack selects `POLYMER_PACK`; otherwise the player receives the configured `VANILLA` profile.

## Why the client does not need Polymer

Polymer is responsible for server-side representation and resource-pack machinery. The client companion reports client capability information over Fabric's standard networking API and bundles generated item-model bridge JSON for Farmer's Delight block models. Those bridges let vanilla `ItemDisplay` entities render the locally installed block models for compatible clients without a server resource pack. Its Gradle verification task rejects Polymer artifacts in compile/runtime configurations, and its source set remains limited to the protocol/client classes; Polymer is still not a client dependency.

## Farmer's Delight cooking-pot menu crash

The previous `RegUtilsMixin` intercepted `RegUtils.regMenu` at `HEAD` and cancelled the original method, returning the newly created `MenuType` without registering it in `BuiltInRegistries.MENU`. Farmer's Delight later passed that unregistered object to `MenuScreens.register`, which failed while resolving its registry key with `Unregistered menu type`.

The interception has been removed. Farmer's Delight's original `regMenu` implementation now registers the `cooking_pot` menu normally. Do not reintroduce a Polymer workaround that suppresses menu registration: menu types must remain registered for server/client menu opening and packet serialization.
