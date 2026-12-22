package wiki.ecohub.ecoitems.items.service

import wiki.ecohub.ecoitems.api.item.EcoItem as ApiEcoItem
import wiki.ecohub.ecoitems.api.item.EcoItemsManager
import wiki.ecohub.ecoitems.core.persistence.ItemKeys
import wiki.ecohub.ecoitems.core.registry.ConfigDrivenRegistry
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import wiki.ecohub.game.item.FastItemStack
import wiki.ecohub.game.item.fast

/** Item lookups, and which EcoItem a stack is. */
class EcoItemService(
    private val items: ConfigDrivenRegistry<EcoItem>
) : EcoItemsManager {
    fun all(): Collection<EcoItem> = items.all()

    fun find(id: String?): EcoItem? = items.find(id)

    override fun getItems(): Collection<EcoItem> = all()

    override fun getItem(id: String): EcoItem? = find(id)

    override fun getItem(stack: ItemStack): EcoItem? = itemOf(stack)

    override fun createItem(item: ApiEcoItem, amount: Int): ItemStack = item.itemStack.apply { this.amount = amount }

    /** The EcoItem [stack] is, or null for any other item. */
    fun itemOf(stack: ItemStack?): EcoItem? = stack?.let { itemOf(it.fast()) }

    /** The EcoItem [stack] is; moves an EcoWeapons id onto the EcoItems key on the way. */
    fun itemOf(stack: FastItemStack): EcoItem? {
        val container = stack.persistentDataContainer

        val legacyId = container.get(ItemKeys.legacyItem, PersistentDataType.STRING)
        if (legacyId != null) {
            container.remove(ItemKeys.legacyItem)
            container.set(ItemKeys.item, PersistentDataType.STRING, legacyId)
        }

        return find(container.get(ItemKeys.item, PersistentDataType.STRING))
    }
}
