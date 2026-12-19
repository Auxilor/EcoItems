package wiki.ecohub.ecoitems.api.loot

import org.bukkit.inventory.ItemStack

/** One EcoItems fishing catch: the item that replaces the vanilla catch, and its XP. */
data class FishingRoll(
    /** The item caught. */
    val item: ItemStack,

    /** The XP given for the catch. */
    val experience: Int
)
