package wiki.ecohub.ecoitems.api.event

import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.event.Cancellable
import org.bukkit.event.Event
import org.bukkit.event.HandlerList

/**
 * Called when a player breaks furniture, after Bukkit's `BlockBreakEvent` passed and before anything is removed.
 *
 * Cancelling keeps the furniture.
 */
class FurnitureBreakEvent(
    /** The furniture's display entity. */
    val entity: Entity,
    /** The EcoItems item id. */
    val furnitureId: String,
    /** The player breaking it. */
    val player: Player
) : Event(), Cancellable {
    private var cancelled = false

    override fun setCancelled(cancel: Boolean) {
        cancelled = cancel
    }

    override fun isCancelled(): Boolean = cancelled

    override fun getHandlers(): HandlerList = handlerList

    /** Bukkit handler list holder. */
    companion object {
        /** The handlers for this event. */
        @JvmStatic
        val handlerList = HandlerList()
    }
}
