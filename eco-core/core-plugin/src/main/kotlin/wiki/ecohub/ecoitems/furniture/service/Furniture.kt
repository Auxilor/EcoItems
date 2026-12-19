package wiki.ecohub.ecoitems.furniture.service

import wiki.ecohub.ecoitems.blocks.service.BlockDrops
import wiki.ecohub.ecoitems.blocks.service.BlockSounds
import wiki.ecohub.ecoitems.core.content.ContentEffects
import org.bukkit.entity.Display
import org.bukkit.entity.ItemDisplay
import wiki.ecohub.config.Config
import wiki.ecohub.core.plugin.EcoPlugin

private const val EIGHT_WAY_STEP = 45
private const val QUARTER_TURN = 90
private const val COORDINATES = 3
private const val MAX_LIGHT = 15

/**
 * The furniture half of an item config's `furniture:` section. Furniture is
 * an ItemDisplay showing the item itself, plus optional barrier collision,
 * interaction hitboxes, seats, and light blocks.
 *
 * `parseCells`: "x,y,z" with ranges: "0..1,0,2" expands along each axis.
 */
class Furniture(private val plugin: EcoPlugin, val id: String, val config: Config) {
    /** Yaw snapping: 45 (8-way, default), 90 (4-way), or 0 (free). */
    val rotationStep = when (config.getString("rotation").lowercase()) {
        "", "8-way", "8" -> EIGHT_WAY_STEP
        "4-way", "4" -> QUARTER_TURN
        "none", "free" -> 0
        else -> unknownRotation()
    }

    val floor = config.getBoolOrNull("placement.floor") != false
    val wall = config.getBoolOrNull("placement.wall") == true
    val ceiling = config.getBoolOrNull("placement.ceiling") == true

    /** Driveable furniture: no collision/light blocks, moves with the driver. */
    val vehicle = if (config.has("vehicle")) FurnitureVehicle(plugin, id, config.getSubsection("vehicle")) else null

    /** Solid collision cells, relative to the origin block. */
    internal val barriers: List<Cell> = config.getStrings("barriers").flatMap { parseCells(it) }
        .let { cells ->
            if (vehicle != null && cells.isNotEmpty()) {
                plugin.logger.warning("Furniture $id is a vehicle; barriers are ignored (they can't move)")
                emptyList()
            } else {
                cells
            }
        }

    /**
     * Click hitboxes: "x,y,z" or "x,y,z widthxheight". Defaults to a single
     * 1x1 box at the origin when there are no barriers to click instead.
     */
    internal val hitboxes: List<Hitbox> = config.getStrings("hitboxes").mapNotNull { parseHitbox(it) }
        .ifEmpty {
            if (barriers.isEmpty()) listOf(UNIT_HITBOX) else emptyList()
        }

    /** Seat offsets: "x,y,z" with an optional yaw ("x,y,z 90"); y = 0 sits at natural chair height. */
    internal val seats: List<Seat> = config.getStrings("seats").mapNotNull { parseSeat(it) }

    /** Light cells: "x,y,z level". */
    internal val lights: List<Light> = config.getStrings("lights").mapNotNull { parseLight(it) }
        .let { lights ->
            if (vehicle != null && lights.isNotEmpty()) {
                plugin.logger.warning("Furniture $id is a vehicle; lights are ignored (they can't move)")
                emptyList()
            } else {
                lights
            }
        }

    /** Right-clicking toggles the lights on and off. */
    val toggleableLights = config.getBool("toggleable-lights")

    /** Named looks the furniture can switch between (lamps on/off, machines...). */
    val states: Map<String, FurnitureState> = if (config.has("states")) {
        val section = config.getSubsection("states")
        section.getKeys(false).associateWith { state ->
            FurnitureState(furnitureId = id, name = state, config = section.getSubsection(state))
        }
    } else {
        emptyMap()
    }

    /** The state a fresh placement starts in. */
    val defaultState = config.getStringOrNull("default-state")?.takeIf { it in states }
        ?: states.keys.firstOrNull()

    /** Right-clicking cycles through the states (sitting takes precedence). */
    val cycleStatesOnClick = config.getBoolOrNull("cycle-states-on-click") != false

    /** Door behaviour: right-click opens/closes, toggling barrier collision. */
    val door = if (config.has("door")) FurnitureDoor(id, config.getSubsection("door")) else null

    /** Chest-style storage opened on right-click. */
    val storage = if (config.has("storage")) FurnitureStorage(plugin, id, config.getSubsection("storage")) else null

    /** Auto-connecting rows (benches, counters, curtains). */
    val connectable = if (config.has("connectable")) {
        FurnitureConnectable(id, config.getSubsection("connectable"))
    } else {
        null
    }

    /** null = drop the placer item itself. */
    val drops = if (config.has("drops")) BlockDrops(plugin, id, config.getSubsection("drops")) else null

    val sounds = if (config.has("sounds")) BlockSounds(config.getSubsection("sounds")) else null

    /** Effects run when players interact with the placed furniture. */
    val effects = ContentEffects(plugin, "Furniture $id", config)

    val scale = config.getStringOrNull("display.scale")?.let { raw ->
        val parts = raw.split(",").mapNotNull { it.trim().toDoubleOrNull() }
        when (parts.size) {
            1 -> Triple(parts[0], parts[0], parts[0])
            COORDINATES -> Triple(first = parts[0], second = parts[1], third = parts[2])
            else -> null.also { plugin.logger.warning("Furniture $id has invalid display.scale '$raw'") }
        }
    }

