package wiki.ecohub.ecoitems.api.event

import org.bukkit.block.Block
import org.bukkit.entity.Player
import org.bukkit.event.Cancellable
import org.bukkit.event.Event
import org.bukkit.event.HandlerList
import org.bukkit.inventory.ItemStack

/**
 * Called when an EcoItems block or crop is broken and its drops are rolled,
 * before anything is given or dropped.
 *
 * [player] is null for a break with no player: an explosion, water, or a plugin
 * such as a minion rolling the drops through eco's `TestableBlock.getDrops`.
 * Player breaks then continue through libreforge's drop pipeline and eco's
 * `DropQueuePushEvent`.
 *
 * Change [items] or [xp] to change the drops. Cancelling drops nothing.
 */
class EcoBlockDropEvent(
    /** The broken block. */
    val block: Block,
    /** The EcoItems block id. */
    val blockId: String,
    /** The player who broke it; null for a break with no player. */
    val player: Player?,
    /** The tool used; null when there is none. */
    val tool: ItemStack?,
    /** The items to drop; change it to change the drops. */
    var items: MutableList<ItemStack>,
    /** The XP to drop; change it to change the XP. */
    var xp: Int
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
