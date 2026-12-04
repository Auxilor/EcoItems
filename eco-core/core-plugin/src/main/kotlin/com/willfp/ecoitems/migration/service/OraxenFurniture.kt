package com.willfp.ecoitems.migration.service

import com.google.gson.JsonParser
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.file.YamlConfiguration

/** Converts Oraxen/Nexo furniture mechanics. */
internal class OraxenFurniture(session: OraxenSession) {
    private val dialect = session.dialect
    private val result = session.result
    private val source = session.source

    fun convertFurniture(
        id: String,
        config: ConfigurationSection,
        pack: ConfigurationSection?,
        out: YamlConfiguration
    ) {
        config.getString("type")?.let {
            if (it != "DISPLAY_ENTITY") {
                result.warn("Item $id: $it furniture converts, but EcoItems furniture is display-entity based - re-check its look")
            }
        }

        out.set(
            "furniture.rotation",
            if (config.getString("restricted_rotation") == "VERY_STRICT") "4-way" else "8-way"
        )

        // Barriers: Oraxen's map/keyword forms and Nexo's string lists.
        val barriers = mutableListOf<String>()
        if (config.getBoolean("barrier")) barriers += "0,0,0"
        for (entry in config.getList("barriers").orEmpty()) {
            when (entry) {
                is String -> barriers += if (entry == "origin") "0,0,0" else entry
                is Map<*, *> -> barriers += "${entry["x"] ?: 0},${entry["y"] ?: 0},${entry["z"] ?: 0}"
            }
        }
        barriers += config.getStringList("hitbox.barriers")
        if (barriers.isNotEmpty()) out.set("furniture.barriers", barriers.distinct())

        // Interaction hitboxes: "x,y,z w,h" both dialects, ours uses WxH.
        val hitboxes = mutableListOf<String>()
        config.getConfigurationSection("hitbox")?.let { hitbox ->
            if (hitbox.contains("width") || hitbox.contains("height")) {
                hitboxes += "0,0,0 ${hitbox.getDouble("width", 1.0)}x${hitbox.getDouble("height", 1.0)}"
            }
        }
        for (raw in config.getStringList("hitboxes") + config.getStringList("hitbox.interactions")) {
            val parts = raw.trim().split(" ", limit = 2)
            val size = parts.getOrNull(1)?.replace(",", "x") ?: "1x1"
            hitboxes += "${parts[0]} $size"
        }
        if (hitboxes.isNotEmpty()) out.set("furniture.hitboxes", hitboxes)

        // Seats. Seat vectors share our convention (y = 0 sits at natural
        // chair height) and pass through verbatim; Oraxen's legacy scalar
        // height is measured from the block bottom with 0.6 as the standard
        // chair. Rebasing on 0.6 alone sinks the player a full cell, so +1.0.
        val seats = mutableListOf<String>()
        config.getConfigurationSection("seat")?.let {
            val yaw = if (it.contains("yaw")) " ${it.getDouble("yaw")}" else ""
            val y = Math.round((it.getDouble("height") - 0.6 + 1.0) * 100) / 100.0
            seats += "0,$y,0$yaw"
        }
        seats += config.getStringList("seats")
        if (seats.isNotEmpty()) out.set("furniture.seats", seats)

        // Lights.
        val lights = mutableListOf<String>()
        if (config.contains("light") && !config.isConfigurationSection("light")) {
            lights += "0,1,0 ${config.getInt("light")}"
            result.warn("Item $id: furniture light moved to the cell above the origin - adjust furniture.lights if needed")
        }
        lights += config.getStringList("lights")
        lights += config.getStringList("lights.lights")
        if (lights.isNotEmpty()) out.set("furniture.lights", lights)
        if (config.getBoolean("lights.toggleable")) out.set("furniture.toggleable-lights", true)

        config.getConfigurationSection("limited_placing")?.let { placing ->
            val floor = placing.getBoolean("floor", true)
            val wall = placing.getBoolean("wall")
            val roof = placing.getBoolean("roof")
            out.set("furniture.placement.floor", floor)
            out.set("furniture.placement.wall", wall)
            out.set("furniture.placement.ceiling", roof)

            // Oraxen/Nexo wall models face out of the wall; our wall placement
            // orients them the opposite way, so imports land 180 backwards.
            // Spin the display to compensate. Floor/ceiling already face the
            // player, so only pure wall furniture can take a blanket flip.
            if (wall && !floor && !roof) {
                out.set("furniture.display.y-rotation", 180)
            } else if (wall) {
                result.warn(
                    "Item $id: imported wall furniture can render 180 backwards, but it " +
                        "also allows floor/ceiling placement, so no automatic rotation was " +
                        "applied - set furniture.display.y-rotation manually if it looks wrong"
                )
            }
        }

        // Display properties (Oraxen display_entity_properties / Nexo properties).
        val display = config.getConfigurationSection("display_entity_properties")
            ?: config.getConfigurationSection("properties")
        display?.let {
            // Oraxen bakes furniture against the FIXED (item-frame) context,
            // which tilts geometry flat. Our furniture is a freestanding entity
            // wanting the raw upright geometry (NONE), so FIXED would lay it on
            // its side - drop it and forward only genuinely different contexts.
            it.getString("display_transform")?.let { t ->
                if (!t.equals("FIXED", ignoreCase = true)) {
                    out.set("furniture.display.transform", t.lowercase())
                } else {
                    result.warn("Item $id: furniture display_transform FIXED is Oraxen-specific and was skipped - EcoItems renders the model upright by default")
                }
            }
            it.getString("tracking_rotation")?.let { t -> out.set("furniture.display.billboard", t.lowercase()) }
            if (it.contains("view_range")) out.set("furniture.display.view-range", it.getDouble("view_range"))
            if (it.contains("brightness.block_light")) {
                out.set("furniture.display.brightness", it.getInt("brightness.block_light"))
            }
            it.getConfigurationSection("scale")?.let { scale ->
                out.set(
                    "furniture.display.scale",
                    "${scale.getDouble("x", 1.0)},${scale.getDouble("y", 1.0)},${scale.getDouble("z", 1.0)}"
                )
            }
            when {
                it.isConfigurationSection("translation") -> it.getConfigurationSection("translation")?.let { t ->
                    out.set(
                        "furniture.display.translation",
                        "${t.getDouble("x")},${t.getDouble("y")},${t.getDouble("z")}"
                    )
                }

                it.isString("translation") -> out.set("furniture.display.translation", it.getString("translation"))
            }
        }

        // Tall furniture (poles, canopies) often has model elements below y=0,
        // which clip into the floor under NONE-transform raw rendering. Nudge
        // the display up by that reach so the base rests on y=0.
        if (!out.isSet("furniture.display.transform")) {
            furnitureFloorOffset(pack)?.let { offset ->
                val existing = out.getString("furniture.display.translation")
                    ?.split(",")?.mapNotNull { it.trim().toDoubleOrNull() }
                val x = existing?.getOrNull(0) ?: 0.0
                val y = Math.round(((existing?.getOrNull(1) ?: 0.0) + offset) * 1000) / 1000.0
                val z = existing?.getOrNull(2) ?: 0.0
                out.set("furniture.display.translation", "$x,$y,$z")
                result.warn(
                    "Item $id: furniture model reaches ${Math.round(offset * 100) / 100.0} blocks below its " +
                        "origin - added a matching vertical display offset so it doesn't clip into the floor"
                )
            }
        }

        config.getConfigurationSection("drop")?.let { drop ->
            val loots = drop.getMapList("loots").mapNotNull { loot -> convertLoot(dialect, loot) }
            if (loots.isNotEmpty()) out.set("furniture.drops.items", loots)
        }

        config.getConfigurationSection("block_sounds")?.let { convertBlockSounds(it, out, "furniture") }

        for (unsupported in listOf("storage", "jukebox", "evolution", "stages", "modelengine_id", "text_entity", "connectable", "door", "beds")) {
            if (config.contains(unsupported)) {
                result.warn("Item $id: furniture option '$unsupported' is not supported and was skipped")
            }
        }

        result.furniture++
    }

