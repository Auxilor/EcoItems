package com.willfp.ecoitems.furniture.service

import kotlin.math.roundToInt
import org.bukkit.Material
import org.bukkit.block.Block
import org.bukkit.block.BlockFace

/** Where furniture may go and which way it faces when placed. */
object FurniturePlacementRules {
    fun snapYaw(yaw: Float, step: Int): Float {
        val normalized = ((yaw % 360) + 360) % 360
        if (step == 0) {
            return normalized
        }
        return ((normalized / step).roundToInt() * step % 360).toFloat()
    }

    fun faceYaw(face: BlockFace): Float = when (face) {
        BlockFace.NORTH -> 180f
        BlockFace.EAST -> 270f
        BlockFace.SOUTH -> 0f
        BlockFace.WEST -> 90f
        else -> 0f
    }

    fun isReplaceable(block: Block): Boolean =
        block.type.isAir || block.isLiquid || REPLACEABLE.contains(block.type)

    private val REPLACEABLE = setOf(
        Material.SHORT_GRASS, Material.TALL_GRASS, Material.FERN, Material.LARGE_FERN,
        Material.SEAGRASS, Material.TALL_SEAGRASS, Material.SNOW, Material.VINE,
        Material.DEAD_BUSH, Material.LIGHT, Material.FIRE, Material.SOUL_FIRE
    )
}
