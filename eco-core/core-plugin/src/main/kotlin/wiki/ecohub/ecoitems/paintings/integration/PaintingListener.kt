package wiki.ecohub.ecoitems.paintings.integration

import wiki.ecohub.ecoitems.items.service.EcoItemService
import wiki.ecohub.ecoitems.paintings.service.PaintingService
import org.bukkit.GameMode
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.Sound
import org.bukkit.entity.Painting
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.hanging.HangingBreakByEntityEvent
import org.bukkit.event.hanging.HangingBreakEvent
import org.bukkit.inventory.ItemStack
import wiki.ecohub.core.registry.keyOf
import wiki.ecohub.game.item.withComponents

/**
 * Vanilla drops a plain painting item when a painting breaks, losing the
 * variant - for our registered variants, drop the matching custom item (or a
 * painting that keeps the variant) instead.
 */
class PaintingListener(
    private val paintings: PaintingService,
    private val items: EcoItemService
) : Listener {
    @EventHandler(ignoreCancelled = true)
    fun onBreak(event: HangingBreakEvent) {
        val painting = event.entity as? Painting ?: return
        val key = variantOf(painting) ?: return

        if (key.namespace == "ecoitems" && paintings.find(key.key) != null) {
            event.isCancelled = true
            painting.remove()
            painting.world.playSound(painting.location, Sound.ENTITY_PAINTING_BREAK, 1f, 1f)

            val remover = (event as? HangingBreakByEntityEvent)?.remover
            if ((remover as? Player)?.gameMode != GameMode.CREATIVE) {
                painting.world.dropItemNaturally(painting.location, itemFor(key))
            }
        }
    }

    /**
     * Null for a custom variant on old Spigot versions, which throw an exception for it. Items cannot
     * hold a variant there either, so the plain painting drops.
     */
    private fun variantOf(painting: Painting): NamespacedKey? = try {
        keyOf(painting.art)
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun itemFor(variant: NamespacedKey): ItemStack {
        for (item in items.all()) {
            val components = item.config.getSubsection("item").getSubsection("components")
            val matches = components.getKeys(false).any { component ->
                component.removePrefix("minecraft:") == "painting/variant" &&
                    components.getStringOrNull(component) == variant.toString()
            }
            if (matches) {
                return item.itemStack
            }
        }

        return ItemStack(Material.PAINTING)
            .withComponents(mapOf("minecraft:painting/variant" to variant.toString()))
            .item
    }
}
