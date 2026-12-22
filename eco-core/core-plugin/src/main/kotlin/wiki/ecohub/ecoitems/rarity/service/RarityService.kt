package wiki.ecohub.ecoitems.rarity.service

import wiki.ecohub.ecoitems.api.rarity.RaritiesManager
import wiki.ecohub.ecoitems.api.rarity.Rarity as ApiRarity
import wiki.ecohub.ecoitems.core.config.EcoItemsSettings
import wiki.ecohub.ecoitems.core.persistence.ItemKeys
import wiki.ecohub.ecoitems.core.registry.ConfigDrivenRegistry
import java.time.Duration
import java.util.Optional
import kotlin.jvm.optionals.getOrNull
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataContainer
import org.bukkit.persistence.PersistentDataType
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.data.cache.EcoCache
import wiki.ecohub.game.item.HashedItem
import wiki.ecohub.game.item.fast

/** Rarity lookups, and which rarity an item stack has. */
class RarityService(
    private val plugin: EcoPlugin,
    private val settings: EcoItemsSettings,
    private val rarities: ConfigDrivenRegistry<Rarity>,
    private val configuredRarity: (ItemStack) -> Rarity?
) : RaritiesManager {
    private val cache = EcoCache.builder<HashedItem, Optional<Rarity>>()
        .expireAfterAccess(Duration.ofSeconds(5))
        .build()

    fun find(id: String?): Rarity? = rarities.find(id)

    /** The stored rarity, else the item's configured one, else the heaviest rarity whose items match. */
    fun rarityOf(item: ItemStack): Rarity? {
        val stored = storedRarity(item.fast().persistentDataContainer)
        val configured = configuredRarity(item)

        return cache.get(HashedItem.from(item)) {
            Optional.ofNullable(
                stored ?: configured ?: getRarities()
                    .sortedByDescending { rarity -> rarity.weight }
                    .firstOrNull { rarity -> rarity.matches(item) }
            )
        }.getOrNull()
    }

    fun storedRarity(container: PersistentDataContainer): Rarity? =
        find(container.get(ItemKeys.rarity, PersistentDataType.STRING))

    fun setStoredRarity(container: PersistentDataContainer, rarity: Rarity?) {
        if (rarity != null) {
            container.set(ItemKeys.rarity, PersistentDataType.STRING, rarity.id)
        } else {
            container.remove(ItemKeys.rarity)
        }
    }

    fun invalidate() {
        cache.invalidateAll()
    }

    /** Warns about a missing default rarity, and a rarity whose id clashes with the item tag. */
    fun validate() {
        if (getDefaultRarity() == null) {
            plugin.logger.warning(
                "Invalid rarity.default '${settings.defaultRarity}': no rarity with that ID is loaded"
            )
        }

        if (find("item") != null) {
            plugin.logger.warning("Rarity ID 'item' clashes with the ecoitems:item tag, rename it")
        }
    }

    override fun getRarities(): Collection<Rarity> = rarities.all()

    override fun getRarity(id: String): Rarity? = find(id)

    override fun getDefaultRarity(): Rarity? = find(settings.defaultRarity)

    override fun getRarity(item: ItemStack): Rarity? = rarityOf(item)

    override fun setRarity(item: ItemStack, rarity: ApiRarity?) {
        item.itemMeta = item.itemMeta?.apply { setStoredRarity(persistentDataContainer, find(rarity?.id)) }
    }
}
