package wiki.ecohub.ecoitems.pack.integration

import wiki.ecohub.ecoitems.items.service.EcoItemService
import wiki.ecohub.ecoitems.pack.service.build.ItemPackAsset
import org.bukkit.NamespacedKey
import org.bukkit.inventory.ItemStack
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.game.item.ThrownTridents

/**
 * Custom trident models: eco shows a thrown trident as its item's throwing definition, in flight
 * and stuck in the ground.
 *
 * Needs Paper; on Spigot thrown tridents keep the vanilla model.
 */
class ThrownTridentModels(
    private val plugin: EcoPlugin,
    private val items: EcoItemService
) {
    @Volatile
    private var throwingModelsById = emptyMap<String, NamespacedKey>()

    fun register() {
        ThrownTridents.registerModelProvider(plugin, ::thrownModel)
    }

    fun update(assets: List<ItemPackAsset>) {
        throwingModelsById = assets
            .filter { it.throwingModelKey != null }
            .associate { it.id to NamespacedKey("ecoitems", "${it.id}_throwing") }
    }

    private fun thrownModel(itemStack: ItemStack): NamespacedKey? =
        items.itemOf(itemStack)?.run { throwingModelsById[id.key] }
}
