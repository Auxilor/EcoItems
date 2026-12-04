package com.willfp.ecoitems.rarity.service

import com.willfp.ecoitems.core.config.EcoItemsSettings
import com.willfp.ecoitems.core.persistence.ItemKeys
import com.willfp.ecoitems.core.registry.ConfigDrivenRegistry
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
) {
    private val cache = EcoCache.builder<HashedItem, Optional<Rarity>>()
        .expireAfterAccess(Duration.ofSeconds(5))
        .build()

    fun all(): Collection<Rarity> = rarities.all()

    fun find(id: String?): Rarity? = rarities.find(id)

    val defaultRarity: Rarity?
        get() = find(settings.defaultRarity)

    /** The stored rarity, else the item's configured one, else the heaviest rarity whose items match. */
    fun rarityOf(item: ItemStack): Rarity? {
        val stored = storedRarity(item.fast().persistentDataContainer)
        val configured = configuredRarity(item)

        return cache.get(HashedItem.of(item)) {
            Optional.ofNullable(
                stored ?: configured ?: all()
                    .sortedByDescending { it.weight }
                    .firstOrNull { it.matches(item) }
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
        if (defaultRarity == null) {
            plugin.logger.warning(
                "Invalid rarity.default '${settings.defaultRarity}': no rarity with that ID is loaded"
            )
        }

        if (find("item") != null) {
            plugin.logger.warning("Rarity ID 'item' clashes with the ecoitems:item tag, rename it")
        }
    }
}
