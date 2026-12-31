package wiki.ecohub.ecoitems.furniture.service

import wiki.ecohub.ecoitems.core.persistence.ItemKeys
import wiki.ecohub.ecoitems.furniture.model.FurnitureGeometry
import kotlin.math.roundToInt
import org.bukkit.Material
import org.bukkit.block.Block
import org.bukkit.entity.ItemDisplay
import org.bukkit.persistence.PersistentDataType

/** The barrier and light cells [furniture] takes up when placed at [origin] facing [yaw]. */
internal class PlacedCells(private val origin: Block, furniture: Furniture, private val yaw: Float) {
    private val barriers = furniture.barriers.map { cell(cellX = it.x, cellY = it.y, cellZ = it.z) }
    private val lights = furniture.lights.map { light ->
        cell(cellX = light.x, cellY = light.y, cellZ = light.z) to light.level
    }

    /** Saves the cells on [display], relative to the origin, so breaking the furniture can find them. */
    fun saveTo(display: ItemDisplay) {
        val container = display.persistentDataContainer
        container.set(ItemKeys.furnitureBarriers, PersistentDataType.STRING, encode(barriers))
        container.set(ItemKeys.furnitureLights, PersistentDataType.STRING, encode(lights.map { it.first }))
    }

    fun fill() {
        for (cell in barriers) {
            cell.type = Material.BARRIER
        }
        for ((cell, level) in lights) {
            FurniturePlacer.placeLight(cell, level)
        }
    }

    private fun cell(cellX: Int, cellY: Int, cellZ: Int): Block {
        val (x, z) = FurnitureGeometry.rotate(x = cellX.toDouble(), z = cellZ.toDouble(), yaw = yaw)
        return origin.getRelative(x.roundToInt(), cellY, z.roundToInt())
    }

    private fun encode(cells: List<Block>): String = cells.joinToString(";") {
        "${it.x - origin.x},${it.y - origin.y},${it.z - origin.z}"
    }
}
