package wiki.ecohub.ecoitems.api.event

import org.bukkit.block.Block
import org.bukkit.entity.Player
import org.bukkit.event.Cancellable
import org.bukkit.event.Event
import org.bukkit.event.HandlerList

/**
 * Called when a player breaks an EcoItems block or crop, before its break effects, sound and drops.
 *
 * Cancelling cancels the break.
 */
class EcoBlockBreakEvent(
    /** The block being broken. */
    val block: Block,
    /** The EcoItems block id. */
    val blockId: String,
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
