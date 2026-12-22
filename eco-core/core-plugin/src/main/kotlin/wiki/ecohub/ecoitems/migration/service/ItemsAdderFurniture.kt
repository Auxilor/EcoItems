package wiki.ecohub.ecoitems.migration.service

import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.file.YamlConfiguration

private const val MAX_LIGHT_LEVEL = 15
private const val DEFAULT_SIT_HEIGHT = 0.5
private const val CHAIR_HEIGHT = 0.6
private const val HUNDREDTHS = 100.0

private fun ConfigurationSection.xyz(default: Double): String =
    "${getDouble("x", default)},${getDouble("y", default)},${getDouble("z", default)}"

private fun convertDisplay(display: ConfigurationSection, out: YamlConfiguration) {
    display.getString("transform")?.let { out["furniture.display.transform"] = it.lowercase() }
    display.getConfigurationSection("scale")?.let { out["furniture.display.scale"] = it.xyz(default = 1.0) }
    display.getConfigurationSection("translation")?.let { out["furniture.display.translation"] = it.xyz(default = 0.0) }
}

/**
 * Converts ItemsAdder furniture into display-entity furniture.
 *
 * In `convertFurniture`: IA sit_height is measured from the block bottom; our seat y is
 * relative to the natural chair height (0.6 above the bottom).
 */
internal class ItemsAdderFurniture(private val result: MigrationResult) {
    fun convertFurniture(
        id: String,
        furniture: ConfigurationSection,
        sit: ConfigurationSection?,
        out: YamlConfiguration
    ) {
        furniture.getString("entity")?.takeUnless { it.equals("item_display", ignoreCase = true) }?.let { entity ->
            result.warn(
                "Item $id: IA $entity furniture converts, but EcoItems furniture is display-entity based - " +
                    "re-check its look"
            )
        }

        if (furniture.getBoolean("solid")) {
            out["furniture.barriers"] = listOf("0,0,0")
        }

        furniture.getConfigurationSection("hitbox")?.let { hitbox ->
            val width = hitbox.getDouble("width", 1.0)
            val height = hitbox.getDouble("height", 1.0)
            val x = hitbox.getDouble("width_offset")
            val y = hitbox.getDouble("height_offset")
            val z = hitbox.getDouble("length_offset")
            out["furniture.hitboxes"] = listOf("$x,$y,$z ${width}x$height")
        }

        if (furniture.contains("light_level")) {
            val level = furniture.getInt("light_level").coerceIn(minimumValue = 1, maximumValue = MAX_LIGHT_LEVEL)
            out["furniture.lights"] = listOf("0,1,0 $level")
        }

        if (sit?.getBoolean("enabled") == true || sit?.contains("sit_height") == true) {
            val height = sit.getDouble("sit_height", DEFAULT_SIT_HEIGHT)
            val y = Math.round((height - CHAIR_HEIGHT) * HUNDREDTHS) / HUNDREDTHS
            out["furniture.seats"] = listOf("0,$y,0")
        }

        furniture.getConfigurationSection("placeable_on")?.let { placing ->
            out["furniture.placement.floor"] = placing.getBoolean("floor", true)
            out["furniture.placement.wall"] = placing.getBoolean("walls")
            out["furniture.placement.ceiling"] = placing.getBoolean("ceiling")
        }

        furniture.getConfigurationSection("display_transformation")?.let { convertDisplay(it, out) }

        result.furniture++
    }
}
