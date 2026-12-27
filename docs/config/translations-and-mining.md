# Farmer's Delight Patch: visual and translation configuration

The server creates two editable files in `config/` on first start:

- `farmers-delight-polymer-patch.json`: visual fallbacks, block-state proxies and mining behavior.
- `farmers-delight-patch-translations.json`: server-owned localized names and advancement text.

Bundled defaults are merged into existing files without replacing values that an administrator has already edited. New resource rules are therefore added after updating the patch while existing customizations remain intact.

## Mining and visual proxies

Every registered Farmer's Delight block receives a per-profile `properties.mining` rule. The default `auto` mode compares the server block's destroy progress with the exact state mapped to the current player. It lets the client use vanilla crack prediction only when the results match; otherwise Polymer keeps server-authoritative mining.

The complete default includes the block equivalents whose native properties match Farmer's Delight:

- All wood cabinets, including bamboo, use `minecraft:barrel`.
- Crop crates use `minecraft:oak_planks`.
- Stove uses `minecraft:bricks`; cutting board uses oak planks.
- Rice and straw bales use `minecraft:hay_block`; rice bag uses white wool.
- Rich soil and rich-soil farmland use dirt and farmland.
- Mushroom colonies use their corresponding vanilla mushroom.
- Pies use cake.
- Canvas signs and hanging canvas signs use spruce sign variants.
- Several wild crops use tall grass; crop blocks use wheat where that is a suitable visual proxy.

For Polymer-pack profiles, `model_enabled: false` is set when the configured proxy should be the visible client block as well as the mining-equivalent state. Other blocks keep the original FactoryTools/Polymer representation. A proxy that does not reproduce the source's break rules should not be forced into client prediction.

Mining modes:
- `auto`: recommended; use local crack prediction only when measured progress matches.
- `server`: always use Polymer's server-authoritative progression.
- `client`: always use local client prediction. Only use this when you accept that the shown progress/time may not exactly match server hardness or tool rules.

Vanilla's block-state protocol does not carry a separate configurable break-time number. A correct hardness/tool proxy is the interoperable method.

## Translation configuration format

Each item, block, entity or particle entry has this structure:

```json
{
  "key": "block.farmersdelight.bamboo_cabinet",
  "default": "Bamboo Cabinet",
  "locales": {
    "en_us": "Bamboo Cabinet",
    "es_es": "Despensa de bambú",
    "es_mx": "Gabinete de bambú"
  },
  "send_to": ["vanilla", "polymer_pack", "native", "local_assets"]
}
```

The top-level `default_locale` is used when the player's locale is not present. Resolution order is: exact player locale, another configured locale with the same language (for example `es_es` for `es_pe`), `default_locale`, then the entry's `default`.

The same text-entry structure is used for achievement `title` and `description` under an advancement identifier such as `farmersdelight:main/root`.

Supported `send_to` values:
- `vanilla`: literal per-stack item names and literal title/description components in advancement packets.
- `polymer_pack`: generated language JSON inside the Polymer resource pack.
- `native`: the optional companion when registry compatibility is exact.
- `local_assets`: the companion when its local assets are available but raw registry passthrough is not safe.

The default file includes all 96 item-name keys, 136 block-name keys, the registered rotten-tomato entity key, three Farmer's Delight particle identifiers, and title/description pairs for all 21 Farmer's Delight advancements. The default translations include the upstream English, Spanish (Spain), and Spanish (Mexico) values that exist in the upstream language files. Missing Spanish strings deliberately fall back to the English default.

## Protocol limits and vanilla names

A vanilla client cannot receive an arbitrary server-side language dictionary. Consequently:
- Vanilla clients can display localized Farmer's Delight item names because the server writes a literal `ITEM_NAME` data component into the placeholder stack.
- Vanilla clients can display localized Farmer's Delight advancement titles and descriptions because the server sends literal components for those advancements.
- Block, entity and particle language entries are applied through the Polymer pack or client companion. A packless vanilla client has no general protocol field for those original mod-resource names.
- Original `minecraft:` item and block registry entries are not translation resources for this patch. Translation resource IDs must use the `farmersdelight` namespace, and vanilla component translation keys are reserved. Placeholder states keep their ordinary vanilla names instead of receiving Farmer's Delight overrides.

## Reload behavior

Use `/fdpatch reload` to reload both JSON files, refresh online player states, and resend companion dictionaries. Polymer resource-pack language files are generated when the pack is built; after changing entries that target `polymer_pack`, restart the server (or trigger a fresh pack build) so the generated pack contains those edits.
