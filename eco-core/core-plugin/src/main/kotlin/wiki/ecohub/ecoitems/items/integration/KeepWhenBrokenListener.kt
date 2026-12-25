package wiki.ecohub.ecoitems.items.integration

import wiki.ecohub.ecoitems.items.service.BrokenItems
import org.bukkit.entity.AbstractArrow
import org.bukkit.entity.Player
import org.bukkit.entity.Trident
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.entity.EntityShootBowEvent
import org.bukkit.event.player.PlayerItemDamageEvent
import org.bukkit.inventory.ItemStack
import wiki.ecohub.core.plugin.startup.Prerequisite

/** Stops keep-when-broken items at their last point of durability, and weakens them while broken. */
class KeepWhenBrokenListener(private val broken: BrokenItems) : Listener {
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onItemDamage(event: PlayerItemDamageEvent) {
        val damageLeft = broken.damageLeft(event.item) ?: return

        if (event.damage >= damageLeft) {
            event.damage = damageLeft.coerceAtLeast(0)
            event.isCancelled = event.damage == 0
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onBreak(event: BlockBreakEvent) {
        if (broken.isBroken(event.player.inventory.itemInMainHand)) {
            event.isCancelled = true
            broken.sendBrokenMessage(event.player)
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onAttack(event: EntityDamageByEntityEvent) {
        val damager = event.damager
        val weapon = when (damager) {
            is Player -> damager.inventory.itemInMainHand
            is Trident -> damager.item.takeUnless { Prerequisite.HAS_PAPER.isMet }
            is AbstractArrow -> weaponOf(damager)
            else -> null
        }

        if (broken.isBroken(weapon) || broken.isFiredFromBroken(damager)) {
            event.damage = BROKEN_ATTACK_DAMAGE
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onShoot(event: EntityShootBowEvent) {
        if (broken.isBroken(event.bow)) {
            broken.markFiredFromBroken(event.projectile)
        }
    }

    // Spigot throws for an arrow that was not shot from a weapon, such as a dispenser's.
    private fun weaponOf(arrow: AbstractArrow): ItemStack? = try {
        arrow.weapon
    } catch (_: NullPointerException) {
        null
    }

    private companion object {
        const val BROKEN_ATTACK_DAMAGE = 1.0
    }
}
