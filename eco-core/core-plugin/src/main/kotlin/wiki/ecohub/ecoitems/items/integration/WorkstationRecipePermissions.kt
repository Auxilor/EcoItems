package wiki.ecohub.ecoitems.items.integration

import java.util.concurrent.CopyOnWriteArrayList
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryType
import org.bukkit.inventory.ItemStack
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.modules.recipe.workstation.WorkstationRecipe

/**
 * Enforces `permission` on workstation recipes.
 *
 * Eco stores the permission on the recipe but never checks it for workstations
 * (only crafting tables are gated, inside eco itself), so EcoItems enforces it here.
 *
 * The check happens when the player takes the finished item out of the result slot,
 * not when they load the inputs. Gating the inputs would break vanilla for anyone
 * without the permission - if a recipe smelts iron ore, blocking iron ore going into
 * a furnace would stop them smelting iron at all. Gating the result only ever blocks
 * the custom item itself.
 *
 * `resultSlots`: Slots a finished item can be taken from, per workstation.
 *
 * `gated`: Workstation recipes that carry a permission. Rebuilt on every reload.
 */
class WorkstationRecipePermissions(private val plugin: EcoPlugin) : Listener {
    private val resultSlots = mapOf(
        InventoryType.STONECUTTER to setOf(1),
        InventoryType.SMITHING to setOf(3),
        InventoryType.ANVIL to setOf(2),
        InventoryType.FURNACE to setOf(2),
        InventoryType.BLAST_FURNACE to setOf(2),
        InventoryType.SMOKER to setOf(2),
        // A brewing stand brews in place, so the bottle slots are the result slots.
        InventoryType.BREWING to setOf(0, 1, 2)
    )

    private val gated = CopyOnWriteArrayList<WorkstationRecipe>()

    fun clear() {
        gated.clear()
    }

    fun track(recipe: WorkstationRecipe) {
        if (recipe.permission != null) {
            gated += recipe
        }
    }

    /**
     * The client has already drawn the item into the cursor, so force it back.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onTakeResult(event: InventoryClickEvent) {
        val player = event.whoClicked as? Player
        val top = event.view.topInventory
        val isResultClick = event.rawSlot in resultSlots[top.type].orEmpty() && event.clickedInventory === top

        if (player != null && isResultClick && isDenied(player, top.getItem(event.rawSlot))) {
            event.isCancelled = true
            plugin.scheduler.onEntity(player).run { player.updateInventory() }
        }
    }

    private fun isDenied(player: Player, item: ItemStack?): Boolean {
        if (item == null || item.type.isAir) {
            return false
        }

        return gated.any { recipe ->
            val permission = recipe.permission
            recipe.output?.isSimilar(item) == true && permission != null && !player.hasPermission(permission)
        }
    }
}
