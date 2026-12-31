package wiki.ecohub.ecoitems.items.integration

import wiki.ecohub.ecoitems.items.service.EcoItem
import wiki.ecohub.ecoitems.items.service.EcoItemService
import org.bukkit.inventory.ItemStack
import wiki.ecohub.rules.holder.slot.ItemHolderFinder
import wiki.ecohub.rules.holder.slot.SlotType

class EcoItemFinder(private val items: EcoItemService) : ItemHolderFinder<EcoItem>() {
    override fun find(item: ItemStack): List<EcoItem> = listOfNotNull(items.itemOf(item))

    override fun isValidInSlot(holder: EcoItem, slot: SlotType): Boolean = holder.slot.isOrContains(slot)
}
