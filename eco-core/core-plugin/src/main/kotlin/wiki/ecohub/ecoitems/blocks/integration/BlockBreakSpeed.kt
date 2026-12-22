package wiki.ecohub.ecoitems.blocks.integration

import wiki.ecohub.ecoitems.blocks.service.BlockBacking
import wiki.ecohub.ecoitems.blocks.service.EcoBlock
import wiki.ecohub.ecoitems.blocks.service.EcoBlockService
import wiki.ecohub.ecoitems.core.config.EcoItemsSettings
import wiki.ecohub.ecoitems.core.persistence.ItemKeys
import org.bukkit.attribute.AttributeModifier
import org.bukkit.enchantments.Enchantment
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockDamageAbortEvent
import org.bukkit.event.block.BlockDamageEvent
import org.bukkit.event.player.PlayerItemHeldEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.inventory.EquipmentSlotGroup
import org.bukkit.inventory.ItemStack
import wiki.ecohub.core.plugin.startup.Prerequisite
import wiki.ecohub.game.entity.getAttribute

/**
 * Custom hardness. The backing block has a fixed client-side break time, so
 * a transient block_break_speed attribute modifier rescales the player's
 * mining speed while they dig - the attribute syncs to the client, keeping
 * the crack animation honest. Spigot has no transient modifiers, so there
 * the modifier is a saved one, taken off again before the player can save.
 *
 * String blocks are insta-mine in vanilla, which no attribute can slow down,
 * so hardness only applies to noteblock and chorus backings.
 */
class BlockBreakSpeed(
    private val settings: EcoItemsSettings,
    private val blocks: EcoBlockService
) : Listener {
    private val key = ItemKeys.blockHardness

    /**
     * What vanilla thinks: axes speed up both backings.
     *
     * What the config wants: correct tools mine at their speed, others at hand speed.
     */
    @EventHandler(ignoreCancelled = true)
    fun onDamage(event: BlockDamageEvent) {
        val block = blocks.blockAt(event.block)?.block
        val isAdjustable = block != null && block.hardness >= 0 && block.backing != BlockBacking.STRINGBLOCK

        when {
            !isAdjustable -> Unit
            block.hardness == 0.0 -> event.instaBreak = true
            else -> adjustSpeed(event, block)
        }
    }

    private fun adjustSpeed(event: BlockDamageEvent, block: EcoBlock) {
        val tool = event.player.inventory.itemInMainHand
        val backingHardness = block.backing.vanillaHardness

        val actualSpeed = if (tool.type.name.endsWith("_AXE")) toolSpeed(tool) else 1.0
        val correct = block.correctTools.isEmpty() ||
            block.correctTools.any { tool.type.name.endsWith("_$it") }
        val desiredSpeed = if (correct && tool.type.name.contains("_")) toolSpeed(tool) else 1.0

        val factor = backingHardness / block.hardness * (desiredSpeed / actualSpeed)

        val attribute = event.player.getAttribute("minecraft:block_break_speed")
        if (attribute != null) {
            remove(event.player)
            val modifier = AttributeModifier(
                key,
                factor - 1.0,
                AttributeModifier.Operation.MULTIPLY_SCALAR_1,
                EquipmentSlotGroup.ANY
            )
            if (Prerequisite.HAS_PAPER.isMet) {
                attribute.addTransientModifier(modifier)
            } else {
                attribute.addModifier(modifier)
            }
        }
    }

    @EventHandler
    fun onAbort(event: BlockDamageAbortEvent) {
        remove(event.player)
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onBreak(event: BlockBreakEvent) {
        remove(event.player)
    }

    @EventHandler
    fun onHeldChange(event: PlayerItemHeldEvent) {
        remove(event.player)
    }

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) {
        remove(event.player)
    }

    private fun remove(player: Player) {
        val attribute = player.getAttribute("minecraft:block_break_speed") ?: return
        attribute.modifiers.filter { it.key == key }.forEach { attribute.removeModifier(it) }
    }

    private fun toolSpeed(tool: ItemStack): Double {
        val tier = tool.type.name.substringBefore("_").lowercase()
        val base = settings.toolSpeed(tier) ?: 1.0

        val efficiency = tool.getEnchantmentLevel(Enchantment.EFFICIENCY)
        return base + if (efficiency > 0) efficiency * efficiency + 1.0 else 0.0
    }
}
