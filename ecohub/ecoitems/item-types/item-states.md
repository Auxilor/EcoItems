---
title: "Item States"
sidebar_position: 9
---

Some items change their model depending on what's happening: **bows draw**, **crossbows charge**, **shields block**, **fishing rods cast**, and **elytra break**. EcoItems generates the vanilla item definition trees for all of these from simple config keys. This page covers the state keys, custom tridents, writing raw definitions, and the built-in 2D player heads.

:::info
Item state models are part of the resource pack system, which requires the paid version of EcoItems.
:::

## State keys

Every key goes under `item:`, next to your base `texture` or `model`. Each state accepts a `-model` or `-models` form (locations under `models/`), or a `-texture` or `-textures` form (generates simple models, honouring `texture-parent`):

| Key | What it does | For |
| --- | --- | --- |
| `pulling-models` / `-textures` (list) | Draw stages while using; first entry is stage 0 | Bows, crossbows |
| `charged-model` / `-texture` | Loaded with an arrow | Crossbows |
| `firework-model` / `-texture` | Loaded with a firework | Crossbows |
| `blocking-model` / `-texture` | While raised | Shields |
| `cast-model` / `-texture` | While the bobber is out | Fishing rods |
| `broken-model` / `-texture` | Out of durability | Elytra |
| `damaged-models` / `-textures` (list) | Progressive damage tiers, evenly spread | Anything with durability |
| `throwing-model` / `-texture` | The model once thrown | Tridents (see below) |

```yaml
# items/my_bow.yml
item:
  item: bow
  model: item/my_bow
  pulling-models:
    - item/my_bow_pulling_0
    - item/my_bow_pulling_1
    - item/my_bow_pulling_2
```

The generated trees match the vanilla items exactly (same thresholds and properties), so custom bows feel identical to vanilla ones.

## Custom tridents

Any trident-material item is throwable. Give it a `throwing-model` (or `-texture`) and a thrown trident shows that model in flight and while stuck in the ground. Picking it up gives back the normal item:

```yaml
# items/my_trident.yml
item:
  item: trident
  texture: item/my_trident # A flat sprite, in hand and in GUIs.
  throwing-model: item/my_trident_3d # Once thrown.
```

The model points along the direction the trident flies: build it upright, with the top of the model as the tip.

:::info
The throwing model needs Paper. On Spigot, thrown tridents look like the vanilla trident.
:::

### A 3D trident in hand

`texture` always makes a flat sprite. Vanilla tridents show a sprite in GUIs and a 3D model in hand, and a custom trident needs a `definition` to do the same:

```yaml
# items/my_trident.yml
item:
  item: trident
  texture: item/my_trident # The sprite.
  throwing-model: item/my_trident_3d # Once thrown.
  definition:
    type: "minecraft:select"
    property: "minecraft:display_context"
    cases:
      - when: [ gui, ground, fixed, on_shelf ] # Remove on_shelf on 1.21.8.
        model: { type: "minecraft:model", model: "ecoitems:item/my_trident" }
    fallback:
      type: "minecraft:condition"
      property: "minecraft:using_item"
      on_false: { type: "minecraft:model", model: "ecoitems:item/my_trident_3d" } # In hand.
      on_true: { type: "minecraft:model", model: "ecoitems:item/my_trident_3d_throwing" } # Winding up.
```

This uses two textures and two models:

| File in `pack/assets/ecoitems/` | What it is |
| --- | --- |
| `textures/item/my_trident.png` | The sprite |
| `textures/item/my_trident_3d.png` | The 3D texture, with the same layout as vanilla's `textures/entity/trident.png` (`textures/entity/trident/trident.png` from 26.1) |
| `models/item/my_trident_3d.json` | The 3D model, held like a vanilla trident |
| `models/item/my_trident_3d_throwing.json` | The same model, in the wind-up pose |

:::warning Vanilla trident textures need a model
A texture drawn over vanilla's trident texture is a layout for a 3D model, not a sprite. It looks scrambled if you use it as `texture` or `throwing-texture`. Use it with the model below instead.
:::

