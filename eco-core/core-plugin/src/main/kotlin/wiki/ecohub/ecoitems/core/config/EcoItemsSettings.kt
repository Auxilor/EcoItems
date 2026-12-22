package wiki.ecohub.ecoitems.core.config

import wiki.ecohub.core.plugin.EcoPlugin

/** The settings in config.yml outside the items GUI, read fresh on every call so reloads apply. */
class EcoItemsSettings(private val plugin: EcoPlugin) {
    /** If all recipes should be automatically discovered. */
    val discoverRecipes: Boolean
        get() = plugin.configYml.getBool("discover-recipes")

    /** If items already in circulation are rebuilt from their current configs. */
    val autoUpdateItems: Boolean
        get() = plugin.configYml.getBool("auto-update-items")

    val rarityEnabled: Boolean
        get() = plugin.configYml.getBool("rarity.enabled")

    val rarityBlankLoreLine: Boolean
        get() = plugin.configYml.getBool("rarity.blank-lore-line")

    val defaultRarity: String
        get() = plugin.configYml.getString("rarity.default")

    val rarityDisplayDefault: Boolean
        get() = plugin.configYml.getBool("rarity.display-default")

    /** Milliseconds between custom block and furniture placements, or null if not set. */
    val placeCooldownMillis: Int?
        get() = plugin.configYml.getIntOrNull("blocks.place-cooldown-ms")

    /** Glob patterns of the worlds custom blocks and crops can be placed in. */
    val blockWorlds: List<String>
        get() = plugin.configYml.getStrings("blocks.worlds")

    /** The mining speed of a tool tier, or null if not configured. */
    fun toolSpeed(tier: String): Double? = plugin.configYml.getDoubleOrNull("blocks.tool-speeds.$tier")
}
