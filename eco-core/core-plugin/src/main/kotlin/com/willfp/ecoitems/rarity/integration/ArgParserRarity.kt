package com.willfp.ecoitems.rarity.integration

import com.willfp.ecoitems.rarity.service.RarityService
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.ItemMeta
import wiki.ecohub.game.item.editItemMeta
import wiki.ecohub.game.item.lookup.LookupArgParser
import java.util.function.Predicate

class ArgParserRarity(private val rarities: RarityService) : LookupArgParser {
    override fun parseArguments(args: Array<out String>, item: ItemStack): Predicate<ItemStack>? {
        val rarityArg = args.firstOrNull { it.startsWith("rarity:") } ?: return null
        val rarity = rarities.find(rarityArg.split(":").getOrNull(1)) ?: return null

        item.editItemMeta<ItemMeta> { rarities.setStoredRarity(it.persistentDataContainer, rarity) }

        return Predicate { rarities.rarityOf(it) == rarity }
    }
}
