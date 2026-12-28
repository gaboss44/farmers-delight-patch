# Farmer's Delight Patch: visual and translation configuration

The server creates two editable files in `config/` on first start:

- `farmers-delight-polymer-patch.json`: visual fallbacks, block-state proxies and mining behavior.
- `farmers-delight-patch-translations.json`: server-owned localized names and advancement text.

Bundled defaults are merged into existing files without replacing values that an administrator has already edited. New resource rules are therefore added after updating the patch while existing customizations remain intact.

## Mining and visual proxies

Every registered Farmer's Delight block receives per-profile `properties.mining` settings. The default for `vanilla` and `polymer_pack` clients is `client`: Minecraft runs its normal local crack animation and predicts removal of the client-side block. The server still validates the received break request and sends an ordinary block-state correction if the client predicts a break too early. The native modded profile defaults to `auto`, which compares the server block with the exact state sent to that player.

The complete default includes the block equivalents whose native properties match Farmer's Delight:

- All 13 wood cabinets, including bamboo, use `minecraft:barrel`.
- Crop crates use `minecraft:oak_planks`.
- Stove uses `minecraft:bricks`; cutting board uses oak planks.
- Rice and straw bales use `minecraft:hay_block`; rice bag uses white wool.
- Rich soil and rich-soil farmland use dirt and farmland.
- Mushroom colonies use their corresponding vanilla mushroom.
- Pies use cake.
- Canvas signs and hanging canvas signs use spruce sign variants.
- Several wild crops use tall grass; crop blocks use wheat where that is a suitable visual proxy. Feast blocks use cake, and tatami blocks use white wool. Rice crop is deliberately left without a proxy because Farmer’s Delight overrides its strength.

For the Polymer-pack profile, the same 122 proxy replacements are assigned as for packless clients. Their `properties.mining.mode: "auto"` is the important part: it compares the per-player destroy progress and permits the vanilla crack overlay only when the proxy matches the server block. Otherwise the server-authoritative FactoryTools path remains in use. `model_enabled` selects the adapter's base Polymer state before an explicit replacement is applied; it is not the switch for mining authority or a general disable for FactoryTools element holders. The `native` profile still sends vanilla-safe states and uses the companion's local Farmer's Delight assets. The beetroot crate is the tested reference case; all 13 cabinets, including bamboo, now use `minecraft:barrel` in both fallback profiles.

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

The top-level `default_locale` is used when the player's locale is not present. The optional `language_fallbacks` map selects the preferred regional locale for each language (for example `"es": "es_es"` for `es_pe`, or `"pt": "pt_br"` for `pt_pt`). Resolution order is: exact player locale, configured language fallback, matching `default_locale`, another available locale with the same language, then the entry's `default`. The bundled dictionary contains the locale files published by Farmer's Delight 26.4; newly added locales are automatically merged into the server config. The shared Polymer resource pack generates a complete dictionary for every locale configured anywhere in the file and fills missing entries with the resolved fallback.

The same text-entry structure is used for achievement `title` and `description` under an advancement identifier such as `farmersdelight:main/root`.

Supported `send_to` values:
- `vanilla`: literal per-stack item names (including block-item names) and literal title/description components in advancement packets. Entity and particle dictionary entries cannot target this transport; vanilla has no generic language-dictionary packet for them. An old `send_to: ["vanilla"]` setting on those categories is ignored with a warning instead of invalidating the whole file.
- `polymer_pack`: generated language JSON inside the Polymer resource pack.
- `native`: the optional companion when registry compatibility is exact.
- `local_assets`: the companion when its local assets are available but raw registry passthrough is not safe.

The bundled translation file includes all 96 upstream item-name keys, 135 active block-name keys (the obsolete `hay_bed` language key is excluded), the registered rotten-tomato entity key, all three registered Farmer's Delight particle identifiers, and title/description pairs for all 21 visible Farmer's Delight advancements. Locale values are copied from the original 26.4 language JSON files wherever those keys exist; missing source translations are left to the configured fallback rather than invented. New entries and locale keys are merged additively when the server creates or reloads the translation config.

## Protocol limits and vanilla names

A vanilla client cannot receive an arbitrary server-side language dictionary. Consequently:
- Vanilla clients can display localized Farmer's Delight item names because the server writes a literal `ITEM_NAME` data component into the placeholder stack.
- Vanilla clients can display localized Farmer's Delight advancement titles and descriptions because the server sends literal components for those advancements.
- Block, entity and particle language entries are applied through the Polymer pack or client companion. A packless vanilla client has no general protocol field for those original mod-resource names.
- Original `minecraft:` item and block registry entries are not translation resources for this patch. Translation resource IDs must use the `farmersdelight` namespace, and the key validator accepts only `item.farmersdelight.*`, `block.farmersdelight.*`, `entity.farmersdelight.*`, `particle.farmersdelight.*` and `advancements.farmersdelight.*` for their matching categories. Vanilla component keys cannot be configured or replaced. Placeholder states keep their ordinary vanilla names unless an explicit Farmer's Delight item/block-item translation is sent as a literal item name.

## Reload behavior

Use `/fdpatch reload` to reload both JSON files, refresh online player states, and resend companion dictionaries. The config merge is additive: new registered resources are added on updates without replacing existing custom values. Polymer resource-pack language files are generated when the pack is built; after changing entries that target `polymer_pack`, restart the server (or trigger a fresh pack build) so the generated pack contains those edits.
