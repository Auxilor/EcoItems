package wiki.ecohub.ecoitems.blocks.service

import wiki.ecohub.ecoitems.blocks.integration.WorldEditIntegration
import wiki.ecohub.ecoitems.core.persistence.ItemKeys
import wiki.ecohub.ecoitems.core.world.ChunkEntries
import wiki.ecohub.ecoitems.core.world.ChunkSweeps
import wiki.ecohub.ecoitems.core.world.TimedEntry
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import org.bukkit.Material
import org.bukkit.block.Block
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.player.PlayerInteractEvent
import wiki.ecohub.core.plugin.EcoPlugin

/**
 * Sapling blocks grow into pasted schematics: positions live per chunk in
 * its PDC as "x,y,z|epochSec" (like crops), a timer sweeps loaded chunks,
 * and bonemeal grows immediately. Needs WorldEdit for the paste.
 *
 * `schematicFor`: The picked schematic file, or null (warned once) when it does not exist.
 *
 * In `tickEntry`: Blocked or dark: try again after another interval.
 */
class SaplingGrowth(
    private val plugin: EcoPlugin,
    private val blocks: EcoBlockService,
    private val sweeps: ChunkSweeps,
    private val worldEdit: WorldEditIntegration
) : Listener {
    private val key = ItemKeys.saplings
    private val entries = ChunkEntries(key)

    private val warnedMissing: MutableSet<String> = ConcurrentHashMap.newKeySet()

    fun start() {
        plugin.dataFolder.resolve("schematics").mkdirs()

        if (!worldEdit.present &&
            blocks.getBlocks().any { it.sapling != null }
        ) {
            plugin.logger.warning("Sapling blocks need WorldEdit (or FAWE) installed to grow")
        }

        sweeps.start(key, INTERVAL_TICKS) { chunk -> entries.tick(chunk, ::tickEntry) }
    }

    fun add(block: Block) {
        entries.add(block)
        sweeps.track(key, block.chunk)
    }

    fun remove(block: Block) {
        entries.remove(block)
    }

    /**
     * Grows now if light and space allow; true when the sapling is gone.
     *
     * The sapling makes way for its own trunk; restored if blocked.
     */
    fun grow(block: Block, placed: PlacedBlock): Boolean {
        val sapling = placed.block.sapling
        val canGrow = sapling != null && block.lightLevel >= sapling.minLight && sapling.schematics.isNotEmpty()
        val file = if (canGrow) schematicFor(placed.block.id, sapling.schematics) else null
        val grown = file != null && paste(block, file, checkNotNull(sapling).requireSpace)

        if (grown) {
            remove(block)
        }

        return grown
    }

    private fun schematicFor(blockId: String, schematics: List<Pair<String, Double>>): File? {
        val name = pickWeighted(schematics)
        val file = plugin.dataFolder.resolve("schematics/$name")

        if (!file.isFile && warnedMissing.add(name)) {
            plugin.logger.warning("Sapling $blockId: schematics/$name does not exist")
        }

        return file.takeIf { it.isFile }
    }

    private fun paste(block: Block, file: File, requireSpace: Boolean): Boolean {
        val previous = block.blockData
        block.setBlockData(Material.AIR.createBlockData(), false)

        val pasted = worldEdit.pasteSchematic(file, block.location, requireSpace)
        if (!pasted) {
            block.setBlockData(previous, false)
        }

        return pasted
    }

    @EventHandler(priority = EventPriority.HIGH)
    fun onBonemeal(event: PlayerInteractEvent) {
        val use = event.boneMealUse()
        val placed = use?.let { blocks.blockAt(it.block) }
        val sapling = placed?.run { block.sapling }

        if (use != null && placed != null && sapling != null) {
            event.isCancelled = true

            if (sapling.bonemeal) {
                event.player.useOne(use.item)
                use.block.showBonemealed()
                grow(use.block, placed)
            }
        }
    }

    /** Player breaks go through the block path; just forget the sapling. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onBreak(event: BlockBreakEvent) {
        val placed = blocks.blockAt(event.block) ?: return
        if (placed.block.sapling != null) {
            remove(event.block)
        }
    }

    private fun tickEntry(entry: TimedEntry): String? {
        val worldBlock = entry.block
        val placed = blocks.blockAt(worldBlock)
        val sapling = placed?.run { block.sapling }

        return when {
            placed == null || sapling == null -> null
            sapling.growthTime <= 0 || entries.now() - entry.since < sapling.growthTime -> entry.raw
            grow(worldBlock, placed) -> null
            else -> entries.stamp(worldBlock)
        }
    }

    private fun pickWeighted(schematics: List<Pair<String, Double>>): String {
        val total = schematics.sumOf { it.second.coerceAtLeast(0.0) }
        var roll = Math.random() * total
        val picked = schematics.firstOrNull { (_, weight) ->
            roll -= weight.coerceAtLeast(0.0)
            roll <= 0
        }
        return (picked ?: schematics.last()).first
    }

    private companion object {
        const val INTERVAL_TICKS = 100L
    }
}
