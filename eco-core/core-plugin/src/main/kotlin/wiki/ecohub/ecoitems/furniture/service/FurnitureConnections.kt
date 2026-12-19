package wiki.ecohub.ecoitems.furniture.service

import wiki.ecohub.ecoitems.furniture.model.FurnitureGeometry
import kotlin.math.abs
import kotlin.math.roundToInt
import org.bukkit.entity.ItemDisplay
import org.bukkit.util.BoundingBox

private const val QUARTER_TURN = 90f
private const val HALF_TURN = 180f
private const val FULL_TURN = 360f
private const val ONE_AND_HALF_TURNS = 540f

/**
 * Connectable furniture: pieces re-model themselves as row ends, middles,
 * or corners by looking at matching neighbors (same furniture id) one block
 * away, and neighbors get re-checked when a piece is placed or removed.
 *
 * Rows connect along a piece's lateral axis when facings match; corners
 * connect a lateral row to a perpendicular one.
 *
 * `placementYaw`: The placement yaw (the display spawns rotated 180 from it).
 *
 * `neighbor`: The matching neighbor at a local offset. Lateral neighbors must face
 * the same way; perpendicular ones must face 90 degrees off (either way).
 */
class FurnitureConnections(private val furniture: FurnitureService) {
    /**
     * Re-models a piece from its neighbors, optionally rippling to them.
     *
     * One row arriving sideways, one leaving at 90 degrees: a corner.
     */
    fun update(placed: PlacedFurniture, includeNeighbors: Boolean = true) {
        val connectable = placed.furniture?.connectable ?: return

        val left = neighbor(placed = placed, localX = -1, localZ = 0, perpendicular = false)
        val right = neighbor(placed = placed, localX = 1, localZ = 0, perpendicular = false)
        val front = neighbor(placed = placed, localX = 0, localZ = -1, perpendicular = true)
        val back = neighbor(placed = placed, localX = 0, localZ = 1, perpendicular = true)

        val lateralSide = when {
            left != null && right == null -> -1
            right != null && left == null -> 1
            else -> 0
        }
        val axial = front ?: back

        val depth = if (front != null) -1 else 1
        val corner = if (lateralSide * depth > 0) connectable.inner else connectable.outer
        val state = when {
            left != null && right != null -> connectable.middle
            lateralSide != 0 && axial != null -> corner
            right != null -> connectable.left
            left != null -> connectable.right
            else -> null
        }
        placed.applyModel(state?.modelKey)

        if (includeNeighbors) {
            listOfNotNull(left, right, front, back).forEach { update(it, includeNeighbors = false) }
        }
    }

    /**
     * Re-models the neighbors of a piece that is being removed.
     *
     * Next tick: the removed piece must be gone before neighbors look.
     */
    fun updateNeighborsAfterRemoval(placed: PlacedFurniture) {
        val neighbors = listOfNotNull(
            neighbor(placed = placed, localX = -1, localZ = 0, perpendicular = false),
            neighbor(placed = placed, localX = 1, localZ = 0, perpendicular = false),
            neighbor(placed = placed, localX = 0, localZ = -1, perpendicular = true),
            neighbor(placed = placed, localX = 0, localZ = 1, perpendicular = true)
        )

        furniture.plugin.scheduler.at(placed.base.location).run {
            neighbors.forEach { if (it.base.isValid) update(it, includeNeighbors = false) }
        }
    }

    private fun placementYaw(placed: PlacedFurniture): Float =
        placed.base.location.yaw - HALF_TURN

    private fun neighbor(placed: PlacedFurniture, localX: Int, localZ: Int, perpendicular: Boolean): PlacedFurniture? {
        val yaw = placementYaw(placed)
        val (x, z) = FurnitureGeometry.rotate(x = localX.toDouble(), z = localZ.toDouble(), yaw = yaw)
        val block = placed.base.location.block.getRelative(x.roundToInt(), 0, z.roundToInt())

        return block.world.getNearbyEntities(BoundingBox.of(block)) { it is ItemDisplay }
            .asSequence()
            .mapNotNull { furniture.fromEntity(it) }
            .filter { other ->
                other.base.uniqueId != placed.base.uniqueId &&
                    other.id == placed.id &&
                    other.base.location.block == block
            }
            .firstOrNull { other -> isAligned(other, placed, perpendicular) }
    }

    private fun isAligned(other: PlacedFurniture, placed: PlacedFurniture, perpendicular: Boolean): Boolean {
        val difference = other.base.location.yaw - placed.base.location.yaw
        val delta = abs((difference + ONE_AND_HALF_TURNS) % FULL_TURN - HALF_TURN)
        return if (perpendicular) abs(delta - QUARTER_TURN) < 1f else delta < 1f
    }
}
