package wiki.ecohub.ecoitems.rarity.service

import wiki.ecohub.ecoitems.api.rarity.Rarity as ApiRarity
import net.kyori.adventure.text.Component
import org.bukkit.inventory.ItemStack
import wiki.ecohub.core.registry.KRegistrable
import wiki.ecohub.game.item.lookup.TestableItem

/** A rarity: the items it covers, its weight against other rarities, and the lore it adds. */
class Rarity(
    override val id: String,
    val items: List<TestableItem>,
    override val weight: Int,
    override val lore: List<String>,
    val loreComponents: List<Component>
) : KRegistrable, ApiRarity {
    fun matches(item: ItemStack): Boolean = items.any { it.matches(item) }

    override fun equals(other: Any?): Boolean = other is Rarity && other.id == this.id

    override fun hashCode(): Int = id.hashCode()
}
