package wiki.ecohub.ecoitems.blocks.service

import org.bukkit.block.BlockFace
import org.bukkit.entity.Player

private const val FULL_TURN = 360
private const val WEST_FROM = 45
private const val NORTH_FROM = 135
private const val EAST_FROM = 225
private const val SOUTH_FROM = 315

/** Picks the orientation index for a directional block being placed. */
fun DirectionalType.orientationFor(face: BlockFace, player: Player): Int {
    val key = when (this) {
        DirectionalType.LOG -> when {
            face == BlockFace.UP || face == BlockFace.DOWN -> "y"
            face == BlockFace.EAST || face == BlockFace.WEST -> "x"
            else -> "z"
        }

        DirectionalType.FURNACE -> player.horizontalFacing().oppositeFace.name.lowercase()

        DirectionalType.DROPPER -> when {
            player.location.pitch <= -45 -> "up"
            player.location.pitch >= 45 -> "down"
            else -> player.horizontalFacing().oppositeFace.name.lowercase()
        }
    }

    return orientations.indexOf(key).coerceAtLeast(0)
}

private fun Player.horizontalFacing(): BlockFace {
    val yaw = (location.yaw % FULL_TURN + FULL_TURN) % FULL_TURN
    return when {
        yaw >= SOUTH_FROM || yaw < WEST_FROM -> BlockFace.SOUTH
        yaw < NORTH_FROM -> BlockFace.WEST
        yaw < EAST_FROM -> BlockFace.NORTH
        else -> BlockFace.EAST
    }
}
