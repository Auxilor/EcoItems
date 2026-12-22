---
title: "Plugin Config"
sidebar_position: 18
---

This is the main `config.yml` for EcoItems, found at `/plugins/EcoItems/config.yml`. It controls recipe discovery, the global rarity system, and the admin item GUI. Apply changes by running `/ecoitems reload`.

The paid resource-pack system has its own config at `/plugins/EcoItems/pack.yml`; see [Resource Packs](resource-packs).

## Default config.yml

```yaml
discover-recipes: true # If all EcoItems recipes should be automatically unlocked for players.

# If items already in circulation should be rebuilt from their current configs
# on join, on pickup, and after a reload. Durability, anvil renames, extra
# enchantments, and other plugins' item data are preserved.
auto-update-items: true

rarity:
  enabled: false # If the rarity system should be enabled.
  blank-lore-line: true # If a blank lore line should separate the rarity tag from the item lore.
  default: common # The rarity given to items with no rarity specified.
  display-default: true # If items with no rarity should be shown with the default rarity.

blocks:
  place-cooldown-ms: 200 # Milliseconds between custom block/furniture placements.
  worlds: # Worlds where custom blocks/crops can be placed ("*", "world_*", "!creative_world").
    - "*"
  tool-speeds: # Mining speed per tool tier (hand = 1), used for custom block hardness.
    wooden: 2
    stone: 4
    iron: 6
    diamond: 8
    netherite: 9
    golden: 12

# Options for the /ecoitems gui item browser.
items-gui:
  title: "&7EcoItems (%page%/%max_page%)"

  # Items in folders under items/ group into categories: the GUI opens with
  # a category menu and each folder becomes a sub-menu. With no folders, the
  # GUI is a flat item list.
  category-title: "&7%category% (%page%/%max_page%)"
  category-item:
    name: "&f%category%"
    lore:
      - "&7%count% items"
  # The category for items directly in items/ (only shown if any exist).
  root-category-name: "Other"

  back-button:
    enabled: true
    item: arrow
    model: ecoitems:back
    name: "&fBack"
    row: 6
    column: 2
    locations: [ ] # Optional list of row/column slots; if set, the button shows in each of them instead of row/column

  background:
    enabled: true
    glyph: items_gui

  mask:
    items: []
    pattern:
      - "000000000"
      - "000000000"
      - "000000000"
      - "000000000"
      - "000000000"
      - "000000000"

  empty-item: air

  page-change:
    sound:
      enabled: true
      sound: ui.button.click
      pitch: 1.0
      volume: 1.0
    backwards:
      item: arrow
      name: "&fPrevious Page"
      model: ecoitems:previous
      # Shown when there's no previous page; remove to hide the button instead.
      locked-model: ecoitems:previous_locked
      row: 6
      column: 4
      locations: [ ] # Optional list of row/column slots; if set, the button shows in each of them instead of row/column
    forwards:
      item: arrow
      name: "&fNext Page"
      model: ecoitems:next
      locked-model: ecoitems:next_locked
      row: 6
      column: 6
      locations: [ ] # Optional list of row/column slots; if set, the button shows in each of them instead of row/column

  close-button:
    enabled: true
    item: barrier
    model: ecoitems:close
    name: "&cClose"
    lore: []
    row: 6
    column: 5
    locations: [ ] # Optional list of row/column slots; if set, the button shows in each of them instead of row/column

  item-area:
    width: 7
    height: 4
    row: 2
    column: 2

  # Custom GUI slots; see https://hub.auxilor.io/wiki/eco/pages#custom-gui-slots
  custom-slots: []
```

## Admin item GUI

`/ecoitems gui` opens a paginated browser of every loaded EcoItem. It is intended for administrators: left-clicking an entry gives one copy. The menu follows eco's standard configurable GUI shape.

Paid builds apply `background.glyph` and each control's optional `model`; the free build ignores those presentation fields and uses the configured vanilla title and items.

```yaml
items-gui:
  title: "&7EcoItems (%page%/%max_page%)"

  # Items in folders under items/ group into categories: the GUI opens with
  # a category menu and each folder becomes a sub-menu. With no folders, the
  # GUI is a flat item list.
  category-title: "&7%category% (%page%/%max_page%)"
  category-item:
    name: "&f%category%"
    lore:
      - "&7%count% items"
  # The category for items directly in items/ (only shown if any exist).
  root-category-name: "Other"

  back-button:
    enabled: true
    item: arrow
    model: ecoitems:back
    name: "&fBack"
    row: 6
    column: 2
    locations: [ ] # Optional list of row/column slots. If set, the button shows in each of them instead of row/column.

  background:
    enabled: true
    glyph: items_gui

  mask:
    items: []
    pattern:
      - "000000000"
      - "000000000"
      - "000000000"
      - "000000000"
      - "000000000"
      - "000000000"

  empty-item: air

  page-change:
    sound:
      enabled: true
      sound: ui.button.click
      pitch: 1.0
      volume: 1.0
    backwards:
      item: arrow
      name: "&fPrevious Page"
      model: ecoitems:previous
      # Shown when there's no previous page. Remove to hide the button instead.
      locked-model: ecoitems:previous_locked
      row: 6
      column: 4
      locations: [ ] # Optional list of row/column slots. If set, the button shows in each of them instead of row/column.
    forwards:
      item: arrow
      name: "&fNext Page"
      model: ecoitems:next
      locked-model: ecoitems:next_locked
      row: 6
      column: 6
      locations: [ ] # Optional list of row/column slots. If set, the button shows in each of them instead of row/column.

  close-button:
    enabled: true
    item: barrier
    model: ecoitems:close
    name: "&cClose"
    lore: []
    row: 6
    column: 5
    locations: [ ] # Optional list of row/column slots. If set, the button shows in each of them instead of row/column.

  item-area:
    width: 7
    height: 4
    row: 2
    column: 2

  custom-slots: []
```

`title`, `mask`, `item-area`, `page-change`, `close-button`, and `custom-slots` follow eco's GUI conventions, and the menu has one row for each line of `mask.pattern`. Omitting an inactive page item's configuration hides that control at the first or last page.

<hr/>

## Where to go next

- **Rarities:** [Item Rarity](item-rarity) covers building the rarities the options above point to.
- **Make an item:** [How to Make an Item](how-to-make-an-item) to start adding items.
- **Pack settings:** [Resource Packs](resource-packs) for the paid `pack.yml` options.
