# Per-resource visual delivery rules

The patch creates `config/farmers-delight-polymer-patch.json` on first startup. It is a server-side JSON file and can be edited while the server is running.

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

The generated file includes a working override for the wild tomato shrub. This addresses the previous plank/sapling fallback: its item and block use the vanilla azure bluet representation when the client has no pack, while the Polymer profile retains the generated model.

Add more resources using the same shape:

```json
{
  "schema_version": 1,
  "items": {
    "farmersdelight:example_item": {
      "vanilla": {
        "replacement": "minecraft:bread",
        "display_name": "Example item"
      },
      "polymer_pack": {
        "replacement": "minecraft:trial_key",
        "model": "farmersdelight:item/example_item"
      }
    }
  },
  "blocks": {
    "farmersdelight:example_block": {
      "vanilla": {
        "replacement": "minecraft:oak_planks",
        "model_enabled": false
      },
      "polymer_pack": {
        "model_enabled": true
      }
    }
  },
  "entities": {
    "farmersdelight:example_entity": {
      "vanilla": {
        "replacement": "minecraft:snowball"
      },
      "polymer_pack": {
        "replacement": "minecraft:snowball"
      }
    }
  },
  "particles": {
    "farmersdelight:example_particle": {
      "vanilla": {
        "replacement": "minecraft:poof"
      },
      "polymer_pack": {
        "replacement": "minecraft:firework"
      }
    }
  }
}
```

The example identifiers are placeholders; replace them with identifiers that actually exist in the running registries. Existing categories and resource entries can be omitted. The parser accepts partial profiles, so a profile only needs the fields you want to override.

## Fields

| Field | Applies to | Meaning |
| --- | --- | --- |
| `replacement` | items, blocks, entities, particles | Vanilla registry object sent to that profile. For blocks, common properties are copied from the original state where supported. |
| `model` | items | Explicit item-model asset identifier for the `polymer_pack` profile. When omitted, the server uses the original item model. Vanilla-profile items never receive a modded model; the native-assets profile always uses the local model from the installed mod and ignores this field. |
| `display_name` | items | Plain-text name for the client-side stack when it has no custom name. |
| `model_enabled` | blocks | Enables or suppresses the block's resource-pack/virtual model for `vanilla` or `polymer_pack`. Defaults to false for vanilla and true for Polymer-pack clients. Native-assets clients always see the locally bridged block model; this field is ignored. |

Block break-event states use the same profile-aware block mapping as visible block states. This keeps crack/break particles on a vanilla block texture instead of leaking the original Farmer's Delight state.

The patch continues to use the last successful config snapshot during reload. Configuration cannot activate the native-assets profile or make it send modded registry entries. The companion's exact version report selects that profile automatically.
