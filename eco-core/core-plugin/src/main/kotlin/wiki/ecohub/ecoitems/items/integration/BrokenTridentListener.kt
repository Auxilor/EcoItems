package wiki.ecohub.ecoitems.items.integration

import com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent
import wiki.ecohub.ecoitems.items.service.BrokenItems
import org.bukkit.entity.Trident
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import wiki.ecohub.core.plugin.startup.Prerequisite

/** Records a thrown trident's broken state before its launch damage. Paper only. */
class BrokenTridentListener(private val broken: BrokenItems) : Listener {
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onLaunch(event: PlayerLaunchProjectileEvent) {
        if (event.projectile is Trident && broken.isBroken(event.itemStack)) {
            broken.markFiredFromBroken(event.projectile)
        }
    }

    companion object {
        fun createIfSupported(broken: BrokenItems): Listener? =
            if (Prerequisite.HAS_PAPER.isMet) BrokenTridentListener(broken) else null
    }
}
