package wiki.ecohub.ecoitems.pack.integration

import wiki.ecohub.ecoitems.pack.service.delivery.PackDelivery
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerResourcePackStatusEvent
import wiki.ecohub.core.plugin.EcoPlugin

class PackListener(
    private val plugin: EcoPlugin,
    private val delivery: PackDelivery
) : Listener {
    @EventHandler
    fun onJoin(event: PlayerJoinEvent) {
        val settings = delivery.settings ?: return
        if (!settings.sendOnJoin || delivery.current == null) {
            return
        }

        val player = event.player
        plugin.scheduler.onEntity(player).runLater(maxOf(a = 1, b = settings.joinDelayTicks).toLong()) {
            if (player.isOnline) {
                delivery.send(player)
            }
        }
    }

    @EventHandler
    fun onStatus(event: PlayerResourcePackStatusEvent) {
        val settings = delivery.settings ?: return
        if (!settings.required || !settings.kickOnDecline) {
            return
        }

        if (event.status == PlayerResourcePackStatusEvent.Status.DECLINED) {
            event.player.kickPlayer(plugin.langYml.getMessage("pack-declined"))
        }
    }
}
