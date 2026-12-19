package wiki.ecohub.ecoitems.api.event

import org.bukkit.block.Block
import org.bukkit.entity.Player
import org.bukkit.event.Cancellable
import org.bukkit.event.Event
import org.bukkit.event.HandlerList

/**
 * Called when a player places an EcoItems block or crop, after the block is set and Bukkit's
 * `BlockPlaceEvent` passed, and before the item is used up.
 *
 * Cancelling puts the old block back and keeps the item.
 */
class EcoBlockPlaceEvent(
    /** The placed block. */
    val block: Block,
    /** The EcoItems block id. */
    val blockId: String,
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
