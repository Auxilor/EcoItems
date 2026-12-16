package com.willfp.ecoitems.pack

import com.willfp.eco.core.items.ThrownTridents
import com.willfp.ecoitems.EcoItemsPlugin
import com.willfp.ecoitems.items.ecoItem
import org.bukkit.NamespacedKey
import org.bukkit.inventory.ItemStack

/**
 * Custom trident models: eco shows a thrown trident as its item's throwing definition, in flight
 * and stuck in the ground.
 *
 * Needs Paper; on Spigot thrown tridents keep the vanilla model.
 */
object ThrownTridentModels {
    @Volatile
    private var throwingModelsById = emptyMap<String, NamespacedKey>()

    fun register(plugin: EcoItemsPlugin) {
        ThrownTridents.registerModelProvider(plugin, ::thrownModel)
    }

    fun update(assets: List<ItemPackAsset>) {
        throwingModelsById = assets
            .filter { it.throwingModelKey != null }
            .associate { it.id to NamespacedKey("ecoitems", "${it.id}_throwing") }
    }

    private fun thrownModel(itemStack: ItemStack): NamespacedKey? =
        itemStack.ecoItem?.run { throwingModelsById[id.key] }
}
