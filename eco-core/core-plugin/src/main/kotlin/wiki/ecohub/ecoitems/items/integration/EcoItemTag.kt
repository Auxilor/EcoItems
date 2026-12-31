package wiki.ecohub.ecoitems.items.integration

import wiki.ecohub.ecoitems.items.service.EcoItemService
import org.bukkit.inventory.ItemStack
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.game.item.lookup.CustomItemTag
import wiki.ecohub.game.lookup.LookupKey

@LookupKey("#ecoitems:item")
class EcoItemTag(
    plugin: EcoPlugin,
    private val items: EcoItemService
) : CustomItemTag(plugin.createNamespacedKey("item")) {
    override fun matches(p0: ItemStack): Boolean = items.itemOf(p0) != null

    override fun getExampleItem(): ItemStack? = items.all().randomOrNull()?.itemStack
}
