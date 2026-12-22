package wiki.ecohub.ecoitems.core.premium

import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent

/** Tells admins on join which premium features are configured but turned off. */
class PremiumNoticeListener(private val premium: PremiumFeatures) : Listener {
    @EventHandler
    fun onJoin(event: PlayerJoinEvent) {
        premium.notify(event.player)
    }
}
