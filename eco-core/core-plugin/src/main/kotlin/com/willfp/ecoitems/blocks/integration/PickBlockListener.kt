package com.willfp.ecoitems.blocks.integration

import com.willfp.ecoitems.blocks.service.EcoBlockService
import com.willfp.ecoitems.furniture.service.FurnitureService
import com.willfp.ecoitems.items.service.EcoItemService
import io.papermc.paper.event.player.PlayerPickBlockEvent
import io.papermc.paper.event.player.PlayerPickEntityEvent
import org.bukkit.GameMode
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.inventory.ItemStack
import wiki.ecohub.core.plugin.startup.Prerequisite

/**
 * Creative pick-block on custom content grabs the backing block's item
 * (note block, string, barrier...) - hand over the real item instead.
 *
 * Only instantiate on Paper 1.21.5+, where pick block is resolved
 * server-side and these events exist. Spigot has no such event, and
 * older versions pick on the client, so there is nothing to hook.
 */
class PickBlockListener(
    private val blocks: EcoBlockService,
    private val items: EcoItemService,
    private val furniture: FurnitureService
) : Listener {
    /** Custom blocks, and furniture picked by its barriers. */
    @EventHandler(ignoreCancelled = true)
    fun onPickBlock(event: PlayerPickBlockEvent) {
        val block = event.block

        val item = blocks.at(block)?.let { items.find(it.block.id)?.itemStack }
            ?: furniture.atBarrier(block)?.item?.itemStack
            ?: return

        event.isCancelled = true
        pick(event.player, item, event.targetSlot)
    }

    /** Furniture picked by its display or hitbox entity. */
    @EventHandler(ignoreCancelled = true)
    fun onPickEntity(event: PlayerPickEntityEvent) {
        val item = furniture.fromEntity(event.entity)?.item?.itemStack ?: return

        event.isCancelled = true
        pick(event.player, item, event.targetSlot)
    }

    /**
     * The vanilla pick behaviour the cancelled event would have run: select
     * the item where it already is, pull it into the hotbar when it's further
     * back, and conjure one in creative when the player has none.
     */
    private fun pick(player: Player, item: ItemStack, targetSlot: Int) {
        val inventory = player.inventory
        val ecoItem = items.itemOf(item)

        val existing = if (ecoItem == null) null else {
            (0 until inventory.storageContents.size)
                .firstOrNull { items.itemOf(inventory.getItem(it)) == ecoItem }
        }

        if (existing != null && existing < 9) {
            inventory.heldItemSlot = existing
            return
        }

        val slot = targetSlot.coerceIn(0, 8)

        if (existing != null) {
            val held = inventory.getItem(slot)
            inventory.setItem(slot, inventory.getItem(existing))
            inventory.setItem(existing, held)
        } else {
            if (player.gameMode != GameMode.CREATIVE) {
                return
            }
            inventory.setItem(slot, item)
        }

        inventory.heldItemSlot = slot
    }

    companion object {
        fun createIfSupported(blocks: EcoBlockService, items: EcoItemService, furniture: FurnitureService): Listener? =
            if (Prerequisite.HAS_PAPER.isMet && Prerequisite.hasVersion(1, 21, 5).isMet) {
                PickBlockListener(blocks, items, furniture)
            } else {
                null
            }
    }
}
