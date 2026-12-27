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

- `vanilla`: client has neither Farmer's Delight nor the Polymer pack.
- `polymer_pack`: client has successfully loaded Polymer's main resource pack. This profile is still a vanilla registry client; a resource pack does not add custom registry entries.
- `native`: reserved for a future, verified native-client passthrough. The current capability packet is only a candidate check, so this profile is intentionally not selected yet.

The `replacement` identifier for `vanilla` and `polymer_pack` must use the `minecraft:` namespace. This prevents the server from accidentally sending a Farmer's Delight registry identifier to a vanilla client. The `native` profile may use modded identifiers, but is inactive until native passthrough is implemented and tested.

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
| `model` | items | Explicit item-model asset identifier. When omitted, the existing Polymer-generated model is used for the pack profile. Packless clients never receive a modded item-model identifier. |
| `display_name` | items | Plain-text name for the client-side stack when it has no custom name. |
| `model_enabled` | blocks | Enables or suppresses the block's resource-pack/virtual model for this profile. Defaults to false for vanilla and true for Polymer-pack clients. |

Block break-event states use the same profile-aware block mapping as visible block states. This keeps crack/break particles on a vanilla block texture instead of leaking the original Farmer's Delight state.

The patch continues to use the last successful config snapshot during reload. New profile rules do not activate native registry passthrough by themselves.
