package wiki.ecohub.ecoitems.blocks.integration

import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockPhysicsEvent
import wiki.ecohub.core.platform.Platform
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.ecoitems.blocks.service.EcoBlockService

/**
 * Keeps custom blocks as they are when a block next to them changes. Paper has flags that stop vanilla
 * from changing them; on Spigot it does so right after this event, so they are put back a tick later.
 */
class SpigotBlockListener(private val plugin: EcoPlugin, private val blocks: EcoBlockService) : Listener {
    /** Fired for the changed block itself first, while its neighbours still have their old states. */
    @EventHandler(ignoreCancelled = true)
    fun onChange(event: BlockPhysicsEvent) {
        if (blocks.active && event.block == event.sourceBlock) {
            NEIGHBOURS.forEach { face -> keep(event.block.getRelative(face)) }
        }
    }

    private fun keep(block: Block) {
        val placed = blocks.blockAt(block) ?: return
        val data = blocks.blockData(placed.block, placed.orientation) ?: return

        plugin.scheduler.atLocation(block.location).run {
            if (block.type == data.material && blocks.blockAt(block)?.block != placed.block) {
                block.setBlockData(data, false)
            }
        }
    }

    companion object {
        private val NEIGHBOURS = BlockFace.entries.filter { it.isCartesian }

        fun createIfNeeded(plugin: EcoPlugin, blocks: EcoBlockService): Listener? =
            if (Platform.current.isPaper) null else SpigotBlockListener(plugin, blocks)
    }
}
