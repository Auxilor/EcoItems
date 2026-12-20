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
# Items/my_bow.yml.
item:
  item: bow
  model: item/my_bow
  pulling-models:
    - item/my_bow_pulling_0
    - item/my_bow_pulling_1
    - item/my_bow_pulling_2
```

The generated trees match the vanilla items exactly (same thresholds and properties), so custom bows feel identical to vanilla ones.

## Hand textures

`hand-texture` gives an item a different look while it's held. `texture` is still used everywhere else:

```yaml
# Items/my_trident.yml.
item:
  item: trident
  texture: item/my_trident # In GUIs, on the ground and in item frames.
  hand-texture: item/my_trident_3d # In hand and thrown.
```

| Base item | What you get | How to draw it |
| --- | --- | --- |
| `trident` | A 3D trident, also while throwing and once thrown | Like vanilla's `entity/trident` texture |
| `shield` | A 3D shield, also while blocking | Like vanilla's `entity/shield_base_nopattern` texture |
| Any spear | A long, flat sprite | Like vanilla's `item/iron_spear_in_hand` texture, 32x32 |
| Anything else | A flat sprite | Like any item texture |

Tridents and shields can leave out `texture` to be 3D in GUIs too, like the vanilla shield.

## Custom tridents

Any trident-material item is throwable. The easiest way to make one is with a [hand texture](#hand-textures), which also covers the thrown trident. To use your own model instead, set a `throwing-model` (or `-texture`), and a thrown trident shows that model in flight and while stuck in the ground. Picking it up gives back the normal item:

```yaml
# Items/my_trident.yml.
item:
  item: trident
  texture: item/my_trident # A flat sprite, in hand and in GUIs.
  throwing-model: item/my_trident_3d # Once thrown.
```

The model points along the direction the trident flies: build it upright, with the top of the model as the tip.

:::info
The throwing model needs Paper. On Spigot, thrown tridents look like the vanilla trident.
:::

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
