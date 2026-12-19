package wiki.ecohub.ecoitems.items.service

import wiki.ecohub.ecoitems.core.persistence.ItemKeys
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.Damageable
import org.bukkit.persistence.PersistentDataType
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.game.entity.player.asAudience
import wiki.ecohub.ui.text.formatEco
import wiki.ecohub.ui.text.toComponent

/**
 * Items with keep-when-broken stop at their last point of durability instead of breaking. While
 * broken they can't break blocks and their attacks deal one damage, until they are repaired.
 */
class BrokenItems(
    private val plugin: EcoPlugin,
    private val items: EcoItemService
) {
    fun isBroken(stack: ItemStack?): Boolean = stack?.let { damageLeft(it) }?.let { it <= 0 } == true

    /** The damage [stack] can still take before it breaks, or null if it doesn't keep when broken. */
    fun damageLeft(stack: ItemStack): Int? {
        val meta = stack.itemMeta as? Damageable
        if (items.itemOf(stack)?.keepsWhenBroken != true || meta == null) {
            return null
        }

        val maxDamage = if (meta.hasMaxDamage()) meta.maxDamage else stack.type.maxDurability.toInt()
        return (maxDamage - 1 - meta.damage).takeIf { maxDamage > 0 }
    }

    fun isFiredFromBroken(projectile: Entity): Boolean =
        projectile.persistentDataContainer.has(ItemKeys.firedFromBroken)

    fun markFiredFromBroken(projectile: Entity) {
        projectile.persistentDataContainer.set(ItemKeys.firedFromBroken, PersistentDataType.BOOLEAN, true)
    }

    fun sendBrokenMessage(player: Player) {
        player.asAudience().sendActionBar(
            plugin.langYml.getString("messages.item-broken").formatEco().toComponent()
        )
    }
}
