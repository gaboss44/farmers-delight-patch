# Per-resource visual delivery rules

The patch creates `config/farmers-delight-polymer-patch.json` on first startup. It is a server-side JSON file and can be edited while the server is running.

The defaults below are written only when the file does not already exist. Updating the patch does not overwrite an administrator's existing config; merge any new rules into that file before running `/fdpatch reload`.

Reload it with:

- `/fdpatch reload` (operator permission level 2). The command validates the entire file and resends online players' levels so block and model changes are applied.
- The vanilla `/reload` command also reloads the visual config after a successful data-pack reload.

A reload is atomic. If the JSON is malformed, a resource identifier is invalid, or a replacement is unsafe for a vanilla client, the previous snapshot remains active and the server log explains the problem.

## Categories and profiles

Each registry object is configured separately under one of four maps:

- `items`: item replacement, item model identifier and display name.
- `blocks`: fallback block state, whether a direct Polymer vanilla-state model carrier is enabled for pack clients, and interaction properties such as mining authority.
- `entities`: client-side entity type used by Polymer for that server entity.
- `particles`: client-side particle type used by Polymer. Particle fallbacks must be simple built-in particle options such as `minecraft:poof` or `minecraft:firework`.

Every profile rule may contain a `properties` object. It is namespaced by resource category and is the extension point for additional per-object behavior. The server validates known properties when loading the complete file; unknown category-specific properties remain available to other patch modules through the typed properties accessor. For blocks, `properties.mining` is currently supported.

Each resource can contain profile rules:

- `vanilla`: no compatible client companion and no successfully loaded Polymer pack. The server uses the configured vanilla replacements.
- `polymer_pack`: no fully compatible native client, but Polymer's main resource pack has been successfully loaded. For Farmer's Delight blocks, the server sends a reserved vanilla `BlockState`; Polymer adds a variant to that vanilla block's resource-pack `blockstates` file which points directly at the original Farmer's Delight block model.
- `native`: the optional client companion reports exact Farmer's Delight and patch versions. The client uses its locally installed Farmer's Delight assets without requiring the server pack.

The `native` profile is a **native-assets visual profile**, not raw registry passthrough. For safety, the server still sends vanilla registry entries: item stacks use a vanilla carrier item with the original Farmer's Delight `ITEM_MODEL`, and placed blocks use vanilla-safe block states. When the client has verified native block compatibility, it receives the original Farmer's Delight block state and renders it with the installed mod. The server does not send modded item, block, entity, sound, or particle registry IDs as part of the fallback path.

The visual replacement fields (`replacement`, `model`, `display_name` and `model_enabled`) are deliberately ignored for `native`. A compatible client always uses the assets from its installed Farmer's Delight version. The `properties` object is still read for server-side interaction policy; for example, `blocks.<id>.native.properties.mining` selects how mining is handled for a native client. `LOCAL_ASSETS` clients use the same interaction properties as `native`.

The `replacement` identifier for `vanilla` and `polymer_pack` must use the `minecraft:` namespace. This prevents the server from accidentally sending a Farmer's Delight registry identifier to a vanilla client.

## Direct block models for pack clients

A Polymer-pack client no longer receives the base Farmer's Delight block model as a FactoryTools `ItemDisplay`/virtual block entity. During block registration, the patch resolves the actual model for each Farmer's Delight `BlockState` and reserves a vanilla state from the corresponding `BlockModelType` pool using `PolymerBlockResourceUtils.requestBlock`. Polymer writes the model reference into the generated vanilla blockstate resource. The client therefore draws the custom geometry as the block's own native block model.

The same reserved state is used for normal rendering and block-break particles. The ordinary client crack overlay is drawn over that state, and the client's local block removal removes the model with the block. No separate base-model entity has to be despawned.

- `model_enabled: true` (default for `polymer_pack`) enables the direct vanilla-state model carrier.
- `model_enabled: false` disables that carrier and uses the configured vanilla replacement instead.
- If a model/state cannot be resolved or the corresponding Polymer state pool is exhausted, the server logs a warning and uses the configured vanilla fallback for that source state.

Some block entity contents are inherently dynamic (for example, the items displayed on a cutting board, skillet or stove). A static vanilla blockstate model cannot encode that inventory/render data. Those dynamic item displays are intentionally not sent to non-native profiles under this no-overlay path; the underlying block model still renders. Fully native clients keep the original mod's client renderer.

## Example

The generated file includes concrete rules for tomato seeds, tomato crops, wild tomatoes and the stove.

