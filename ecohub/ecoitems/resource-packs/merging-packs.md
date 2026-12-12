---
title: "Merging Other Packs"
sidebar_position: 4
---

Large servers usually have several plugins that need a resource pack, such as MythicMobs model packs, CustomNameplates, or hand-made map packs. Since a client can only comfortably use one server pack, EcoItems can **merge** them all into the pack it generates and delivers. This page covers importing packs, automatic imports from model plugins, how merge priority works, and integrating shader-based packs.

## How to use it

Put resource packs in `plugins/EcoItems/pack/imports/`, as `.zip` files or plain folders, and run `/ecoitems reload`. Their contents are merged into the EcoItems pack and delivered to players.

Wrapper folders inside zips are handled automatically (a zip containing `MyPack/assets/...` works), as is a zip containing several packs. macOS and Windows junk files (`.DS_Store`, `__MACOSX`, `Thumbs.db`) are ignored.

## Model plugins

EcoItems imports the packs that ModelEngine and BetterModel generate by itself, so there is nothing to copy or link into `pack/imports/`. When either plugin regenerates its pack (on startup, `/meg reload` or `/bm reload`), EcoItems rebuilds its own pack and sends it to online players if `send-on-reload` is on. A reload that changes nothing in the model pack does not trigger a rebuild.

| Plugin | Where the pack is read from |
| --- | --- |
| ModelEngine | `plugins/ModelEngine/resource pack/` (or `resource pack.zip`) |
| BetterModel | The pack BetterModel builds, with any `pack-type`, including `none` |

Turn either import off in `pack.yml`, for example when you deliver that plugin's pack another way:

```yaml
compatibility:
  # Import the resource pack ModelEngine generates.
  import-modelengine: true

  # Import the resource pack BetterModel generates.
  import-bettermodel: true
```

:::tip Already linked by hand
If the model plugin's pack folder or zip is already in `pack/imports/` (for example as a symlink), EcoItems skips its automatic import so the pack is not added twice.
:::

## Merge order and priority

- Model plugin packs load first, then the packs in `pack/imports/`, so a pack you place there wins over a model plugin's pack.
- Imports are the lowest-priority layer: anything EcoItems generates (item models, fonts, HUD fonts, sounds) and anything you put in the [`pack/` folder](resource-packs#the-pack-folder) (itself a vanilla-structured pack) wins on collision.
- Between imports, packs load in **name order** and later packs win, so prefix names like `10_mythicmobs.zip` and `20_nameplates.zip` to control priority. Overrides are logged.

Some files are **merged instead of replaced**, so packs cooperate rather than fight:

| File | Merge behavior |
| --- | --- |
| `assets/*/font/*.json` | Font providers combined (later pack's win per character) |
| `assets/*/sounds.json` | Sound events combined (later pack wins per event) |
| `assets/*/lang/*.json` | Translation keys combined (later pack wins per key) |
| `assets/*/atlases/*.json` | Atlas sources concatenated |

Imported `pack.mcmeta` files aren't copied, but their **overlay entries** carry over into the final pack.mcmeta, so version-dependent packs keep working.

## Glyph collision safety

Imported packs often define their own font characters in the same private-use unicode ranges EcoItems assigns [glyphs](how-to-make-a-glyph) from (packs made for other custom item plugins in particular). EcoItems reads every character the imported fonts define and assigns its own glyphs **around** them, so new glyphs never collide. If a glyph was assigned *before* the import was added (or uses an explicit `char:`) and now collides, you'll get a console warning. The imported pack's character wins in that case, and the warning tells you how to reassign the glyph.

## Things to know

- If you use [animated glyphs](how-to-make-a-glyph#animated-glyphs), EcoItems overrides the vanilla text core shaders. An imported pack that also ships text shaders (some nameplate and text effect packs do) will have those replaced, and you'll get a console warning when this happens.
- Imported packs are included as-is; EcoItems doesn't rewrite their custom model data or item definitions. Plugins that reference their own pack's assets keep working because paths are preserved.

## Integrating shader-based packs

Some plugins ship whole resource packs (shader UIs, nameplates, custom menus) that expect to control shared files. To use one with EcoItems:

1. Drop the pack's `.zip` (or folder) into `plugins/EcoItems/pack/imports/`.
2. If the pack ships its own **text shaders**, disable EcoItems' own in `pack.yml` so they win (animated glyphs stop animating):

```yaml
compatibility:
  glyph-shaders: false
```

3. If EcoItems' default example assets conflict, turn them off too, so deleted files stay deleted instead of being re-shipped on updates:

```yaml
compatibility:
  default-assets: false
```

4. Run `/ecoitems reload`. The imported pack merges in as the lowest layer, with fonts, sounds, languages and atlases merged rather than replaced.

<hr/>

## Where to go next

- **The pack folder:** [Resource Packs](resource-packs#the-pack-folder) for the layer your own assets live in.
- **Animated glyphs:** [Animated Glyphs](how-to-make-a-glyph#animated-glyphs) for the text shaders that can conflict with imports.
- **Every option:** [Pack Configuration](resource-packs-configuration) for the `compatibility` section of `pack.yml`.
