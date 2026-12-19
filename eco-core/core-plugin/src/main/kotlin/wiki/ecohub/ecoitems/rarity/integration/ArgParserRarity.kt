package wiki.ecohub.ecoitems.rarity.integration

import wiki.ecohub.ecoitems.rarity.service.RarityService
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.ItemMeta
import wiki.ecohub.game.item.editItemMeta
import wiki.ecohub.game.item.lookup.LookupArgParser
import java.util.function.Predicate

class ArgParserRarity(private val rarities: RarityService) : LookupArgParser {
    override fun parseArguments(args: Array<out String>, item: ItemStack): Predicate<ItemStack>? {
        val rarityArg = args.firstOrNull { it.startsWith("rarity:") }
        val rarity = rarityArg?.let { rarities.find(it.split(":").getOrNull(1)) }

        if (rarity != null) {
            item.editItemMeta<ItemMeta> { rarities.setStoredRarity(it.persistentDataContainer, rarity) }
        }

        return rarity?.let { Predicate { stack -> rarities.rarityOf(stack) == it } }
    }
}
