package wiki.ecohub.ecoitems.api.item

import org.bukkit.inventory.ItemStack

/** Looks up and creates custom items. */
interface EcoItemsManager {
    /** Every loaded item. */
    fun getItems(): Collection<EcoItem>

    /** The item with this id (without the `ecoitems:` namespace). */
    fun getItem(id: String): EcoItem?

    /** The item [stack] is; null for any other item. */
    fun getItem(stack: ItemStack): EcoItem?

    /** [amount] of [item], as `/ecoitems give` makes without material arguments. Fires no event. */
    fun createItem(item: EcoItem, amount: Int): ItemStack
}
