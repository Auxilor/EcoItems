package wiki.ecohub.ecoitems.furniture.service

import kotlin.math.roundToInt
import org.bukkit.Material
import org.bukkit.block.Block
import org.bukkit.block.BlockFace

/** Where furniture may go and which way it faces when placed. */
object FurniturePlacementRules {
    private const val FULL_TURN = 360

    private val FACE_YAWS = mapOf(
        BlockFace.NORTH to 180f,
        BlockFace.EAST to 270f,
        BlockFace.SOUTH to 0f,
        BlockFace.WEST to 90f
    )

    fun snapYaw(yaw: Float, step: Int): Float {
        val normalized = (yaw % FULL_TURN + FULL_TURN) % FULL_TURN
        return if (step == 0) normalized else ((normalized / step).roundToInt() * step % FULL_TURN).toFloat()
    }

    fun faceYaw(face: BlockFace): Float = FACE_YAWS[face] ?: 0f

    fun isReplaceable(block: Block): Boolean =
        block.type.isAir || block.isLiquid || block.type in REPLACEABLE

    private val REPLACEABLE = setOf(
        Material.SHORT_GRASS, Material.TALL_GRASS, Material.FERN, Material.LARGE_FERN,
        Material.SEAGRASS, Material.TALL_SEAGRASS, Material.SNOW, Material.VINE,
        Material.DEAD_BUSH, Material.LIGHT, Material.FIRE, Material.SOUL_FIRE
    )
}
