---
title: "Custom Shields"
sidebar_position: 5
---

A custom shield is a normal EcoItem with the vanilla **blocks_attacks** component, which lets any item **block attacks** when used: you set how much **damage it blocks**, from which **angles** and **damage types**, how much **durability** blocking costs, and its **sounds**. This page covers adding that blocking behaviour on top of a standard item.

## Quick start

1. Open `/plugins/EcoItems/items/` and create your shield's file, e.g. `ruby_shield.yml`.
2. Set up the `item:` section as you would for any item (see [How to Make an Item](how-to-make-an-item)).
3. Add the `minecraft:blocks_attacks` component.
4. Run `/ecoitems reload`.
5. Give yourself the shield with `/ecoitems give <player> ruby_shield`, hold right-click, and let a mob hit you from the front to confirm it blocks.

:::tip
Base the item on `shield` to keep its offhand equipping and banner support, or put `minecraft:blocks_attacks` on any other item (a sword, a book) to make it block too.
:::

## The structure of a shield

| Part | What it controls |
| --- | --- |
| **Item** | The base item, display, and recipe, identical to any EcoItem |
| **`minecraft:blocks_attacks`** | How blocking works: delay, damage blocked, durability cost, and sounds |
| **`minecraft:max_damage`** | Durability |
| **Blocking model** | An optional different look while raised (paid version) |

```yaml
# === Item: a normal EcoItem ===
item:
  item: shield
  name: "&cRuby Shield"
  texture: item/ruby_shield # Paid version; a flat sprite, see 3D shields below for a model
  blocking-texture: item/ruby_shield_blocking # Optional; the look while raised

  # === The blocking behaviour, as a vanilla component ===
  components:
    "minecraft:max_damage": 672 # Durability; vanilla shields have 336

    # Read here: https://minecraft.wiki/w/Data_component_format#blocks_attacks
    # Values shown are the vanilla shield's.
    "minecraft:blocks_attacks":
      block_delay_seconds: 0.25 # Optional; seconds held before it blocks, defaults to 0
      disable_cooldown_scale: 1.0 # Optional; scales how long axes disable it, defaults to 1
      damage_reductions: # Optional; how much damage is blocked
        - horizontal_blocking_angle: 90 # Optional; degrees from the front it blocks, defaults to 90
          base: 0 # Damage always blocked
          factor: 1 # Fraction of the damage blocked
      item_damage: # Optional; durability lost when blocking
        threshold: 3 # Hits below this much damage cost nothing
        base: 1
        factor: 1 # Durability lost = base + factor × damage, rounded down
      bypassed_by: "#minecraft:bypasses_shield" # Optional; damage types it can't block
      block_sound: "minecraft:item.shield.block" # Optional
      disabled_sound: "minecraft:item.shield.break" # Optional; played when an axe disables it
```

### Item

The `item:` section is the same as any other EcoItem; see [How to Make an Item](how-to-make-an-item). A shield is still a full EcoItem, so the top-level `effects:` and `conditions:` work too.

### Damage reductions

Each entry in `damage_reductions` blocks `base + factor × damage` of an incoming hit, capped at the hit's damage, when the attacker is within `horizontal_blocking_angle` degrees of where the player faces. Entries add together, so the vanilla `base: 0` and `factor: 1` block everything from the front.

An entry can also be limited to certain damage types with `type`. For example, a buckler that blocks half of melee damage but all projectiles:

```yaml
"minecraft:blocks_attacks":
  damage_reductions:
    - type: "#minecraft:is_projectile"
      base: 0
      factor: 1
    - type: "minecraft:player_attack"
      base: 0
      factor: 0.5
```

### Item damage

`item_damage` sets how much durability a blocked hit costs: nothing below `threshold` damage, otherwise `base + factor × damage`, rounded down. Set `factor: 0` for a flat cost per block.

### Blocking model

On the paid version, `blocking-texture` or `blocking-model` changes the shield's look while it's raised; see [Item States](item-types-item-states).

### 3D shields

`texture` always makes a flat sprite. For a shield shaped like the vanilla one, use a model for each pose:

```yaml
item:
  item: shield
  model: item/ruby_shield # In hand and in GUIs.
  blocking-model: item/ruby_shield_blocking # While raised.
```

The texture goes at `pack/assets/ecoitems/textures/item/ruby_shield.png`, with the same layout as vanilla's `textures/entity/shield_base_nopattern.png` (`textures/entity/shield/shield_base_nopattern.png` from 26.1). A larger texture, such as 128x128, works if it keeps that layout.

:::warning Vanilla shield textures need a model
A texture drawn over vanilla's shield texture is a layout for a 3D model, not a sprite. It looks scrambled if you use it as `texture`. Use it with the model below instead.
:::

