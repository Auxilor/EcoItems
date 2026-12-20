---
title: "How to Make an Item"
sidebar_position: 1
---

An EcoItem is a custom item defined in its own config file: you set its **display**, its **components**, its **recipe**, and the **effects** it runs while held or worn. This page covers making one from scratch.

## Quick start

1. Open the `/plugins/EcoItems/items/` folder.
2. Copy `_example.yml` and rename it to your item's ID, e.g. `mithril_sword.yml`.
3. Edit the `item:` section to set the base item, display name, and lore.
4. Set the `slot:` and any `effects:` you want.
5. Run `/ecoitems reload`.
6. Give yourself the item with `/ecoitems give <you> mithril_sword` and confirm it appears with your display name and lore.

:::tip
`_example.yml` is included as a reference and is **never loaded**, so copy or rename it to make a real item. You can also organise items into subfolders inside `items/`, and they'll still load.
:::

## Naming and IDs

The file name without `.yml` is the item's ID. That ID is what you use in commands and in the [Item Lookup System](https://hub.auxilor.io/wiki/eco/the-item-lookup-system-the-item-lookup-system), so `mithril_sword.yml` has the ID `mithril_sword`.

:::warning ID rules
IDs may only contain lowercase letters, numbers, and underscores (a-z, 0-9, _). No spaces, capitals, or hyphens, or the item will not load.
:::

## The structure of an item

| Part | What it controls |
| --- | --- |
| **Item** | The base item, display name, lore, components, and crafting recipe |
| **Slot and rarity** | The slot the item works in and its rarity |
| **Effects** | The effects and conditions that run while the item is active |

```yaml
# === Item: what the player gets ===
item:
  item: iron_sword hide_attributes # The base item: https://hub.auxilor.io/wiki/eco/the-item-lookup-system-the-item-lookup-system
  name: "<g:#f953c6>Mithril Sword</g:#b91d73>" # The item name (the item_name component).
  lore: # The item lore, one entry per line.
    - "&7Damage: &c12❤"
    - "&7Attack Speed: &c1.5"
    - ""
    - "<g:#f953c6>MITHRIL BONUS</g:#b91d73>"
    - "&8» &#f953c6Deal 50% more damage in the nether"
  components: # Optional. Vanilla item components: https://minecraft.wiki/w/Data_component_format
    "minecraft:attribute_modifiers":
      - type: "minecraft:attack_damage"
        id: "ecoitems:damage"
        amount: 11
        operation: "add_value"
        slot: "mainhand"
  recipes: # How the item is made.
    type: crafting_table # Optional. Where it's made, defaults to crafting_table.
    permission: ecoitems.craft.custom_item # Optional. Permission required to craft the item.
    shapeless: false # Optional. Whether the recipe is shapeless, defaults to false.
    give-amount: 1 # Optional. How many items the recipe gives, defaults to 1.
    recipe: # The recipe: https://hub.auxilor.io/wiki/eco/the-item-lookup-system-the-item-lookup-system/recipes
      - ""
      - ecoitems:mithril 2
      - ""
      - ""
      - ecoitems:mithril 2
      - ""
      - ""
      - stick
      - ""

# === Behaviour: where it works ===
slot: mainhand # The slot the item must be in to activate. Defaults to mainhand.
rarity: rare # Optional. The item rarity from the rarities folder.
repair-items: # Optional. Items that repair it at an anvil, custom items included.
  - ecoitems:mithril
keep-when-broken: false # Optional, paid version. Stays broken at 1 durability instead of breaking.

# === Effects: what it does ===
effects:
  - id: damage_multiplier # The effect to run.
    args:
      multiplier: 1.5
    triggers:
      - melee_attack # When the effect fires.
conditions:
  - id: in_world # A condition that must hold for the effects to run.
    args:
      world: world_the_nether
```

### Item

The `item:` section defines the base item players receive and how it's crafted. The base item is an [Item Lookup](https://hub.auxilor.io/wiki/eco/the-item-lookup-system-the-item-lookup-system) string, so modifiers like `hide_attributes`, `glint`, `unbreakable`, and `max_damage:4096` all work inline.