    /** How far (in blocks) the furniture's model reaches below its origin, if any. */
    private fun furnitureFloorOffset(pack: ConfigurationSection?): Double? {
        if (pack == null || pack.getBoolean("generate_model")) return null
        val modelRef = pack.getString("model") ?: return null
        val relative = modelRef.removeSuffix(".json").replace("\\", "/").substringAfter(":")

        val modelsDirs = listOf(source.resolve("pack/models"), source.resolve("pack/assets/minecraft/models")) +
            source.resolve("pack/assets").listFiles().orEmpty()
                .filter { it.isDirectory }
                .map { it.resolve("models") }
        val file = modelsDirs.map { it.resolve("$relative.json") }.firstOrNull { it.isFile } ?: return null

        // Model files are JSON, not YAML - Bukkit's SnakeYAML chokes on them,
        // so parse with Gson (the JSON parser we already depend on).
        val elements = runCatching {
            file.bufferedReader().use { JsonParser.parseReader(it).asJsonObject }
                .getAsJsonArray("elements")
        }.getOrNull() ?: return null

        val minY = elements.mapNotNull { element ->
            runCatching {
                val obj = element.asJsonObject
                minOf(
                    obj.getAsJsonArray("from").get(1).asDouble,
                    obj.getAsJsonArray("to").get(1).asDouble
                )
            }.getOrNull()
        }.minOrNull() ?: return null

        return (-minY / 16.0).takeIf { it > 0.01 }
    }
}
