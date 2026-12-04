package com.willfp.ecoitems.migration.service

import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.file.YamlConfiguration

/** Converts ItemsAdder furniture into display-entity furniture. */
internal class ItemsAdderFurniture(private val result: MigrationResult) {
    fun convertFurniture(
        id: String,
        furniture: ConfigurationSection,
        sit: ConfigurationSection?,
        out: YamlConfiguration
    ) {
        furniture.getString("entity")?.let {
            if (!it.equals("item_display", ignoreCase = true)) {
                result.warn("Item $id: IA $it furniture converts, but EcoItems furniture is display-entity based - re-check its look")
            }
        }

        if (furniture.getBoolean("solid")) {
            out.set("furniture.barriers", listOf("0,0,0"))
        }

        furniture.getConfigurationSection("hitbox")?.let { hitbox ->
            val width = hitbox.getDouble("width", 1.0)
            val height = hitbox.getDouble("height", 1.0)
            val x = hitbox.getDouble("width_offset")
            val y = hitbox.getDouble("height_offset")
            val z = hitbox.getDouble("length_offset")
            out.set("furniture.hitboxes", listOf("$x,$y,$z ${width}x$height"))
        }

        if (furniture.contains("light_level")) {
            out.set("furniture.lights", listOf("0,1,0 ${furniture.getInt("light_level").coerceIn(1, 15)}"))
        }

        if (sit?.getBoolean("enabled") == true || sit?.contains("sit_height") == true) {
            // IA sit_height is measured from the block bottom; our seat y is
            // relative to the natural chair height (0.6 above the bottom).
            val y = Math.round((sit.getDouble("sit_height", 0.5) - 0.6) * 100) / 100.0
            out.set("furniture.seats", listOf("0,$y,0"))
        }

        furniture.getConfigurationSection("placeable_on")?.let { placing ->
            out.set("furniture.placement.floor", placing.getBoolean("floor", true))
            out.set("furniture.placement.wall", placing.getBoolean("walls"))
            out.set("furniture.placement.ceiling", placing.getBoolean("ceiling"))
        }

        furniture.getConfigurationSection("display_transformation")?.let { display ->
            display.getString("transform")?.let { out.set("furniture.display.transform", it.lowercase()) }
            display.getConfigurationSection("scale")?.let {
                out.set(
                    "furniture.display.scale",
                    "${it.getDouble("x", 1.0)},${it.getDouble("y", 1.0)},${it.getDouble("z", 1.0)}"
                )
            }
            display.getConfigurationSection("translation")?.let {
                out.set(
                    "furniture.display.translation",
                    "${it.getDouble("x")},${it.getDouble("y")},${it.getDouble("z")}"
                )
            }
        }

        result.furniture++
    }
}
