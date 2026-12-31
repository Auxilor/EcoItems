package wiki.ecohub.ecoitems.loots.integration

import wiki.ecohub.ecoitems.loots.service.Loot
import wiki.ecohub.ecoitems.loots.service.LootService
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.enchantments.Enchantment
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import wiki.ecohub.game.drop.DropContribution
import wiki.ecohub.game.drop.DropContributor
import wiki.ecohub.rules.trigger.DropCause
import wiki.ecohub.rules.trigger.DropContext

/**
 * Injects loot configs into vanilla gameplay: block breaks, mob kills, and
 * fishing. Targets are resolved through eco's block lookup.
 *
 * Loot is contributed to libreforge's drop pipeline rather than dropped
 * directly, so it goes through the same effects as any other drop -
 * multiply_drops, cancel_drops, telekinesis, and the rest - and the drop
 * trigger still fires only once per break, kill, or catch.
 *
 * In `rolls`: Fishing loot replaces the catch rather than adding to it, which a
 * contribution can't express - see LootFishingListener.
 */
class LootContributor(private val loots: LootService) : DropContributor {
    override fun contribute(
        cause: DropCause,
        context: DropContext,
        location: Location
    ): DropContribution {
        val player = context.player
        val canLoot = player != null && player.gameMode != GameMode.CREATIVE && player.gameMode != GameMode.SPECTATOR

        return if (canLoot) roll(cause, context, player) else DropContribution.EMPTY
    }

    private fun roll(cause: DropCause, context: DropContext, player: Player): DropContribution {
        val items = mutableListOf<ItemStack>()
        var xp = 0

        for (loot in loots.all().filter { it.rolls(cause, context, player) }) {
            val fortune = if (loot.fortune && cause == DropCause.BLOCK) {
                context.tool?.getEnchantmentLevel(Enchantment.FORTUNE) ?: 0
            } else {
                0
            }
            val looting = if (loot.looting && cause == DropCause.ENTITY) {
                player.inventory.itemInMainHand.getEnchantmentLevel(Enchantment.LOOTING)
            } else {
                0
            }

            items += loots.rollItems(loot, fortune, looting)
            if (!loot.xp.isEmpty()) {
                xp += loot.xp.random().coerceAtLeast(0)
            }
        }

        return DropContribution(items, xp)
    }

    private fun Loot.rolls(
        cause: DropCause,
        context: DropContext,
        player: Player
    ): Boolean = when {
        cause == DropCause.BLOCK -> context.block?.let { rollsForBlock(it, player) } == true
        cause == DropCause.ENTITY -> context.entity?.let { rollsForEntity(it, player) } == true
        else -> false
    }
}
