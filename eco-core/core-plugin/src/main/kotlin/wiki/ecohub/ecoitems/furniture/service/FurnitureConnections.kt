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
 * or corners by looking at matching neighbors (same furniture id or group) one
 * block away, and neighbors get re-checked when a piece is placed or removed.
 *
 * Rows connect along a piece's lateral axis when facings match; corners
 * connect a lateral row to a perpendicular one.
 *
 * `placementYaw`: The placement yaw (the display spawns rotated 180 from it).
 *
 * `neighbor`: The matching neighbor at a local offset. Lateral neighbors must face
 * the same way, or be a corner turning into this row; perpendicular ones must face
 * 90 degrees off (either way).
 */
class FurnitureConnections(private val furniture: FurnitureService) {
    /**
     * Re-models a piece and the pieces up to two steps away: a neighbor that
     * becomes a corner also changes the row on its far side.
     */
    fun update(placed: PlacedFurniture) {
        remodel(placed)
        piecesWithinTwoSteps(placed).forEach { remodel(it) }
    }

    /**
     * Re-models the neighbors of a piece that is being removed.
     *
     * Next tick: the removed piece must be gone before neighbors look.
     */
    fun updateNeighborsAfterRemoval(placed: PlacedFurniture) {
        val affected = piecesWithinTwoSteps(placed)

        furniture.plugin.scheduler.at(placed.base.location).run {
            affected.forEach { if (it.base.isValid) remodel(it) }
        }
    }

    private fun remodel(placed: PlacedFurniture) {
        val connectable = placed.furniture?.connectable ?: return

        val left = neighbor(placed = placed, localX = -1, localZ = 0, perpendicular = false)
        val right = neighbor(placed = placed, localX = 1, localZ = 0, perpendicular = false)
        val front = neighbor(placed = placed, localX = 0, localZ = -1, perpendicular = true)
        val back = neighbor(placed = placed, localX = 0, localZ = 1, perpendicular = true)

        val state = when {
            left != null && right != null -> connectable.middle
            left == null && right == null -> null
            front != null || back != null ->
                cornerState(connectable, towardLeft = left != null, towardFront = front != null)
            right != null -> connectable.left
            else -> connectable.right
        }
        placed.applyModel(state?.modelKey)
    }

    private fun piecesWithinTwoSteps(placed: PlacedFurniture): List<PlacedFurniture> {
        val direct = neighbors(placed)
        return (direct + direct.flatMap { neighbors(it) })
            .distinctBy { it.base.uniqueId }
            .filter { it.base.uniqueId != placed.base.uniqueId }
    }

    private fun neighbors(placed: PlacedFurniture): List<PlacedFurniture> = listOfNotNull(
        neighbor(placed = placed, localX = -1, localZ = 0, perpendicular = false),
        neighbor(placed = placed, localX = 1, localZ = 0, perpendicular = false),
        neighbor(placed = placed, localX = 0, localZ = -1, perpendicular = true),
        neighbor(placed = placed, localX = 0, localZ = 1, perpendicular = true)
    )

    private fun cornerState(
        connectable: FurnitureConnectable,
        towardLeft: Boolean,
        towardFront: Boolean
    ): FurnitureState? = when {
        towardFront -> if (towardLeft) connectable.inner else connectable.outer
        towardLeft -> connectable.outerBack
        else -> connectable.innerBack
    }

    private fun placementYaw(placed: PlacedFurniture): Float =
        placed.base.location.yaw - HALF_TURN

    private fun neighbor(
        placed: PlacedFurniture,
        localX: Int,
        localZ: Int,
        perpendicular: Boolean,
        allowCorners: Boolean = true
    ): PlacedFurniture? {
        val yaw = placementYaw(placed)
        val (x, z) = FurnitureGeometry.rotate(x = localX.toDouble(), z = localZ.toDouble(), yaw = yaw)
        val block = placed.base.location.block.getRelative(x.roundToInt(), 0, z.roundToInt())

        return block.world.getNearbyEntities(BoundingBox.of(block)) { it is ItemDisplay }
            .asSequence()
            .mapNotNull { furniture.fromEntity(it) }
            .filter { other ->
                other.base.uniqueId != placed.base.uniqueId &&
                    sharesRow(placed, other) &&
                    other.base.location.block == block
            }
            .firstOrNull { other -> facingMatches(placed, other, perpendicular, allowCorners) }
    }

    private fun sharesRow(placed: PlacedFurniture, other: PlacedFurniture): Boolean {
        val group = placed.furniture?.connectable?.group
        return other.id == placed.id || group != null && other.furniture?.connectable?.group == group
    }

    private fun facingMatches(
        placed: PlacedFurniture,
        other: PlacedFurniture,
        perpendicular: Boolean,
        allowCorners: Boolean
    ): Boolean {
        val difference = other.base.location.yaw - placed.base.location.yaw
        val delta = abs((difference + ONE_AND_HALF_TURNS) % FULL_TURN - HALF_TURN)
        val isPerpendicular = abs(delta - QUARTER_TURN) < 1f
        return when {
            perpendicular -> isPerpendicular
            delta < 1f -> true
            else -> allowCorners && isPerpendicular && cornerWithRowFacing(corner = other, piece = placed)
        }
    }

    private fun cornerWithRowFacing(corner: PlacedFurniture, piece: PlacedFurniture): Boolean {
        val axial = listOfNotNull(
            neighbor(placed = corner, localX = 0, localZ = -1, perpendicular = true),
            neighbor(placed = corner, localX = 0, localZ = 1, perpendicular = true)
        )
        if (axial.none { it.base.uniqueId == piece.base.uniqueId }) {
            return false
        }
        return neighbor(placed = corner, localX = -1, localZ = 0, perpendicular = false, allowCorners = false) != null ||
            neighbor(placed = corner, localX = 1, localZ = 0, perpendicular = false, allowCorners = false) != null
    }
}