Save this as `pack/assets/ecoitems/models/item/ruby_shield.json` and change the two texture paths to yours:

```json
{
  "gui_light": "front",
  "textures": {
    "0": "ecoitems:item/ruby_shield",
    "particle": "ecoitems:item/ruby_shield"
  },
  "elements": [
    {
      "name": "plate",
      "from": [2, -3, 9],
      "to": [14, 19, 10],
      "faces": {
        "north": { "uv": [3.5, 0.25, 6.5, 5.75], "texture": "#0" },
        "east": { "uv": [3.25, 0.25, 3.5, 5.75], "texture": "#0" },
        "south": { "uv": [0.25, 0.25, 3.25, 5.75], "texture": "#0" },
        "west": { "uv": [0, 0.25, 0.25, 5.75], "texture": "#0" },
        "up": { "uv": [0.25, 0, 3.25, 0.25], "texture": "#0" },
        "down": { "uv": [3.25, 0.25, 6.25, 0], "texture": "#0" }
      }
    },
    {
      "name": "handle",
      "from": [7, 5, 3],
      "to": [9, 11, 9],
      "faces": {
        "north": { "uv": [10, 1.5, 10.5, 3], "texture": "#0" },
        "east": { "uv": [8.5, 1.5, 10, 3], "texture": "#0" },
        "south": { "uv": [8, 1.5, 8.5, 3], "texture": "#0" },
        "west": { "uv": [6.5, 1.5, 8, 3], "texture": "#0" },
        "up": { "uv": [8, 0, 8.5, 1.5], "texture": "#0" },
        "down": { "uv": [8.5, 1.5, 9, 0], "texture": "#0" }
      }
    }
  ],
  "display": {
    "thirdperson_righthand": { "rotation": [0, 90, 0], "translation": [2, -2, 4], "scale": [1, 1, 1] },
    "thirdperson_lefthand": { "rotation": [0, 90, 0], "translation": [2, -2, 4], "scale": [1, 1, 1] },
    "firstperson_righthand": { "rotation": [0, 180, 5], "translation": [-0.9096, -9.0835, 0], "scale": [1.25, 1.25, 1.25] },
    "firstperson_lefthand": { "rotation": [0, 180, 5], "translation": [-0.8335, -9.0904, 0], "scale": [1.25, 1.25, 1.25] },
    "gui": { "rotation": [15, -25, -5], "translation": [-0.908, 0.27, -8.0753], "scale": [0.65, 0.65, 0.65] },
    "fixed": { "rotation": [0, 180, 0], "translation": [-0.1, 0.1, -0.6], "scale": [0.55, 0.55, 0.55] },
    "on_shelf": { "rotation": [0, 0, 0], "translation": [-0.2, 7.3, -2.5], "scale": [1.4, 1.4, 1.4] },
    "ground": { "rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.25, 0.25, 0.25] }
  }
}
```

Save this one as `ruby_shield_blocking.json` in the same folder, with `parent` set to the model above:

```json
{
  "parent": "ecoitems:item/ruby_shield",
  "display": {
    "thirdperson_righthand": { "rotation": [45, 155, 0], "translation": [0.3795, -2.1744, -0.1393], "scale": [1, 1, 1] },
    "thirdperson_lefthand": { "rotation": [45, 155, 0], "translation": [0.8786, -1.393, -0.4207], "scale": [1, 1, 1] },
    "firstperson_righthand": { "rotation": [0, 180, -5], "translation": [-4.1665, -5.8404, -1], "scale": [1.25, 1.25, 1.25] },
    "firstperson_lefthand": { "rotation": [0, 180, -5], "translation": [-4.0904, -5.8335, -1], "scale": [1.25, 1.25, 1.25] },
    "gui": { "rotation": [15, -25, -5], "translation": [-0.908, 0.27, -8.0753], "scale": [0.65, 0.65, 0.65] }
  }
}
```

:::tip Troubleshooting
- **Shield doesn't block?** Check the attacker is inside `horizontal_blocking_angle`, and that `block_delay_seconds` has passed since raising it.
- **Shield is flat or scrambled?** It uses `texture` where it needs a model; see [3D shields](#3d-shields).
- **Component rejected?** Check the console on reload; invalid fields are reported with the reason. `blocks_attacks` needs 1.21.5 or newer.
:::

<hr/>

## Where to go next

- **Weapons:** [Custom Weapons](item-types-weapons) for axes that disable shields with `disable_blocking_for_seconds`.
- **Item states:** [Item States](item-types-item-states) for the raised shield model.
- **Repairing:** [Repairable Items](item-types-repairing) to let players repair shields at an anvil.
