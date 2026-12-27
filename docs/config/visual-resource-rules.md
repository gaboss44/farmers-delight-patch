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
- `blocks`: fallback block state and whether the FactoryTools/Polymer virtual model is sent.
- `entities`: client-side entity type used by Polymer for that server entity.
- `particles`: client-side particle type used by Polymer. Particle fallbacks must be simple built-in particle options such as `minecraft:poof` or `minecraft:firework`.

Each resource can contain profile rules:

- `vanilla`: no compatible client companion and no successfully loaded Polymer pack. The server uses the configured vanilla replacements.
- `polymer_pack`: no compatible client companion, but Polymer's main resource pack has been successfully loaded. The server uses the generated Polymer item/block models and the configured `polymer_pack` rules.
- `native`: the optional client companion reports exact Farmer's Delight and patch versions. The client uses its locally installed Farmer's Delight assets without requiring the server pack.

The `native` profile is a **native-assets visual profile**, not raw registry passthrough. For safety, the server still sends vanilla registry entries: item stacks use a vanilla carrier item with the original Farmer's Delight `ITEM_MODEL`, and placed blocks use vanilla-safe block states plus virtual item displays. The companion bundles the small item-model bridge assets needed to render Farmer's Delight block models. The server does not send modded item, block, entity, sound, or particle registry IDs to this profile.

The visual config is deliberately ignored for `native`. A compatible client always uses the assets from its installed Farmer's Delight version; entries under a `native` config key do not override that presentation.

The `replacement` identifier for `vanilla` and `polymer_pack` must use the `minecraft:` namespace. This prevents the server from accidentally sending a Farmer's Delight registry identifier to a vanilla client.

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

## Fields

| Field | Applies to | Meaning |
| --- | --- | --- |
| `replacement` | items, blocks, entities, particles | Vanilla registry object sent to that profile. For blocks, common properties are copied from the original state where supported. |
| `model` | items | Explicit item-model asset identifier for the `polymer_pack` profile. When omitted, the server uses the original item model. Vanilla-profile items never receive a modded model; the native-assets profile always uses the local model from the installed mod and ignores this field. |
| `display_name` | items | Plain-text name for the client-side stack when it has no custom name. |
| `model_enabled` | blocks | Enables or suppresses the block's resource-pack/virtual model for `vanilla` or `polymer_pack`. Defaults to false for vanilla and true for Polymer-pack clients. Native-assets clients always see the locally bridged block model; this field is ignored. |

Block break-event states use the same profile-aware block mapping as visible block states. This keeps crack/break particles on a vanilla block texture instead of leaking the original Farmer's Delight state.

The patch continues to use the last successful config snapshot during reload. Configuration cannot activate the native-assets profile or make it send modded registry entries. The companion's exact version report selects that profile automatically.
