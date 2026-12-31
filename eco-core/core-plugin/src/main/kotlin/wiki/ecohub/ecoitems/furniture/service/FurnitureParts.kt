package wiki.ecohub.ecoitems.furniture.service

import org.bukkit.Particle
import wiki.ecohub.config.Config
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.game.item.Items
import wiki.ecohub.game.item.lookup.EmptyTestableItem
import wiki.ecohub.game.item.lookup.TestableItem

/**
 * One furniture state: an alternative look for the display. An empty section
 * keeps the item's own look; a texture/model generates a pack asset named
 * <furniture id>_state_<name>.
 */
class FurnitureState(furnitureId: String, val name: String, val config: Config) {
    val hasAssets = config.has("texture") || config.has("model")

    /** The item_model the display shows in this state; null = the item's own. */
    val modelKey: String? = if (hasAssets) "ecoitems:${furnitureId}_state_$name" else null

    /** Ticks until the furniture advances to the next state by itself. */
    val nextStateAfter = config.getIntOrNull("next-state-after")

    /** Ticks until the furniture returns to its default state. */
    val resetAfter = config.getIntOrNull("reset-after")
}

class FurnitureVehicle(plugin: EcoPlugin, furnitureId: String, config: Config) {
    /** Horizontal blocks per tick at full throttle. */
    val speed = config.getDoubleOrNull("speed") ?: 0.3

    /** Vertical blocks per tick while holding jump; 0 = a ground vehicle. */
    val flySpeed = config.getDoubleOrNull("fly-speed") ?: 0.0

    /** Item lookups consumed as fuel; empty = no fuel needed. */
    val fuelItems = config.getStrings("fuel.items")

    private var cachedFuelTestables: List<TestableItem>? = null

    /** Fuel items resolved through eco's item lookup. */
    fun fuelTestables(): List<TestableItem> {
        cachedFuelTestables?.let { return it }

        val compiled = fuelItems
            .map { Items.lookup(it) }
            .filterNot { it is EmptyTestableItem }

        return compiled.also { testables ->
            if (testables.size == fuelItems.size) {
                cachedFuelTestables = testables
            }
        }
    }

    /** How long one fuel item lasts. */
    val fuelSeconds = config.getIntOrNull("fuel.per-item-seconds") ?: 120

    val needsFuel: Boolean
        get() = fuelItems.isNotEmpty()

    /** Exhaust particles while driving; null = none. */
    val smokeParticle = if (config.has("smoke")) {
        val name = config.getStringOrNull("smoke.particle") ?: "campfire_cosy_smoke"
        runCatching { Particle.valueOf(name.uppercase()) }.getOrElse {
            plugin.logger.warning("Furniture $furnitureId has unknown smoke particle '$name'")
            Particle.CAMPFIRE_COSY_SMOKE
        }
    } else {
        null
    }

    val smokeAmount = config.getIntOrNull("smoke.amount") ?: 3

    /** Local offset of the exhaust ("x,y,z", rotates with the vehicle). */
    val smokeOffset = (config.getStringOrNull("smoke.offset") ?: "0,0.5,0")
        .split(",")
        .mapNotNull { it.trim().toDoubleOrNull() }
        .takeIf { it.size == 3 }
        ?: listOf(0.0, 0.5, 0.0)
}

enum class StorageType {
    /** One shared inventory per placement, contents drop on break. */
    STORAGE,

    /** A separate inventory per player; contents are lost on break. */
    PERSONAL,

    /** A trash can: contents are discarded when closed. */
    DISPOSAL;

    companion object {
        fun fromID(id: String): StorageType? =
            entries.firstOrNull { it.name.equals(id, ignoreCase = true) }
    }
}

class FurnitureStorage(plugin: EcoPlugin, furnitureId: String, config: Config) {
    val rows = (config.getIntOrNull("rows") ?: 3).coerceIn(minimumValue = 1, maximumValue = 6)

    val title: String = config.getStringOrNull("title") ?: "Storage"

    val type = StorageType.fromID(config.getString("type").ifEmpty { "storage" })
        ?: StorageType.STORAGE.also {
            plugin.logger.warning(
                "Furniture $furnitureId has unknown storage type " +
                    "'${config.getString("type")}' (storage, personal, or disposal)"
            )
        }

    val openSound = config.getStringOrNull("open-sound") ?: "minecraft:block.chest.open"
    val closeSound = config.getStringOrNull("close-sound") ?: "minecraft:block.chest.close"
}

private fun stateOrNull(furnitureId: String, config: Config, key: String): FurnitureState? =
    if (config.has(key)) {
        FurnitureState(furnitureId, key.replace(oldChar = '-', newChar = '_'), config.getSubsection(key))
    } else {
        null
    }

/**
 * Row-connecting looks: pieces re-model themselves by which sides have a
 * matching neighbor (same furniture or group, same facing). Missing keys keep
 * the item's own look for that shape. Corner keys connect rows meeting at 90
 * degrees, counter-style.
 */
class FurnitureConnectable(furnitureId: String, config: Config) {
    /** Different furniture sharing a group connects as if it were the same. */
    val group: String? = config.getStringOrNull("group")

    /** This piece is the left end of a row (neighbor only on its right). */
    val left = stateOrNull(furnitureId, config, "left")

    /** This piece is the right end of a row (neighbor only on its left). */
    val right = stateOrNull(furnitureId, config, "right")

    /** Neighbors on both sides. */
    val middle = stateOrNull(furnitureId, config, "middle")

    /** Two rows meeting at this piece, bending toward its front. */
    val inner = stateOrNull(furnitureId, config, "inner")

    /** Two rows meeting at this piece, bending away from its front. */
    val outer = stateOrNull(furnitureId, config, "outer")

    /** The inner corner turned half way round, bending away from the front; falls back to [inner]. */
    val innerBack = stateOrNull(furnitureId, config, "inner-back") ?: inner

    /** The outer corner turned half way round, bending away from the front; falls back to [outer]. */
    val outerBack = stateOrNull(furnitureId, config, "outer-back") ?: outer

    val all: List<FurnitureState>
        get() = listOfNotNull(left, right, middle, inner, outer, innerBack, outerBack).distinct()
}

class FurnitureDoor(furnitureId: String, config: Config) {
    /** The look while open; null keeps the closed look. */
    val openState = if (config.has("open")) {
        FurnitureState(furnitureId, "open", config.getSubsection("open"))
    } else {
        null
    }

    val openSound = config.getStringOrNull("open-sound") ?: "minecraft:block.wooden_door.open"
    val closeSound = config.getStringOrNull("close-sound") ?: "minecraft:block.wooden_door.close"
}
