---
title: "Workstation Recipes"
sidebar_position: 4
---

An item's recipe goes in an `item.recipes` section. Set `type` in there to choose **where it's made**: a crafting table by default, or a furnace, smithing table, stonecutter, anvil, or brewing stand.

The recipe formats themselves are shared across eco plugins and documented in full on the [Recipes](https://hub.auxilor.io/wiki/eco/the-item-lookup-system-recipes) page. This page covers how EcoItems uses them.

## Quick start

1. Open your item's config in `/plugins/EcoItems/items/`.
2. Add a `recipes:` section inside `item:`.
3. Set `type:` and that workstation's ingredient keys (for a furnace, just `input`).
4. Run `/ecoitems reload`.
5. Put the ingredient into the workstation in-game and confirm your item comes out.

```yaml
item:
  item: iron_ingot
  name: "&bPurified Iron"
  recipes:
    type: furnace
    input: raw_iron
    experience: 0.7
    cook-time: 200
```

:::tip
An item still only has **one** recipe. Setting `type` changes where that recipe is made, it doesn't add a second one.
:::

## The workstations

Everything goes in the item's `item.recipes` section, and the result is always the item itself. Ingredients are [Item Lookup](https://hub.auxilor.io/wiki/eco/the-item-lookup-system-the-item-lookup-system) strings, so EcoItems, other eco plugins, and vanilla items all work.

| `type` | Ingredient keys | Extra keys |
| --- | --- | --- |
| `crafting_table` *(default)* | `recipe` (9 slots) | `shapeless` |
| `furnace` | `input` | `experience`, `cook-time`, `required-fuel` |
| `blast_furnace` | `input` | `experience`, `cook-time`, `required-fuel` |
| `smoker` | `input` | `experience`, `cook-time`, `required-fuel` |
| `campfire` | `input` | `experience`, `cook-time` |
| `stonecutter` | `input` | |
| `smithing_table` | `template`, `base`, `addition` | |
| `anvil` | `base`, `material` *(optional)* | `repair-cost` |
| `brewing_stand` | `base`, `ingredient` | `brew-time`, `fuel-cost`, `required-fuel` |

`give-amount` and `permission` work on every type. What each key does is covered on the [Recipes](https://hub.auxilor.io/wiki/eco/the-item-lookup-system-recipes) page.

```yaml
# Crafting table: the default, so type can be left out.
item:
  recipes:
    type: crafting_table
    shapeless: false # Optional. Defaults to false.
    permission: ecoitems.craft.mithril_sword # Optional.
    give-amount: 1 # Optional. Defaults to 1.
    recipe: # Read left to right, top to bottom; "" is an empty slot.
      - ""
      - ecoitems:mithril 2
      - ""
      - ""
      - ecoitems:mithril 2
      - ""
      - ""
      - stick
      - ""
```

```yaml
# Furnace, blast furnace, smoker, or campfire.
item:
  recipes:
    type: blast_furnace
    input: raw_iron
    experience: 0.7 # Optional. XP dropped, defaults to 0.
    cook-time: 100 # Optional. In ticks, defaults to the vanilla speed.
```

```yaml
# Stonecutter.
item:
  recipes:
    type: stonecutter
    input: ecoitems:marble_block
```

```yaml
# Smithing table: all three slots are required.
item:
  recipes:
    type: smithing_table
    template: netherite_upgrade_smithing_template
    base: diamond_sword
    addition: ecoitems:mithril
```

```yaml
# Anvil: material is optional.
item:
  recipes:
    type: anvil
    base: diamond_sword
    material: ecoitems:mithril # Optional.
    repair-cost: 5 # Optional. In levels, defaults to 1.
```

```yaml
# Brewing stand.
item:
  recipes:
    type: brewing_stand
    base: potion
    ingredient: ecoitems:mithril
    brew-time: 400 # Optional. In ticks, defaults to 400.
    fuel-cost: 2 # Optional. Fuel used per brew.
    required-fuel: magma_cream # Optional. The only fuel this recipe brews with.
```

Custom brews use no fuel unless eco's `custom-brewing-uses-fuel` option is on, or the recipe sets `fuel-cost` or `required-fuel`. `fuel-cost` comes out of the stand's fuel level (one blaze powder gives 20). With `required-fuel`, only that item works in the fuel slot, and `fuel-cost` of them (1 by default) are used per brew. A `fuel-cost` of 0 turns fuel off, so the recipe brews with any fuel or none, even with `required-fuel` set. On furnaces, `required-fuel` stops the recipe smelting with any other fuel.

## Permissions

`permission` stops players without that node from taking the item out of the workstation:

```yaml
item:
  recipes:
    type: furnace
    input: raw_iron
    permission: ecoitems.craft.purified_iron
```

:::warning Campfires ignore permissions
A campfire drops its result on the ground rather than into a result slot, so there is no way to tell who it belongs to. `permission` has no effect on a `campfire` recipe.
:::

:::info Hoppers
Permissions apply to players. A hopper pulling an item out of a furnace or brewing stand isn't a player, so it isn't checked.
:::

:::tip Troubleshooting
- **Recipe not working?** Check the console on reload; a bad ingredient lookup skips the whole recipe and logs a warning.
- **Nothing happens at the workstation?** Check `type` is spelled as in the table above; an unknown value is logged and skipped.
- **Wrong workstation?** Villager trading and grindstones are [EcoCrafting](https://hub.auxilor.io/wiki/ecocrafting/how-to-make-a-recipe) features, not EcoItems ones.
:::

<hr/>

## Where to go next

- **Recipe formats:** [Recipes](https://hub.auxilor.io/wiki/eco/the-item-lookup-system-recipes) for the full reference on every workstation and option.
- **Make an item:** [How to Make an Item](how-to-make-an-item) for everything else in the `item:` section.
