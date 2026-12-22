package wiki.ecohub.ecoitems.migration.service

import com.google.gson.JsonParser
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.file.YamlConfiguration

private const val HALF_TURN = 180
private const val THOUSANDTHS = 1000.0
private const val HUNDREDTHS = 100.0
private const val LEGACY_CHAIR_HEIGHT = 0.6
private const val MODEL_UNITS_PER_BLOCK = 16.0
private const val MIN_FLOOR_OFFSET = 0.01

private val UNSUPPORTED_OPTIONS = listOf(
    "storage",
    "jukebox",
    "evolution",
    "stages",
    "modelengine_id",
    "text_entity",
    "connectable",
    "door",
    "beds"
)

private fun YamlConfiguration.setIfNotEmpty(path: String, values: List<Any>) {
    if (values.isNotEmpty()) {
        this[path] = values
    }
}

private fun barriersOf(config: ConfigurationSection): List<String> {
    val barriers = mutableListOf<String>()
    if (config.getBoolean("barrier")) {
        barriers += "0,0,0"
    }
    for (entry in config.getList("barriers").orEmpty()) {
        when (entry) {
            is String -> barriers += if (entry == "origin") "0,0,0" else entry
            is Map<*, *> -> barriers += "${entry["x"] ?: 0},${entry["y"] ?: 0},${entry["z"] ?: 0}"
        }
    }
    barriers += config.getStringList("hitbox.barriers")
    return barriers.distinct()
}

private fun hitboxesOf(config: ConfigurationSection): List<String> {
    val hitboxes = mutableListOf<String>()
    config.getConfigurationSection("hitbox")
        ?.takeIf { it.contains("width") || it.contains("height") }
        ?.let { hitboxes += "0,0,0 ${it.getDouble("width", 1.0)}x${it.getDouble("height", 1.0)}" }
    for (raw in config.getStringList("hitboxes") + config.getStringList("hitbox.interactions")) {
        val parts = raw.trim().split(" ", limit = 2)
        val size = parts.getOrNull(1)?.replace(oldChar = ',', newChar = 'x') ?: "1x1"
        hitboxes += "${parts[0]} $size"
    }
    return hitboxes
}

private fun seatsOf(config: ConfigurationSection): List<String> {
    val legacy = config.getConfigurationSection("seat")?.let { seat ->
        val yaw = if (seat.contains("yaw")) " ${seat.getDouble("yaw")}" else ""
        val y = Math.round((seat.getDouble("height") - LEGACY_CHAIR_HEIGHT + 1.0) * HUNDREDTHS) / HUNDREDTHS
        "0,$y,0$yaw"
    }
    return listOfNotNull(legacy) + config.getStringList("seats")
}

private fun convertDisplayLayout(display: ConfigurationSection, out: YamlConfiguration) {
    display.getString("tracking_rotation")?.let { out["furniture.display.billboard"] = it.lowercase() }
    if (display.contains("view_range")) {
        out["furniture.display.view-range"] = display.getDouble("view_range")
    }
    if (display.contains("brightness.block_light")) {
        out["furniture.display.brightness"] = display.getInt("brightness.block_light")
    }
    display.getConfigurationSection("scale")?.let { scale ->
        out["furniture.display.scale"] =
            "${scale.getDouble("x", 1.0)},${scale.getDouble("y", 1.0)},${scale.getDouble("z", 1.0)}"
    }
    val translation = display.getConfigurationSection("translation")
    when {
        translation != null ->
            out["furniture.display.translation"] =
                "${translation.getDouble("x")},${translation.getDouble("y")},${translation.getDouble("z")}"

        display.isString("translation") -> out["furniture.display.translation"] = display.getString("translation")
    }
}

