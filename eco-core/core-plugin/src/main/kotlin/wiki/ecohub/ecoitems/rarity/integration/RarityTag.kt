package wiki.ecohub.ecoitems.rarity.integration

import wiki.ecohub.ecoitems.rarity.service.Rarity
import wiki.ecohub.ecoitems.rarity.service.RarityService
import org.bukkit.inventory.ItemStack
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.game.item.lookup.CustomItemTag
import wiki.ecohub.game.lookup.LookupKey

@LookupKey("#ecoitems:<rarity>")
class RarityTag(
    plugin: EcoPlugin,
    private val rarity: Rarity,
    private val rarities: RarityService
) : CustomItemTag(plugin.createNamespacedKey(rarity.id)) {
    override fun matches(p0: ItemStack): Boolean = rarities.rarityOf(p0) == rarity

    override fun getExampleItem(): ItemStack? = rarity.items.randomOrNull()?.getItem()
}
