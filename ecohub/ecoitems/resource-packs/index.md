---
title: "Resource Packs"
sidebar_position: 1
---

The paid version of EcoItems can give items custom textures and models, build them into a resource pack, and deliver that pack to players automatically. The free version has no pack system; items without textures work identically in both.

The pack is rebuilt on every `/ecoitems reload`, so adding a texture is: drop in a `.png`, point the item at it, reload.

The paid version ships example content with its textures and models in the `pack/` folder: textured tools, furniture, mob armor, and paintings in `items/examples/`, plus the Blocks Expansion and Donuts sets in `items/defaults/`. Give one a try with `/ecoitems give <you> amethyst_pickaxe`. Delete the item configs if you don't want them; deleting the whole `pack/` folder restores the default assets on the next reload.

## Giving an item a texture

1. Put your texture at `plugins/EcoItems/pack/assets/ecoitems/textures/item/<name>.png` (subfolders work).
2. Reference it from the item config:

```yaml
item:
  item: iron_sword hide_attributes
  texture: item/mithril_sword # pack/assets/ecoitems/textures/item/mithril_sword.png
```

3. Run `/ecoitems reload`. The pack is rebuilt and re-sent to online players.

References are `[namespace:]path`, with no file extension, the path relative to `textures/`, and the namespace defaulting to `ecoitems`. Keep item textures under `textures/item/` (or `textures/block/`) so the block atlas stitches them; a console warning fires otherwise. EcoItems generates a simple model for the texture unless you put your own model JSON at the same path under `models/` (e.g. `pack/assets/ecoitems/models/item/mithril_sword.json`).

Flat textures render like a vanilla item. For handheld items (swords, tools) that should render at the classic angle in hand, set the model parent:

```yaml
  texture: item/mithril_sword
  texture-parent: handheld # generated (default), handheld, or any model key
```

## Using your own models

If you have a full model JSON (from Blockbench or similar), use `model` instead of `texture`:

```yaml
item:
  model: item/mithril_sword # pack/assets/ecoitems/models/item/mithril_sword.json
```

Model references use the same `[namespace:]path` form, relative to `models/`. Any textures your model references live at their normal vanilla paths under `pack/assets/`. You can also reference a model from another namespace directly, e.g. `model: "somepack:item/thing"`. `minecraft:`-namespaced references pass through without a file check.

The texture paths inside the model JSON are read by the client, not by EcoItems, so each one must name the namespace its PNG lives in. For a model at `pack/assets/ecoitems/models/item/mithril_sword.json` with its texture at `pack/assets/ecoitems/textures/item/mithril_sword.png`:

```json
"textures": {
  "0": "ecoitems:item/mithril_sword",
  "particle": "ecoitems:item/mithril_sword"
}
```

:::warning Blockbench texture paths
Blockbench exports texture paths with no namespace, such as `"0": "mithril_sword"` or `"0": "item/mithril_sword"`. A path with no namespace is read as `minecraft:`, so the client cannot find your PNG and the item renders purple and black. EcoItems does not check these paths, so no console warning fires. Open the exported JSON and add the namespace to every texture path.
:::

:::tip Troubleshooting
- **Purple and black item:** a texture path in the model is wrong. Check the namespace and that the PNG is at `pack/assets/<namespace>/textures/<path>.png`.
- **Wrong texture on the item:** a model JSON with the same path as your texture replaces the model EcoItems generates. For `texture: item/mithril_sword`, check for `models/item/mithril_sword.json` and delete it, or use it on purpose with `model:`.
- **Trident or shield looks scrambled:** its texture is laid out for a 3D model. See [Custom tridents](item-types-item-states#custom-tridents) and [3D shields](item-types-shields#3d-shields).
- **Item shows its base material:** the model is not applied. Check that you run the paid version, that `pack.yml` has `enabled: true`, and that the item uses `model:`, not `texture:`.
:::

## The pack folder

`plugins/EcoItems/pack/` **is** a resource pack: the folder is structured exactly like a pack you'd distribute by hand, and everything in it is copied into the generated pack as-is. If you know vanilla resource packs, you already know this folder: you can copy files straight in from any pack.

| Path | Purpose |
| --- | --- |
| `pack/assets/ecoitems/textures/` | Textures - items under `textures/item/`, [glyphs](how-to-make-a-glyph) under `textures/glyph/` |
| `pack/assets/ecoitems/models/` | Custom item models (`.json`), referenced by `model:` |
| `pack/assets/ecoitems/sounds/` | [Custom sound](how-to-make-a-sound) files (`.ogg`) |
| `pack/assets/...` | Fonts, lang files, equipment assets, shaders, vanilla overrides - anything, at its natural vanilla path |
| `pack/pack.png` | Optional icon override for the pack |
| `pack/pack.mcmeta` | Optional; only its `overlays` entries are used (description and formats are always generated) |
| `pack/imports/` | External packs (zips or folders) to [merge](resource-packs-merging-packs) |

The built pack is written to `plugins/EcoItems/pack.zip`. Where your files collide with generated or imported content, mergeable files (fonts, `sounds.json`, lang files, atlases) are merged instead of clobbered; everything else from the pack folder wins, so you can always override what EcoItems generates.

:::info Migrating from older versions
Older versions used special `pack/textures/`, `pack/models/`, `pack/glyphs/`, `pack/sounds/`, and `pack/lang/` folders. If any of those still exist, a console warning tells you to move their files into the matching locations under `pack/assets/`.
:::

## How it works

EcoItems uses the modern `minecraft:item_model` component rather than CustomModelData: every textured item gets an item model definition at `assets/ecoitems/items/<id>.json` in the pack, and the component is set on the item automatically. One pack covers all supported versions (1.21.8+).

<hr/>

## Where to go next

- **Delivery:** [Delivery Modes](resource-packs-delivery-modes) covers how the pack reaches players.
- **Configuration:** [Pack Configuration](resource-packs-configuration) lists every `pack.yml` option.
- **Self-hosting:** [Packhost](resource-packs-packhost) explains running your own pack host.
