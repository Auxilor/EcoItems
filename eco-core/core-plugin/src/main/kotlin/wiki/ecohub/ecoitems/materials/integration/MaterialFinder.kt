package wiki.ecohub.ecoitems.materials.integration

import wiki.ecohub.ecoitems.items.service.EcoItemService
import wiki.ecohub.ecoitems.materials.service.MaterialService
import org.bukkit.inventory.ItemStack
import wiki.ecohub.rules.holder.slot.ItemHolderFinder
import wiki.ecohub.rules.holder.slot.SlotType

/** Makes each material in a modular item's slots a holder, active while the item is. */
class MaterialFinder(
    private val items: EcoItemService,
    private val materials: MaterialService,
    private val holders: MaterialHolders
) : ItemHolderFinder<MaterialHolder>() {
    override fun find(item: ItemStack): List<MaterialHolder> {
        val ecoItem = items.itemOf(item) ?: return emptyList()

        return materials.getModularMaterials(item).map { (slotId, material) -> holders.get(material, slotId, ecoItem) }
    }

    override fun isValidInSlot(holder: MaterialHolder, slot: SlotType): Boolean = holder.item.slot.isOrContains(slot)
}