For `polymer_pack`, block items use `minecraft:trial_key` as a non-placeable carrier while keeping the original Farmer's Delight item model from the server stack. The model field is intentionally omitted: Polymer's loaded pack already contains the original `farmersdelight:item/...` assets, and the original item name is retained for translation. This avoids client-side placement prediction with an unrelated vanilla `BlockItem`. Placed blocks enable their generated Polymer models with `model_enabled: true`.

The `vanilla` rules remain independent: tomato seeds use wheat seeds, tomato crops use wheat, wild tomatoes use azure bluet, and the stove uses a smoker. This keeps the packless representation safe while allowing pack users to see the original models.

The following is the same profile strategy in a minimal form. Omit `model` for Polymer-pack items when you want to inherit the item's model identifier from the original server stack.

```json
{
  "schema_version": 1,
  "items": {
    "farmersdelight:tomato_seeds": {
      "vanilla": {
        "replacement": "minecraft:wheat_seeds",
        "display_name": "Tomato Seeds"
      },
      "polymer_pack": {
        "replacement": "minecraft:trial_key"
      }
    }
  },
  "blocks": {
    "farmersdelight:tomatoes": {
      "vanilla": {
        "replacement": "minecraft:wheat",
        "model_enabled": false
      },
      "polymer_pack": {
        "model_enabled": true
      }
    }
  },
  "entities": {},
  "particles": {}
}
```

## Block mining properties

A block profile may define:

```json
{
  "replacement": "minecraft:oak_planks",
  "properties": {
    "mining": {
      "mode": "auto",
      "progress_tolerance": 0.000001
    }
  }
}
```

- `auto` (default): compare `BlockState#getDestroyProgress` for the authoritative server block and the exact state mapped to that player by Polymer's active `BlockMapper`. The comparison uses the current player, held tool, attributes, effects, water and airborne state. If the per-tick progress is equivalent, vanilla client mining is allowed. Otherwise Polymer keeps server-authoritative mining.
- `server`: always use Polymer's server-authoritative mining path. This is appropriate for virtual models, special tools or representations whose hardness/tool rules differ.
- `client`: always allow the vanilla client's local mining clock. Use only when the configured representation intentionally has the desired mining behavior. The server still validates the final break, but a mismatched proxy can make its displayed progress faster or slower than the authoritative block.
- `progress_tolerance`: optional absolute tolerance for comparing the two per-tick progress values; defaults to `0.000001` and is limited to `0..0.01`.

This uses the native Minecraft mining formula rather than transmitting a custom hardness value. A normal block update packet sends a block-state identifier, not a per-position destroy-time field. A vanilla client calculates break time from the local definition of the block it receives, its held tool and player attributes. Therefore an arbitrary numeric break duration cannot be injected into a vanilla client's block state. To choose a vanilla break time, use a replacement whose native hardness/tool rules provide it; `auto` verifies the resulting progress against the server and falls back safely when it differs.

The automatic mode also restores WTHIT's ordinary breaking-progress display whenever client-side mining is safe. WTHIT obtains that display from the local `MultiPlayerGameMode.destroyProgress`; Polymer's server mining deliberately suppresses local prediction, so WTHIT has no local progress to show during that path. Server-authoritative mining remains available for proxies that cannot safely use client prediction.

The `native` profile's visual replacement remains ignored as before, but its `properties` are used for interaction policy. Mining is the exception: `LOCAL_ASSETS` clients without exact block compatibility use the `vanilla` mining settings because they receive a vanilla proxy state.

## Fields

| Field | Applies to | Meaning |
| --- | --- | --- |
| `replacement` | items, blocks, entities, particles | Vanilla registry object sent to that profile. For blocks, common properties are copied from the original state where supported. |
| `model` | items | Explicit item-model asset identifier for the `polymer_pack` profile. When omitted, the server uses the original item model. Vanilla-profile items never receive a modded model; the native-assets profile always uses the local model from the installed mod and ignores this field. |
| `display_name` | items | Plain-text name for the client-side stack when it has no custom name. |
| `model_enabled` | blocks | For `polymer_pack`, selects the direct custom-model vanilla state (`true`) or the vanilla replacement (`false`). It no longer enables a separate FactoryTools model entity. The `vanilla` profile always uses its vanilla fallback; `native` ignores this field. |

Block break-event states use the same profile-aware block mapping as visible block states. This keeps crack/break particles on a vanilla block texture instead of leaking the original Farmer's Delight state.

The patch continues to use the last successful config snapshot during reload. Configuration cannot activate the native-assets profile or make it send modded registry entries. The companion's exact version report selects that profile automatically.
