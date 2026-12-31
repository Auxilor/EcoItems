package wiki.ecohub.ecoitems.items.service

import wiki.ecohub.ecoitems.core.config.EcoItemsSettings
import wiki.ecohub.ecoitems.core.persistence.ItemKeys
import wiki.ecohub.ecoitems.materials.service.MaterialItems
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityPickupItemEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.ArmorMeta
import org.bukkit.inventory.meta.Damageable
import org.bukkit.inventory.meta.ItemMeta
import org.bukkit.persistence.PersistentDataType
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.game.entity.runOwned
import wiki.ecohub.game.item.fast

/**
 * Rebuilds items in player inventories from their current configs on join,
 * on pickup, and after a reload, so config changes reach items that are
 * already in circulation.
 *
 * Durability, anvil renames/relores, armor trims, extra enchantments, and
 * other plugins' persistent data survive the update.
 *
 * `updated`: The rebuilt stack, or null if the stack is not an EcoItem or already current.
 *
 * In `carryOver`: A rename is only "custom" if it differs from the name the config had
 * when this stack was last built - otherwise it's just the config default,
 * and the (possibly changed) fresh default should apply. Same idea for lore:
 * if it doesn't match the lore this stack was built with, something else
 * (another plugin, or a player) touched it, so leave it alone.
 *
 * In `rebuild`: Lore is compared and carried over as components. The legacy string form
 * cannot represent everything a component can, so going through it both
 * reports unchanged lore as customised and rewrites it into a shape that
 * no longer stacks with a freshly built item.
 *
 * In `carryOver`: Same idea again for trims: configs can set them via item components, but
 * a smithing table can also apply one, so only overwrite an untouched trim.
 *
 * In `carryOver`: replace = false: foreign keys copy over, ours stay authoritative.
 *
 * In `carryOver`: Player-added enchantments survive; config levels win on overlap.
 *
 * `isConfigLore`: Whether this lore is the item's config lore rather than something a player
 * or another plugin set. Items built before lore was tracked as components only have the legacy
 * baseline, and items already rewritten into the legacy shape match neither baseline, so both
 * are also compared through the legacy form - matching there means the lore is the config's,
 * just in a stale representation, and the freshly built lore should replace it.
 */
class ItemUpdater(
    private val plugin: EcoPlugin,
    private val settings: EcoItemsSettings,
    private val items: EcoItemService,
    private val materials: MaterialItems
) : Listener {
    private val enabled: Boolean
        get() = settings.autoUpdateItems

    @EventHandler
    fun onJoin(event: PlayerJoinEvent) {
        if (!enabled) {
            return
        }

        update(event.player.inventory)
        update(event.player.enderChest)
    }

    @EventHandler
    fun onPickup(event: EntityPickupItemEvent) {
        if (!enabled || event.entity !is Player) {
            return
        }

        val updated = updated(event.item.itemStack) ?: return
        event.item.itemStack = updated
    }

    fun updateOnlinePlayers() {
        if (!enabled) {
            return
        }

        for (player in Bukkit.getOnlinePlayers()) {
            player.runOwned(plugin) {
                update(player.inventory)
                update(player.enderChest)
            }
        }
    }

    private fun update(inventory: Inventory) {
        for (slot in 0 until inventory.size) {
            inventory.getItem(slot)?.let { updated(it) }?.let { inventory.setItem(slot, it) }
        }
    }

    private fun updated(stack: ItemStack): ItemStack? {
        val item = items.itemOf(stack)
        val fresh = item?.let { materials.withMaterialsOf(fresh = it.itemStack, source = stack) }
        val oldMeta = fresh?.let { stack.itemMeta }
        val freshMeta = oldMeta?.let { fresh.itemMeta }

        val rebuilt = if (fresh != null && oldMeta != null && freshMeta != null) {
            rebuild(stack, oldMeta, fresh, freshMeta)
        } else {
            null
        }

        return rebuilt?.takeUnless { it == stack }
    }

    private fun rebuild(stack: ItemStack, oldMeta: ItemMeta, fresh: ItemStack, freshMeta: ItemMeta): ItemStack {
        fresh.amount = stack.amount
        carryOver(oldMeta, freshMeta)

        val oldLore = stack.fast().getLoreComponents()
        val isCustomLore = oldLore.isNotEmpty() && !oldLore.isConfigLore(oldMeta, stack, fresh)

        fresh.itemMeta = freshMeta

        if (isCustomLore) {
            fresh.fast().setLoreComponents(oldLore)
        }

        return fresh
    }

    @Suppress("DEPRECATION")
    private fun carryOver(oldMeta: ItemMeta, freshMeta: ItemMeta) {
        if (oldMeta is Damageable && freshMeta is Damageable && oldMeta.hasDamage()) {
            freshMeta.damage = oldMeta.damage
        }

        val nameBaseline = oldMeta.persistentDataContainer.get(ItemKeys.baseDisplayName, PersistentDataType.STRING)
        val isRenamed = oldMeta.hasDisplayName() &&
            oldMeta.displayName.normalizeFormatting() != nameBaseline?.normalizeFormatting()
        if (isRenamed) {
            freshMeta.setDisplayName(oldMeta.displayName)
        }

        if (oldMeta is ArmorMeta && freshMeta is ArmorMeta) {
            val trimBaseline = oldMeta.persistentDataContainer.get(ItemKeys.baseTrim, PersistentDataType.STRING)
            val oldTrim = oldMeta.trim
            if (oldTrim != null && oldTrim.encoded() != trimBaseline) {
                freshMeta.trim = oldTrim
            }
        }

        oldMeta.persistentDataContainer.copyTo(freshMeta.persistentDataContainer, false)

        for ((enchantment, level) in oldMeta.enchants) {
            if (!freshMeta.hasEnchant(enchantment)) {
                freshMeta.addEnchant(enchantment, level, true)
            }
        }
    }

    private fun List<Component>.isConfigLore(
        oldMeta: ItemMeta,
        stack: ItemStack,
        fresh: ItemStack
    ): Boolean {
        val pdc = oldMeta.persistentDataContainer

        return this == fresh.fast().getLoreComponents() ||
            encoded() == pdc.get(ItemKeys.baseLoreComponents, PersistentDataType.STRING) ||
            isConfigLegacyLore(stack, fresh, pdc.get(ItemKeys.baseLore, PersistentDataType.STRING))
    }

    private fun isConfigLegacyLore(stack: ItemStack, fresh: ItemStack, baseline: String?): Boolean {
        val legacyLore = stack.fast().getLore().map { it.normalizeFormatting() }

        return legacyLore == fresh.fast().getLore().map { it.normalizeFormatting() } ||
            legacyLore == baseline?.run { split(LORE_SEPARATOR).map { it.normalizeFormatting() } }
    }
}
