# Server/client module boundary

The build is split into two Loom subprojects:

- `:server` produces `farmers-delight-polymer-patch`. It compiles the existing Polymer implementation, packages generated resource-pack assets, and installs its mixins only in a server environment.
- `:client` produces `farmers-delight-patch-client`. It compiles only the client capability entrypoint and protocol/fingerprint classes. Its dependencies are Fabric Loader, Fabric API, Minecraft and Farmer's Delight; Polymer is intentionally absent.

The existing Polymer implementation remains under `src/main/java` and its resource-pack assets under `src/main/resources` during this extraction step. The `server` project explicitly consumes those source roots. Shared protocol classes live under `common/src/main/java`; the server compiles them alongside its implementation, while the client compiles only those shared classes plus `client/src/main/java`. Fabric descriptors and mixin metadata are owned by their respective subprojects.

## Capability protocol

Both artifacts register the same Fabric custom payload identifier using `PayloadTypeRegistry.serverboundPlay()` (the Minecraft 26.4 API name; 1.21.x used `playC2S()`). The client sends only when the connected server advertises that channel (`ClientPlayNetworking.canSend`). The payload includes a protocol version, Farmer's Delight version, client companion version and a strict built-in registry fingerprint.

The server validates the protocol before recording capability reports. A match remains diagnostic only: it does not bypass Polymer or activate native client passthrough.

## Why the client does not need Polymer

Polymer is responsible for server-side representation and resource-pack machinery. The client companion only reports client capability information over Fabric's standard networking API. Its Gradle verification task rejects Polymer artifacts in compile/runtime configurations, and because its source set is limited to the three protocol/client classes it cannot accidentally compile server Polymer integration classes.

## Farmer's Delight cooking-pot menu crash

The previous `RegUtilsMixin` intercepted `RegUtils.regMenu` at `HEAD` and cancelled the original method, returning the newly created `MenuType` without registering it in `BuiltInRegistries.MENU`. Farmer's Delight later passed that unregistered object to `MenuScreens.register`, which failed while resolving its registry key with `Unregistered menu type`.

The interception has been removed. Farmer's Delight's original `regMenu` implementation now registers the `cooking_pot` menu normally. Do not reintroduce a Polymer workaround that suppresses menu registration: menu types must remain registered for server/client menu opening and packet serialization.
