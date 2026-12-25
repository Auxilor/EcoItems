package wiki.ecohub.ecoitems.items.integration

import org.bukkit.GameMode
import org.bukkit.Material
import org.bukkit.enchantments.Enchantment
import org.bukkit.entity.Player
import org.bukkit.event.Event
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.event.entity.EntityShootBowEvent
import org.bukkit.event.inventory.FurnaceBurnEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.inventory.ItemStack
import wiki.ecohub.ecoitems.items.service.EcoItemService
import wiki.ecohub.game.entity.player.giveOrDrop

class ItemListener(private val items: EcoItemService) : Listener {
    /**
     * Placer items (custom blocks/furniture) dispatch their own synthetic
     * place events for protection plugins - don't cancel our own placement.
     *
     * ItemsAdder's place event has a dummy item, so the item the player holds is checked too.
     */
    @EventHandler(priority = EventPriority.LOW)
    fun onPlaceItem(event: BlockPlaceEvent) {
        val ecoItem = items.itemOf(event.itemInHand)
            ?: items.itemOf(event.player.inventory.getItem(event.hand))?.takeIf { it.hasCustomBlockBase }
            ?: return

        if (ecoItem.block != null || ecoItem.furniture != null) {
            return
        }

        if (event.itemInHand.type.isBlock || ecoItem.hasCustomBlockBase) {
            event.isCancelled = true
        }
    }

    /**
     * ItemsAdder ignores a cancelled place event when the clicked block is a note block, so the click is
     * cancelled.
     *
     * Runs at HIGH: after effect triggers that skip cancelled clicks, before ItemsAdder places.
     */
    @EventHandler(priority = EventPriority.HIGH)
    fun preventPlaceOnNoteBlock(event: PlayerInteractEvent) {
        if (event.action != Action.RIGHT_CLICK_BLOCK || event.clickedBlock?.type != Material.NOTE_BLOCK) {
            return
        }

        if (event.item?.let { items.itemOf(it) }?.hasCustomBlockBase == true) {
            event.isCancelled = true
            event.player.updateInventory()
        }
    }

    // Runs after the block/furniture placement handlers (HIGH): when their
    // placement went through, the event is already cancelled; when it bailed,
    // this still stops the base block from being placed vanilla-style.
    @EventHandler(priority = EventPriority.HIGHEST)
    fun onPlaceItem2(event: PlayerInteractEvent) {
        val item = event.item
        val isBlockItem = item != null && item.type.isBlock && items.itemOf(item) != null

        if (isBlockItem && event.action == Action.RIGHT_CLICK_BLOCK) {
            event.setUseItemInHand(Event.Result.DENY)
            event.player.updateInventory()
        }
    }

    /** The arrow has already left the inventory when the shot is cancelled, so it is given back. */
    @EventHandler(ignoreCancelled = true)
    fun preventShootingItemsAsArrows(event: EntityShootBowEvent) {
        val arrow = event.consumable?.takeIf { items.itemOf(it) != null } ?: return
        val shooter = event.entity

        event.isCancelled = true

        if (shooter is Player && shooter.gameMode != GameMode.CREATIVE && !isKeptByInfinity(event.bow, arrow)) {
            shooter.giveOrDrop(arrow.clone())
        }
    }

    /** fuel.burn-ticks overrides how long the item burns in a furnace. */
    @EventHandler(ignoreCancelled = true)
    fun onFurnaceBurn(event: FurnaceBurnEvent) {
        val ticks = items.itemOf(event.fuel)?.fuelBurnTicks ?: return

        if (ticks <= 0) {
            event.isCancelled = true
        } else {
            event.burnTime = ticks
        }
    }
}

private fun isKeptByInfinity(bow: ItemStack?, arrow: ItemStack): Boolean =
    arrow.type == Material.ARROW && bow != null && bow.containsEnchantment(Enchantment.INFINITY)
