package wiki.ecohub.ecoitems.api.item

import wiki.ecohub.ecoitems.api.rarity.Rarity
import org.bukkit.NamespacedKey
import org.bukkit.inventory.ItemStack

/** A custom item loaded from the items folder. */
interface EcoItem {
    /** The item's key, `ecoitems:<id>`. */
    val id: NamespacedKey

    /** A fresh copy of the item. */
    val itemStack: ItemStack

    /** The configured display name, with colour codes; null to keep the base item's name. */
    val displayName: String?

    /** The configured lore lines, with colour codes. */
    val lore: List<String>

    /** The configured rarity; null when the rarity comes from matching or the default. */
    val rarity: Rarity?
}