    val translation = config.getStringOrNull("display.translation")?.let { raw ->
        val parts = raw.split(",").mapNotNull { it.trim().toDoubleOrNull() }
        if (parts.size == COORDINATES) {
            Triple(first = parts[0], second = parts[1], third = parts[2])
        } else {
            plugin.logger.warning("Furniture $id has invalid display.translation '$raw'")
            null
        }
    }

    val transform = config.getStringOrNull("display.transform")?.let { raw ->
        runCatching { ItemDisplay.ItemDisplayTransform.valueOf(raw.uppercase()) }.getOrElse {
            plugin.logger.warning("Furniture $id has unknown display.transform '$raw'")
            null
        }
    } ?: ItemDisplay.ItemDisplayTransform.NONE

    val billboard = config.getStringOrNull("display.billboard")?.let { raw ->
        runCatching { Display.Billboard.valueOf(raw.uppercase()) }.getOrElse {
            plugin.logger.warning("Furniture $id has unknown display.billboard '$raw'")
            null
        }
    } ?: Display.Billboard.FIXED

    /** Fixed block-light level for the display, 0-15; unset = world lighting. */
    val brightness = config.getIntOrNull("display.brightness")?.coerceIn(minimumValue = 0, maximumValue = 15)

    val viewRange = config.getDoubleOrNull("display.view-range")

    /** Extra yaw on the look only (degrees), not collision; 180 fixes models built to face the opposite way. */
    val displayYaw = config.getDoubleOrNull("display.y-rotation") ?: 0.0

    /** Multi-cell collision only rotates in quarter turns. */
    val effectiveRotationStep: Int
        get() = if (barriers.any { it.x != 0 || it.z != 0 } && rotationStep != 0) QUARTER_TURN else rotationStep

    /** Every alternative look this furniture can show (for pack generation). */
    val stateModels: List<FurnitureState>
        get() = states.values + listOfNotNull(door?.openState) + connectable?.all.orEmpty()

    internal data class Cell(val x: Int, val y: Int, val z: Int)
    internal data class Hitbox(val x: Double, val y: Double, val z: Double, val width: Double, val height: Double)

    private companion object {
        val UNIT_HITBOX = Hitbox(x = 0.0, y = 0.0, z = 0.0, width = 1.0, height = 1.0)
    }
    internal data class Seat(val x: Double, val y: Double, val z: Double, val yaw: Float?)
    internal data class Light(val x: Int, val y: Int, val z: Int, val level: Int)

    private fun parseCells(raw: String): List<Cell> {
        val axes = raw.split(",").map { part ->
            val trimmed = part.trim()
            if (".." in trimmed) {
                val (from, to) = trimmed.split("..", limit = 2).map { it.trim().toIntOrNull() }
                if (from == null || to == null) null else (minOf(a = from, b = to)..maxOf(a = from, b = to)).toList()
            } else {
                trimmed.toIntOrNull()?.let { listOf(it) }
            }
        }

        val present = axes.filterNotNull().takeIf { it.size == COORDINATES && axes.size == COORDINATES }

        if (present == null) {
            plugin.logger.warning(
                "Furniture $id has invalid barrier cell '$raw' (use \"x,y,z\", ranges like 0..1 allowed)"
            )
        }

        return present?.let { (xs, ys, zs) ->
            xs.flatMap { x -> ys.flatMap { y -> zs.map { z -> Cell(x, y, z) } } }
        }.orEmpty()
    }

    private fun parseHitbox(raw: String): Hitbox? {
        val parts = raw.trim().split(" ", limit = 2)
        val coords = parts[0].split(",").mapNotNull { it.trim().toDoubleOrNull() }
        val size = parts.getOrNull(1)?.run { split("x", ",").mapNotNull { it.trim().toDoubleOrNull() } }
        val width = size?.getOrNull(0) ?: 1.0
        val height = size?.getOrNull(1) ?: width

        return if (coords.size == COORDINATES) {
            Hitbox(x = coords[0], y = coords[1], z = coords[2], width = width, height = height)
        } else {
            null.also { plugin.logger.warning("Furniture $id has invalid hitbox '$raw' (use \"x,y,z widthxheight\")") }
        }
    }

    private fun parseSeat(raw: String): Seat? {
        val parts = raw.trim().split(" ", limit = 2)
        val coords = parts[0].split(",").mapNotNull { it.trim().toDoubleOrNull() }
        val yaw = parts.getOrNull(1)?.run { trim().toFloatOrNull() }

        return if (coords.size == COORDINATES) {
            Seat(x = coords[0], y = coords[1], z = coords[2], yaw = yaw)
        } else {
            plugin.logger.warning("Furniture $id has invalid seat '$raw' (use \"x,y,z\" with optional yaw)")
            null
        }
    }

    private fun parseLight(raw: String): Light? {
        val parts = raw.trim().split(" ", limit = 2)
        val coords = parts[0].split(",").mapNotNull { it.trim().toIntOrNull() }
        val level = parts.getOrNull(1)?.run { trim().toIntOrNull() } ?: MAX_LIGHT

        return if (coords.size == COORDINATES && level in 1..MAX_LIGHT) {
            Light(x = coords[0], y = coords[1], z = coords[2], level = level)
        } else {
            null.also { plugin.logger.warning("Furniture $id has invalid light '$raw' (use \"x,y,z level\")") }
        }
    }

    private fun unknownRotation(): Int {
        plugin.logger.warning(
            "Furniture $id has unknown rotation '${config.getString("rotation")}' (8-way, 4-way, none)"
        )
        return EIGHT_WAY_STEP
    }
}
