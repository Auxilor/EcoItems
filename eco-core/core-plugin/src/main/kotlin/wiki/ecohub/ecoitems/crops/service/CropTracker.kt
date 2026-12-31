package wiki.ecohub.ecoitems.crops.service

import wiki.ecohub.ecoitems.blocks.service.BlockDropService
import wiki.ecohub.ecoitems.blocks.service.EcoBlockService
import wiki.ecohub.ecoitems.core.persistence.ItemKeys
import wiki.ecohub.ecoitems.blocks.service.PlacedBlock
import wiki.ecohub.ecoitems.core.world.ChunkEntries
import wiki.ecohub.ecoitems.core.world.ChunkSweeps
import wiki.ecohub.ecoitems.core.world.TimedEntry
import org.bukkit.Material
import org.bukkit.block.Block
import org.bukkit.block.BlockFace

/**
 * Planted crop positions, stored per chunk in its PDC as "x,y,z|epochSec"
 * entries (the stage itself lives in the blockstate). A timer sweeps loaded
 * chunks and advances due stages; time keeps accruing while chunks are
 * unloaded, so crops catch up when they load.
 *
 * In `tickEntry`: Lost support (trampled farmland, broken block below) pops the crop.
 *
 * In `tickEntry`: Too dark: pause (the timer restarts rather than accruing).
 *
 * In `tickEntry`: Weather speeds growth up (or slows it): the stage time divides by
 * the multiplier for the weather at the crop right now.
 */
class CropTracker(
    private val blocks: EcoBlockService,
    private val drops: BlockDropService,
    private val sweeps: ChunkSweeps
) {
    private val key = ItemKeys.crops
    private val entries = ChunkEntries(key)

    fun start() {
        sweeps.start(key, INTERVAL_TICKS) { chunk -> entries.tick(chunk, ::tickEntry) }
    }

    fun add(block: Block) {
        entries.add(block)
        sweeps.track(key, block.chunk)
    }

    fun remove(block: Block) {
        entries.remove(block)
    }

    /** Restarts the growth timer (bonemeal advanced the stage manually). */
    fun resetTimer(block: Block) {
        add(block)
    }

    private fun tickEntry(entry: TimedEntry): String? {
        val worldBlock = entry.block
        val placed = blocks.blockAt(worldBlock)
        val crop = placed?.run { block.crop }
        val isSupported = crop != null && isSupported(worldBlock, crop)

        if (placed != null && crop != null && !isSupported) {
            worldBlock.type = Material.AIR
            drops.dropItems(placed, worldBlock, null)
        }

        return when {
            placed == null || crop == null || !isSupported -> null
            placed.orientation >= crop.stages.lastIndex -> entry.raw
            worldBlock.lightLevel < crop.minLight -> entries.stamp(worldBlock)
            else -> advance(entry, placed, crop)
        }
    }

    private fun isSupported(block: Block, crop: EcoCrop): Boolean {
        val below = block.getRelative(BlockFace.DOWN).type
        return if (crop.requiresFarmland) below == Material.FARMLAND else below.isSolid
    }

    private fun advance(entry: TimedEntry, placed: PlacedBlock, crop: EcoCrop): String {
        val stage = placed.orientation
        val perStage = (crop.perStageSeconds / growthMultiplier(entry.block, crop)).toLong().coerceAtLeast(1)
        val elapsed = entries.now() - entry.since
        val isDue = elapsed >= perStage

        if (isDue) {
            val advance = (elapsed / perStage).toInt().coerceAtMost(crop.stages.lastIndex - stage)
            blocks.blockData(placed.block, stage + advance)?.let { entry.block.setBlockData(it, false) }
        }

        return if (isDue) entries.stamp(entry.block) else entry.raw
    }

    private fun growthMultiplier(block: Block, crop: EcoCrop): Double {
        val world = block.world
        return when {
            !world.hasStorm() && !world.isThundering -> 1.0
            world.isThundering -> crop.thunderMultiplier
            block.temperature < SNOW_TEMPERATURE -> crop.snowMultiplier
            else -> crop.rainMultiplier
        }.coerceAtLeast(MIN_MULTIPLIER)
    }

    private companion object {
        const val INTERVAL_TICKS = 100L
        const val SNOW_TEMPERATURE = 0.15
        const val MIN_MULTIPLIER = 0.01
    }
}
