package wiki.ecohub.ecoitems.api.event

import org.bukkit.block.Block
import org.bukkit.entity.Player
import org.bukkit.event.Cancellable
import org.bukkit.event.Event
import org.bukkit.event.HandlerList

/**
 * Called when a player places furniture, after Bukkit's `BlockPlaceEvent` passed and before anything is placed.
 *
 * Cancelling places nothing and keeps the item.
 */
class FurniturePlaceEvent(
    /** The block the furniture is placed on. */
    val origin: Block,
    /** The EcoItems item id. */
    val furnitureId: String,
    /** The player placing it. */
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
