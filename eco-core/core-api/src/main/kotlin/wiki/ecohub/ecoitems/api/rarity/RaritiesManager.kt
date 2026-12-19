package wiki.ecohub.ecoitems.api.rarity

import org.bukkit.inventory.ItemStack

/** Looks up rarities and the rarity of items. */
interface RaritiesManager {
    /** Every loaded rarity. */
    fun getRarities(): Collection<Rarity>

    /** The rarity with this id; null when none is loaded. */
    fun getRarity(id: String): Rarity?

    /** The rarity set as `default-rarity` in config.yml; null when unset or unknown. */
    fun getDefaultRarity(): Rarity?

    /** The rarity [item] shows: its stored rarity, else its item's configured one, else the heaviest match. */
    fun getRarity(item: ItemStack): Rarity?

    /** Stores [rarity] on [item], overriding any other; null clears it. Fires no event. */
    fun setRarity(item: ItemStack, rarity: Rarity?)
}
