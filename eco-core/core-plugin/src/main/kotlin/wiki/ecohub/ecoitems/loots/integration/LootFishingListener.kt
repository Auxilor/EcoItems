package wiki.ecohub.ecoitems.loots.integration

import wiki.ecohub.ecoitems.loots.service.LootService
import org.bukkit.entity.Item
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerFishEvent

/**
 * Fishing loot replaces the vanilla catch, which a drop contribution can't
 * express - contributors add drops, they can't remove them.
 *
 * Runs at LOW so the replacement is in place before libreforge's catch_fish
 * trigger (NORMAL) and telekinesis (HIGH) read the caught stack, which is what
 * puts the replacement through the drop pipeline.
 */
class LootFishingListener(private val loots: LootService) : Listener {
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    fun onFish(event: PlayerFishEvent) {
        val caught = (event.caught as? Item)?.takeIf { event.state == PlayerFishEvent.State.CAUGHT_FISH }
        val roll = caught?.let { loots.rollFishing(event.hook.location, event.player) }

        if (caught != null && roll != null) {
            caught.itemStack = roll.item
            event.expToDrop += roll.experience
        }
    }
}
