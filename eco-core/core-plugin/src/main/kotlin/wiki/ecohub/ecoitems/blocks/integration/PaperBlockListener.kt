package wiki.ecohub.ecoitems.blocks.integration

import wiki.ecohub.ecoitems.blocks.service.EcoBlockService
import io.papermc.paper.event.entity.EntityInsideBlockEvent
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import wiki.ecohub.core.plugin.startup.Prerequisite

/**
 * Paper-only guards. Only instantiate on Paper - registering this on Spigot
 * would fail reflection.
 */
class PaperBlockListener(private val blocks: EcoBlockService) : Listener {
    /** Walking through a custom string block shouldn't trip the wire. */
    @EventHandler(ignoreCancelled = true)
    fun onEntityInside(event: EntityInsideBlockEvent) {
        if (blocks.blockAt(event.block) != null) {
            event.isCancelled = true
        }
    }

    companion object {
        fun createIfSupported(blocks: EcoBlockService): Listener? =
            if (Prerequisite.HAS_PAPER.isMet) PaperBlockListener(blocks) else null
    }
}