This model has the shape of the vanilla trident. Save it as `my_trident_3d.json` and change the two texture paths to yours:

```json
{
  "gui_light": "front",
  "textures": {
    "0": "ecoitems:item/my_trident_3d",
    "particle": "ecoitems:item/my_trident"
  },
  "elements": [
    {
      "name": "pole",
      "from": [7.5, -16, 7.5],
      "to": [8.5, 9, 8.5],
      "faces": {
        "north": { "uv": [1.5, 3.5, 2, 16], "texture": "#0" },
        "east": { "uv": [1, 3.5, 1.5, 16], "texture": "#0" },
        "south": { "uv": [0.5, 3.5, 1, 16], "texture": "#0" },
        "west": { "uv": [0, 3.5, 0.5, 16], "texture": "#0" },
        "up": { "uv": [0.5, 3, 1, 3.5], "texture": "#0" },
        "down": { "uv": [1, 3.5, 1.5, 3], "texture": "#0" }
      }
    },
    {
      "name": "base",
      "from": [6.5, 9, 7.5],
      "to": [9.5, 11, 8.5],
      "faces": {
        "north": { "uv": [4.5, 0.5, 6, 1.5], "texture": "#0" },
        "east": { "uv": [4, 0.5, 4.5, 1.5], "texture": "#0" },
        "south": { "uv": [2.5, 0.5, 4, 1.5], "texture": "#0" },
        "west": { "uv": [2, 0.5, 2.5, 1.5], "texture": "#0" },
        "up": { "uv": [2.5, 0, 4, 0.5], "texture": "#0" },
        "down": { "uv": [4, 0.5, 5.5, 0], "texture": "#0" }
      }
    },
    {
      "name": "left_spike",
      "from": [5.5, 10, 7.5],
      "to": [6.5, 14, 8.5],
      "faces": {
        "north": { "uv": [3.5, 2, 4, 4], "texture": "#0" },
        "east": { "uv": [3, 2, 3.5, 4], "texture": "#0" },
        "south": { "uv": [2.5, 2, 3, 4], "texture": "#0" },
        "west": { "uv": [2, 2, 2.5, 4], "texture": "#0" },
        "up": { "uv": [2.5, 1.5, 3, 2], "texture": "#0" },
        "down": { "uv": [3, 2, 3.5, 1.5], "texture": "#0" }
      }
    },
    {
      "name": "middle_spike",
      "from": [7.5, 11, 7.5],
      "to": [8.5, 15, 8.5],
      "faces": {
        "north": { "uv": [1.5, 0.5, 2, 2.5], "texture": "#0" },
        "east": { "uv": [1, 0.5, 1.5, 2.5], "texture": "#0" },
        "south": { "uv": [0.5, 0.5, 1, 2.5], "texture": "#0" },
        "west": { "uv": [0, 0.5, 0.5, 2.5], "texture": "#0" },
        "up": { "uv": [0.5, 0, 1, 0.5], "texture": "#0" },
        "down": { "uv": [1, 0.5, 1.5, 0], "texture": "#0" }
      }
    },
    {
      "name": "right_spike",
      "from": [9.5, 10, 7.5],
      "to": [10.5, 14, 8.5],
      "faces": {
        "north": { "uv": [4, 2, 3.5, 4], "texture": "#0" },
        "east": { "uv": [2.5, 2, 2, 4], "texture": "#0" },
        "south": { "uv": [3, 2, 2.5, 4], "texture": "#0" },
        "west": { "uv": [3.5, 2, 3, 4], "texture": "#0" },
        "up": { "uv": [3, 1.5, 2.5, 2], "texture": "#0" },
        "down": { "uv": [3.5, 2, 3, 1.5], "texture": "#0" }
      }
    }
  ],
  "display": {
    "thirdperson_righthand": { "rotation": [0, 60, 0], "translation": [0.0718, 6, 0.9282], "scale": [1, 1, 1] },
    "thirdperson_lefthand": { "rotation": [0, 60, 0], "translation": [0.0718, 6, 1.0718], "scale": [1, 1, 1] },
    "firstperson_righthand": { "rotation": [0, -90, 25], "translation": [5, 3.6497, -1.6017], "scale": [1, 1, 1] },
    "firstperson_lefthand": { "rotation": [0, 90, -25], "translation": [5, 3.6497, -1.6017], "scale": [1, 1, 1] },
    "gui": { "rotation": [15, -25, -5], "translation": [-1.062, -1.5878, -8.6475], "scale": [0.65, 0.65, 0.65] },
    "fixed": { "rotation": [0, 180, 0], "translation": [2, -1.5, -1], "scale": [0.5, 0.5, 0.5] },
    "ground": { "rotation": [0, 0, 0], "translation": [2, 1.25, 0], "scale": [0.25, 0.25, 0.25] }
  }
}
```