:::tip
EcoItems supports both shaped and shapeless recipes. See [Recipes](https://hub.auxilor.io/wiki/eco/the-item-lookup-system-the-item-lookup-system/recipes) for the full format.
:::

:::tip Other workstations
A `recipe` is crafted at a crafting table by default. Add `type:` to make the item at a furnace, smithing table, stonecutter, anvil, or brewing stand instead; see [Workstation Recipes](workstation-recipes).
:::

:::tip
Lore supports MiniMessage, including sprites such as `<sprite:items:item/diamond>` on 1.21.9 and newer. See [Text Formatting](https://hub.auxilor.io/wiki/eco/text-formatting).
:::

### Components

`item.components` lets you set **any vanilla item component** on the item, using the same structure as vanilla commands. See the [Data component format](https://minecraft.wiki/w/Data_component_format) for every component and its fields. This is how you set combat stats, food behaviour, tool rules, cooldowns, equippability, and anything else the game itself supports:

```yaml
item:
  components:
    max_stack_size: 1
    use_cooldown:
      seconds: 2.5
    attribute_modifiers:
      - type: "minecraft:attack_damage"
        id: "ecoitems:damage"
        amount: 11 # On top of the player's base 1 damage, so 12 total.
        operation: "add_value"
        slot: "mainhand"
```

Component keys without a namespace are treated as `minecraft:` components, so no quoting is needed; write `"somemod:component"` in quotes for anything namespaced. Invalid components are skipped with a warning in the console telling you what's wrong.

`minecraft:attribute_modifiers` merges with the base item's own modifiers instead of replacing them: a modifier you configure takes over that attribute in that slot, and every attribute you say nothing about keeps the base item's value. So setting attack damage on an `iron_sword` keeps the sword's attack speed.

:::tip Names
`item.name` is shorthand for the `minecraft:item_name` component, the modern way to name items (no italics, no anvil-rename look). The older `item.display-name` still works and sets a custom name through the display system instead, which supports placeholders that update per-player. An item renamed in an anvil, or given a `name:` in an item lookup (for example `ecoitems:my_item name:"&cShop Sword"` in a menu), keeps that name instead of the `display-name`.
:::

:::info Migrating from older versions
The old `base-damage`, `base-attack-speed`, and `base-attack-range` options have been replaced by `minecraft:attribute_modifiers` (as above). They still work (they're converted into the matching modifiers, with a deprecation warning in the console), but the component is the format to write new items in. `effective-durability` has been replaced by `max_damage:<amount>` on the base item lookup. The old `food:` and `tool:` sections are now the `minecraft:food`, `minecraft:consumable`, and `minecraft:tool` components; see [Custom Foods](item-types-foods) and [Custom Tools](item-types-tools). Older configs may also have a crafting recipe directly under `item:`, with `item.recipe`, `item.crafting-permission`, `item.shapeless` and `item.recipe-give-amount`. This still works for crafting tables when there is no `item.recipes` section, and `item.craftable: false` still turns either recipe off.
:::

### Texture (paid version)

Give the item a custom texture with `item.texture`, pointing at a `.png` under `plugins/EcoItems/pack/assets/ecoitems/textures/item/`. The path is relative to `textures/`, without the extension. The resource pack is generated and delivered automatically; see [Resource Packs](resource-packs).

```yaml
item:
  texture: item/mithril_sword # Pack/assets/ecoitems/textures/item/mithril_sword.png.
```

### Slot and rarity

`slot` accepts `mainhand`, `offhand`, `hands`, `helmet`, `chestplate`, `leggings`, `boots`, `armor`, `any`, a number from 0-40 for an exact slot, or a list like `"9, 10, 11, mainhand"`. `rarity` is optional and references a rarity from the `rarities/` folder.

### Templates

Items that share most of their config can extend a template instead of repeating it. Any `_`-prefixed file under `items/` is a template: it never loads as an item, and other items reference it by its file name without the underscore:

```yaml
# Items/_sword_base.yml.
item:
  item: netherite_sword unbreaking:3 hide_enchants
  lore:
    - "&8A blade from the armory"
slot: mainhand
rarity: rare
```

```yaml
# Items/reaper.yml.
template: sword_base
item:
  name: "&cReaper"
  texture: item/reaper
```

The item's own keys always win over the template's; nested sections merge key-by-key and lists are replaced whole. `template:` also accepts a list (later templates override earlier ones), and templates can themselves extend other templates.

### Repairing

`repair-items` lists the items that repair the item at an anvil. Any [item lookup](https://hub.auxilor.io/wiki/eco/the-item-lookup-system-the-item-lookup-system) works, including other EcoItems, which a vanilla `repairable` component can't tell apart from their base item. Each repair item restores a quarter of the durability and costs one level.

### Breaking (paid version)

`keep-when-broken: true` stops an item with durability at its last point instead of breaking. While broken it can't break blocks and its attacks deal one damage, arrows, tridents and rockets fired from it included, but it keeps everything on it: enchantments, scrolls, levels and parts. Repair it to use it again. On the free version the option is ignored and the item breaks as normal.

### Hiding items

`exclude-from-gui: true` hides an item from the `/ecoitems gui` browser, and `exclude-from-commands: true` hides it from tab-completion (giving it by exact id still works). Useful for internal items like quest rewards or crafting intermediates.

### Furnace fuel

On 26.3 and newer, the `minecraft:cooking_fuel` and `minecraft:brewing_fuel` components make any item a fuel; see [Custom Fuels](item-types-fuels). On older versions, items based on a vanilla fuel can override how long they burn:

```yaml
fuel:
  burn-ticks: 3200 # 0 stops the item from being usable as fuel at all.
```

Furnaces on older versions only consume items vanilla recognises as fuel, so base the item on one (`coal`, `blaze_rod`, ...) and tune from there.

### Effects

The `effects:` and `conditions:` sections are where the item gets its functionality: effects run on a trigger, and conditions gate when they're allowed to run.

```yaml
effects:
  - id: damage_multiplier # The effect to run.
    args:
      multiplier: 1.5
    triggers:
      - melee_attack # When the effect fires.
conditions:
  - id: in_world # A condition that must hold for the effects to run.
    args:
      world: world_the_nether
```

:::danger Effects are their own system
Effects and conditions are a shared eco system with their own documentation. To configure them:

- [Configuring an Effect](https://hub.auxilor.io/wiki/libreforge/configuring-an-effect)
- [Configuring an Effect Chain](https://hub.auxilor.io/wiki/libreforge/configuring-a-chain)
:::

:::tip Troubleshooting
- **Item won't load?** Check the ID rules above; capitals, spaces, or hyphens in the file name stop it loading.
- **Effects do nothing?** The item only activates in its `slot`; a `mainhand` item does nothing in your inventory.
- **Recipe doesn't work?** Make sure the ingredient IDs resolve in the Item Lookup System.
- **Changes not showing?** Run `/ecoitems reload`. Items in online players' inventories update automatically (with `auto-update-items` in config.yml, on by default); items in containers update when a player picks them up.
:::

<hr/>

## Where to go next

- **Item types:** [Custom Foods](item-types-foods), [Custom Tools](item-types-tools), [Custom Weapons](item-types-weapons), [Custom Shields](item-types-shields), and more add behaviour to an item with components.
- **Durability:** [Repairable Items](item-types-repairing) to make an item wear out and repair at an anvil.
- **Workstations:** [Workstation Recipes](workstation-recipes) to craft the item at a furnace, anvil, stonecutter, and more.
- **Rarities:** [Item Rarity](item-rarity) for the rarity tags used by `rarity:`.
- **Textures:** [Resource Packs](resource-packs) for custom item textures and models (paid).
- **Defaults:** the shipped items live [here](https://github.com/Auxilor/EcoItems/tree/master/eco-core/core-plugin/src/main/resources/items).
