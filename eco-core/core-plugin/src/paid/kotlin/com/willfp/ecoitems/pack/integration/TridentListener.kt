package com.willfp.ecoitems.pack.integration

import com.willfp.ecoitems.items.service.EcoItemService
import com.willfp.ecoitems.pack.service.build.ItemPackAsset
import org.bukkit.entity.Trident
import org.bukkit.inventory.ItemStack
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.entity.ProjectileHitEvent
import org.bukkit.event.entity.ProjectileLaunchEvent
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.game.item.withComponents

/**
 * Custom trident models: there's no client-side "is thrown" property, so a
 * thrown trident's item_model component is swapped to the item's throwing
 * definition in flight, and restored when it lands (so pickup returns the
 * item with its normal model).
 *
 * Reading the projectile's item needs Paper; on Spigot thrown tridents just
 * keep the held model.
 *
 * `throwingModels`: Item id -> throwing definition key, rebuilt each reload.
 */
class TridentListener(
    private val plugin: EcoPlugin,
    private val items: EcoItemService
) : Listener {
    @Volatile
    private var throwingModels = emptyMap<String, String>()

    fun update(assets: List<ItemPackAsset>) {
        throwingModels = assets
            .filter { it.throwing != null }
            .associate { it.id to "ecoitems:${it.id}_throwing" }
    }

    @EventHandler(ignoreCancelled = true)
    fun onLaunch(event: ProjectileLaunchEvent) {
        val trident = event.entity as? Trident ?: return

        swapModel(trident) { id -> throwingModels[id] }
    }

    /**
     * Back to the item's own definition once landed.
     */
    @EventHandler(ignoreCancelled = true)
    fun onHit(event: ProjectileHitEvent) {
        val trident = event.entity as? Trident ?: return

        swapModel(trident) { id -> if (id in throwingModels) "ecoitems:$id" else null }
    }

    private fun swapModel(trident: Trident, model: (String) -> String?) {
        val stack = runCatching { trident.item }.getOrNull()
        val id = stack?.let { items.itemOf(it) }?.run { id.key }
        val key = id?.let(model)

        if (stack != null && id != null && key != null) {
            swapModel(trident, stack, id, key)
        }
    }

    private fun swapModel(trident: Trident, stack: ItemStack, id: String, key: String) {
        val result = stack.withComponents(mapOf("minecraft:item_model" to key))

        for (error in result.errors) {
            plugin.logger.warning("Could not swap thrown trident model for $id: $error")
        }

        runCatching { trident.item = result.item }
    }
}