Save this one as `my_trident_3d_throwing.json`, with `parent` set to the model above:

```json
{
  "parent": "ecoitems:item/my_trident_3d",
  "display": {
    "thirdperson_righthand": { "rotation": [0, 90, 180], "translation": [0, -6, 1], "scale": [1, 1, 1] },
    "thirdperson_lefthand": { "rotation": [0, 90, 180], "translation": [0, -6, 1], "scale": [1, 1, 1] },
    "firstperson_righthand": { "rotation": [0, -90, 25], "translation": [5, 3.6497, -1.6017], "scale": [1, 1, 1] },
    "firstperson_lefthand": { "rotation": [0, 90, -25], "translation": [5, 3.6497, -1.6017], "scale": [1, 1, 1] },
    "gui": { "rotation": [15, -25, -5], "translation": [-1.062, -1.5878, -8.6475], "scale": [0.65, 0.65, 0.65] },
    "fixed": { "rotation": [0, 180, 0], "translation": [2, -1.5, -1], "scale": [0.5, 0.5, 0.5] },
    "ground": { "rotation": [0, 0, 0], "translation": [2, 1.25, 0], "scale": [0.25, 0.25, 0.25] }
  }
}
```

## The raw definition escape hatch

For anything the state keys don't cover (display context switching, composite layering, time-based models, `has_component` conditions), write the vanilla [item definition format](https://minecraft.wiki/w/Items_model_definition) directly. It's passed through verbatim, exactly like `item.components`, so every present and future node type works:

```yaml
item:
  item: paper
  definition:
    type: "minecraft:condition"
    property: "minecraft:using_item"
    on_false: { type: "minecraft:model", model: "ecoitems:item/spyglass_idle" }
    on_true: { type: "minecraft:model", model: "ecoitems:item/spyglass_zoom" }
```

`definition` wins over all state keys. Model references inside it must be fully namespaced (`ecoitems:item/...`), and the files they point at should exist in your pack folder, because raw trees aren't validated.

## 2D player heads

EcoItems ships two ready-made item models that render any player head's skin as a flat 2D icon, with no config needed:

```text
/give @s player_head[item_model="ecoitems:2d_player_head",profile={name:"Notch"}]
/give @s player_head[item_model="ecoitems:2d_player_head_large",profile={name:"Notch"}]
```

These suit GUIs, leaderboards, and trophies. To bake one into an item, set the `minecraft:item_model` and `minecraft:profile` components; see `items/examples/_example_2d_head.yml`.

:::caution Raw definitions with `special` nodes
If you write your own `special` head node in a raw `definition`, copy the `transformation` block from the built-in `ecoitems:2d_player_head` definition. 26.x clients read the skull's centring and flip from it, and without it heads render upside down and offset. Older clients ignore the field.
:::

<hr/>

## Where to go next

- **The base item:** [How to Make an Item](how-to-make-an-item) for textures, models, and components.
- **Armor and elytra:** [Custom Armor](item-types-armor) for wearable items, including elytra.
- **Your own models:** [Resource Packs](resource-packs) for where model files go in the pack folder.
