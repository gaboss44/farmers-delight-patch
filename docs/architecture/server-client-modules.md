# Server/client module boundary

The build is split into two Loom subprojects:

- `:server` produces `farmers-delight-polymer-patch`. It compiles the existing Polymer implementation, packages generated resource-pack assets, and installs its mixins only in a server environment.
- `:client` produces `farmers-delight-patch-client`. It compiles only the client capability entrypoint and protocol/fingerprint classes. Its dependencies are Fabric Loader, Fabric API, Minecraft and Farmer's Delight; Polymer is intentionally absent.

The existing server implementation remains under `src/main/java` and `src/main/resources` during this first extraction step. The server subproject explicitly consumes those legacy source roots while excluding the old monolithic Fabric descriptor and client entrypoint. This keeps the established server implementation stable while the client boundary is explicit. New client-only code belongs under `client/src/main/java`; new server-only code should progressively move under `server/src/main/java`.

## Capability protocol

Both artifacts register the same Fabric custom payload identifier using `PayloadTypeRegistry.playC2S()`. The client sends only when the connected server advertises that channel (`ClientPlayNetworking.canSend`). The payload includes a protocol version, Farmer's Delight version, client companion version and a strict built-in registry fingerprint.

The server validates the protocol before recording capability reports. A match remains diagnostic only: it does not bypass Polymer or activate native client passthrough.

## Why the client does not need Polymer

Polymer is responsible for server-side representation and resource-pack machinery. The client companion only reports client capability information over Fabric's standard networking API. Its Gradle verification task rejects Polymer artifacts in compile/runtime configurations, and because its source set is limited to the three protocol/client classes it cannot accidentally compile server Polymer integration classes.

## Farmer's Delight cooking-pot menu crash

The previous `RegUtilsMixin` intercepted `RegUtils.regMenu` at `HEAD` and cancelled the original method, returning the newly created `MenuType` without registering it in `BuiltInRegistries.MENU`. Farmer's Delight later passed that unregistered object to `MenuScreens.register`, which failed while resolving its registry key with `Unregistered menu type`.

The interception has been removed. Farmer's Delight's original `regMenu` implementation now registers the `cooking_pot` menu normally. Do not reintroduce a Polymer workaround that suppresses menu registration: menu types must remain registered for server/client menu opening and packet serialization.
