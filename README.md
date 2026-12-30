<div align="center">

# EcoItems

**Custom items, blocks, furniture and more, from config files.**

[![Version](https://img.shields.io/github/v/tag/Auxilor/EcoItems?sort=semver&style=for-the-badge&label=version&color=2ea44f)](https://ecohub.wiki/resources/ecoitems)
[![Build](https://img.shields.io/github/actions/workflow/status/Auxilor/EcoItems/build.yml?branch=master&style=for-the-badge&label=build)](https://github.com/Auxilor/EcoItems/actions/workflows/build.yml)
[![Servers](https://img.shields.io/bstats/servers/12205?style=for-the-badge&color=informational)](https://bstats.org/plugin/bukkit/EcoItems/12205)
[![Players](https://img.shields.io/bstats/players/12205?style=for-the-badge&color=informational)](https://bstats.org/plugin/bukkit/EcoItems/12205)
[![Discord](https://img.shields.io/discord/452518336627081236?style=for-the-badge&label=discord&color=5865F2)](https://discord.gg/ZcwpSsE)

![Minecraft 1.21+](https://img.shields.io/badge/Minecraft-1.21+-62B47A?style=flat-square)
![Spigot, Paper and Folia](https://img.shields.io/badge/Spigot%20%7C%20Paper%20%7C%20Folia-supported-F7CF0D?style=flat-square)
[![License](https://img.shields.io/badge/license-GPLv3-lightgrey?style=flat-square)](LICENSE.md)

[Buy](#buy) · [Documentation](https://ecohub.wiki/wiki/ecoitems) · [Features](#features) · [Build](#build) · [Discord](https://ecohub.wiki/discord) · [Donate](https://ecohub.wiki/donate)

</div>

---

## Features

- **Items.** Any vanilla item component, recipes for every workstation, and effects from the eco effects system.
- **Blocks, furniture and crops.** Real placed blocks, chairs, doors, storage and staged crops.
- **Modular items.** Build items from parts, each made from its own material.
- **Glyphs, HUDs and dialogs.** Custom emojis, text displays and native GUI screens.
- **Sounds and paintings.** Your own sound events and artwork.
- **Automatic resource pack.** Built on reload, merged with packs from other plugins and sent to players (paid version).
- **Migration.** Imports from Oraxen, Nexo and ItemsAdder.

## Buy

| | |
| --- | --- |
| **EcoItems** | [EcoHub](https://ecohub.wiki/resources/ecoitems), [SpigotMC](https://www.spigotmc.org/resources/94601/), [BuiltByBit](https://builtbybit.com/resources/23940/), [VoxelShop](https://polymart.org/resource/1241) or [McModels](https://mcmodels.net/products/16916/ecoitems/) |
| **Free version** | [EcoHub](https://ecohub.wiki/resources/ecoitems-free), [SpigotMC](https://www.spigotmc.org/resources/117785/) or [McModels](https://mcmodels.net/products/16916/ecoitems/) |
| **Requires** | [eco](https://ecohub.wiki/resources/eco) 2027.01 or newer |
| **Minecraft** | 1.21 or newer |
| **Server** | Paper (recommended), Spigot or Folia |

Put EcoItems and eco in `plugins/` and restart.

> [!IMPORTANT]
> **Coming from a version before 2027.01?** Back up your server and database, then update eco and all of your eco plugins
> together. Old and new versions do not work with each other. The [eco README](https://github.com/Auxilor/eco#download) has the
> details.

## Documentation

The [wiki](https://ecohub.wiki/wiki/ecoitems) covers everything. Good places to start:

- [How to Make an Item](ecohub/ecoitems/how-to-make-an-item.md)
- [Item Rarity](ecohub/ecoitems/item-rarity.md)
- [Workstation Recipes](ecohub/ecoitems/workstation-recipes.md)
- [How to Make a Block](ecohub/ecoitems/how-to-make-a-block.md)
- [How to Make a Crop](ecohub/ecoitems/how-to-make-a-crop.md)
- [How to Make Furniture](ecohub/ecoitems/how-to-make-furniture.md)
- [How to Make a Painting](ecohub/ecoitems/how-to-make-a-painting.md)
- [How to Make a Glyph](ecohub/ecoitems/how-to-make-a-glyph.md)
- [How to Make a Sound](ecohub/ecoitems/how-to-make-a-sound.md)
- [How to Make a HUD](ecohub/ecoitems/how-to-make-a-hud.md)
- [How to Make a Dialog](ecohub/ecoitems/how-to-make-a-dialog.md)
- [How to Make a Material](ecohub/ecoitems/how-to-make-a-material.md)
- [How to Make a Modular Item](ecohub/ecoitems/how-to-make-a-modular-item.md)
- [Loot Injection](ecohub/ecoitems/loot-injection.md)
- [Migrating to EcoItems](ecohub/ecoitems/migrating-to-ecoitems.md)
- [Commands and Permissions](ecohub/ecoitems/commands-and-permissions.md)
- [Plugin Config](ecohub/ecoitems/plugin-config.md)

## Build

You need Java 25 or newer to run Gradle.

```bash
git clone https://github.com/Auxilor/EcoItems
cd EcoItems
./gradlew build
```

Add `-Pfree` to build the free version.

### API

`build.gradle.kts`

```kotlin
repositories {
    maven("https://ecohub.wiki/maven/api/")
}

dependencies {
    compileOnly("wiki.ecohub:EcoItems:2027.01")
}
```

Questions are welcome in the [Discord](https://ecohub.wiki/discord).

## License

EcoItems is licensed under the [GNU GPLv3](LICENSE.md).

---

<div align="center">

### Our hosting partner

<a href="https://bearded.wtf/eco"><img src="https://ecohub.wiki/api/public/media/beardedhost-wide" alt="BeardedHost"></a>

</div>
