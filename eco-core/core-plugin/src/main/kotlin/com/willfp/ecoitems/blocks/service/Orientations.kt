package com.willfp.ecoitems.blocks.service

import org.bukkit.block.BlockFace
import org.bukkit.entity.Player

/** Picks the orientation index for a directional block being placed. */
fun DirectionalType.orientationFor(face: BlockFace, player: Player): Int {
    val key = when (this) {
        DirectionalType.LOG -> when (face) {
            BlockFace.UP, BlockFace.DOWN -> "y"
            BlockFace.EAST, BlockFace.WEST -> "x"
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
    val yaw = ((location.yaw % 360) + 360) % 360
    return when {
        yaw >= 315 || yaw < 45 -> BlockFace.SOUTH
        yaw < 135 -> BlockFace.WEST
        yaw < 225 -> BlockFace.NORTH
        else -> BlockFace.EAST
    }
}
