package com.willfp.ecoitems.rarity.service

import net.kyori.adventure.text.Component
import org.bukkit.inventory.ItemStack
import wiki.ecohub.core.registry.KRegistrable
import wiki.ecohub.game.item.lookup.TestableItem

/** A rarity: the items it covers, its weight against other rarities, and the lore it adds. */
class Rarity(
    override val id: String,
    val items: List<TestableItem>,
    val weight: Int,
    val lore: List<String>,
    val loreComponents: List<Component>
) : KRegistrable {
    fun matches(item: ItemStack): Boolean = items.any { it.matches(item) }

    override fun equals(other: Any?): Boolean = other is Rarity && other.id == this.id

    override fun hashCode(): Int = id.hashCode()
}