/**
 * Converts Oraxen/Nexo furniture mechanics.
 *
 * `convertDisplayLayout`: Billboard, view range, brightness, scale and translation,
 * which carry over as they are.
 *
 * Barriers: Oraxen's map/keyword forms and Nexo's string lists.
 *
 * Interaction hitboxes: "x,y,z w,h" both dialects, ours uses WxH.
 *
 * Seats. Seat vectors share our convention (y = 0 sits at natural
 * chair height) and pass through verbatim; Oraxen's legacy scalar
 * height is measured from the block bottom with 0.6 as the standard
 * chair. Rebasing on 0.6 alone sinks the player a full cell, so +1.0.
 *
 * Oraxen/Nexo wall models face out of the wall; our wall placement
 * orients them the opposite way, so imports land 180 backwards.
 * Spin the display to compensate. Floor/ceiling already face the
 * player, so only pure wall furniture can take a blanket flip.
 *
 * Display properties (Oraxen display_entity_properties / Nexo properties).
 *
 * Oraxen bakes furniture against the FIXED (item-frame) context,
 * which tilts geometry flat. Our furniture is a freestanding entity
 * wanting the raw upright geometry (NONE), so FIXED would lay it on
 * its side - drop it and forward only genuinely different contexts.
 *
 * Tall furniture (poles, canopies) often has model elements below y=0,
 * which clip into the floor under NONE-transform raw rendering. Nudge
 * the display up by that reach so the base rests on y=0.
 *
 * `furnitureFloorOffset`: How far (in blocks) the furniture's model reaches below
 * its origin, if any. Model files are JSON, not YAML - Bukkit's SnakeYAML chokes on
 * them, so they are parsed with Gson (the JSON parser we already depend on).
 */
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
        config.getString("type")?.takeIf { it != "DISPLAY_ENTITY" }?.let { type ->
            result.warn(
                "Item $id: $type furniture converts, but EcoItems furniture is display-entity based - re-check its look"
            )
        }

        out["furniture.rotation"] = if (config.getString("restricted_rotation") == "VERY_STRICT") "4-way" else "8-way"
        out.setIfNotEmpty("furniture.barriers", barriersOf(config))
        out.setIfNotEmpty("furniture.hitboxes", hitboxesOf(config))
        out.setIfNotEmpty("furniture.seats", seatsOf(config))
        convertLights(id, config, out)
        config.getConfigurationSection("limited_placing")?.let { convertPlacement(id, it, out) }
        (config.getConfigurationSection("display_entity_properties") ?: config.getConfigurationSection("properties"))
            ?.let { convertDisplay(id, it, out) }

        if (!out.isSet("furniture.display.transform")) {
            furnitureFloorOffset(pack)?.let { convertFloorOffset(id, it, out) }
        }

        config.getConfigurationSection("drop")?.let { drop ->
            out.setIfNotEmpty("furniture.drops.items", drop.getMapList("loots").mapNotNull { convertLoot(dialect, it) })
        }

        config.getConfigurationSection("block_sounds")?.let { convertBlockSounds(it, out, "furniture") }

        for (unsupported in UNSUPPORTED_OPTIONS.filter { config.contains(it) }) {
            result.warn("Item $id: furniture option '$unsupported' is not supported and was skipped")
        }

        result.furniture++
    }

    private fun convertLights(id: String, config: ConfigurationSection, out: YamlConfiguration) {
        val lights = mutableListOf<String>()
        if (config.contains("light") && !config.isConfigurationSection("light")) {
            lights += "0,1,0 ${config.getInt("light")}"
            result.warn(
                "Item $id: furniture light moved to the cell above the origin - adjust furniture.lights if needed"
            )
        }
        lights += config.getStringList("lights")
        lights += config.getStringList("lights.lights")
        out.setIfNotEmpty("furniture.lights", lights)

        if (config.getBoolean("lights.toggleable")) {
            out["furniture.toggleable-lights"] = true
        }
    }

    private fun convertPlacement(id: String, placing: ConfigurationSection, out: YamlConfiguration) {
        val floor = placing.getBoolean("floor", true)
        val wall = placing.getBoolean("wall")
        val roof = placing.getBoolean("roof")
        out["furniture.placement.floor"] = floor
        out["furniture.placement.wall"] = wall
        out["furniture.placement.ceiling"] = roof

        if (wall && !floor && !roof) {
            out["furniture.display.y-rotation"] = HALF_TURN
        } else if (wall) {
            result.warn(
                "Item $id: imported wall furniture can render 180 backwards, but it " +
                    "also allows floor/ceiling placement, so no automatic rotation was " +
                    "applied - set furniture.display.y-rotation manually if it looks wrong"
            )
        }
    }

    private fun convertDisplay(id: String, display: ConfigurationSection, out: YamlConfiguration) {
        val transform = display.getString("display_transform")

        if (transform != null && !transform.equals("FIXED", ignoreCase = true)) {
            out["furniture.display.transform"] = transform.lowercase()
        } else if (transform != null) {
            result.warn(
                "Item $id: furniture display_transform FIXED is Oraxen-specific and was skipped - " +
                    "EcoItems renders the model upright by default"
            )
        }

        convertDisplayLayout(display, out)
    }

    private fun convertFloorOffset(id: String, offset: Double, out: YamlConfiguration) {
        val existing = out.getString("furniture.display.translation")
            ?.run { split(",").mapNotNull { it.trim().toDoubleOrNull() } }
        val x = existing?.getOrNull(0) ?: 0.0
        val y = Math.round(((existing?.getOrNull(1) ?: 0.0) + offset) * THOUSANDTHS) / THOUSANDTHS
        val z = existing?.getOrNull(2) ?: 0.0
        out["furniture.display.translation"] = "$x,$y,$z"
        result.warn(
            "Item $id: furniture model reaches ${Math.round(offset * HUNDREDTHS) / HUNDREDTHS} blocks below its " +
                "origin - added a matching vertical display offset so it doesn't clip into the floor"
        )
    }

    private fun furnitureFloorOffset(pack: ConfigurationSection?): Double? {
        val modelRef = pack?.takeUnless { it.getBoolean("generate_model") }?.getString("model")
        val relative = modelRef?.run {
            removeSuffix(".json").replace(oldChar = '\\', newChar = '/').substringAfter(":")
        }
        val modelsDirs = listOf(source.resolve("pack/models"), source.resolve("pack/assets/minecraft/models")) +
            source.resolve("pack/assets").listFiles().orEmpty().asSequence()
                .filter { it.isDirectory }
                .map { it.resolve("models") }
        val file = relative?.let { path -> modelsDirs.map { it.resolve("$path.json") }.firstOrNull { it.isFile } }
        val elements = file?.let { model ->
            runCatching {
                model.bufferedReader().use { reader -> JsonParser.parseReader(reader).asJsonObject }
                    .getAsJsonArray("elements")
            }.getOrNull()
        }
        val minY = elements?.run {
            mapNotNull { element ->
                runCatching {
                    val obj = element.asJsonObject
                    minOf(
                        a = obj.getAsJsonArray("from")[1].asDouble,
                        b = obj.getAsJsonArray("to")[1].asDouble
                    )
                }.getOrNull()
            }.minOrNull()
        }

        return minY?.run { (-this / MODEL_UNITS_PER_BLOCK).takeIf { it > MIN_FLOOR_OFFSET } }
    }
}
