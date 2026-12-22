package wiki.ecohub.ecoitems.blocks.integration

import wiki.ecohub.ecoitems.core.world.center
import wiki.ecohub.ecoitems.blocks.service.EcoBlock
import wiki.ecohub.ecoitems.blocks.service.EcoBlockService
import wiki.ecohub.ecoitems.blocks.service.PlacedBlock
import wiki.ecohub.ecoitems.core.worldguard.WorldGuardFlags
import wiki.ecohub.ecoitems.items.service.BrokenItems
import wiki.ecohub.ecoitems.items.service.EcoItemService
import kotlin.random.Random
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.Material
import org.bukkit.Sound
import org.bukkit.SoundCategory
import org.bukkit.block.Block
import org.bukkit.enchantments.Enchantment
import org.bukkit.entity.Player
import org.bukkit.event.Event
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerItemDamageEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.Damageable
import wiki.ecohub.game.entity.player.useItemOn
import wiki.ecohub.game.item.isEmptyStack
import wiki.ecohub.provider.protection.ExternalAntigriefService

/**
 * Clicking placed custom blocks: note block tuning, click effects and stripping.
 *
 * In `onClickEffects`: placing something is not a click on the block underneath.
 *
 * In `strip`: keep the orientation when the stripped variant is directional too.
 *
 * `damageTool`: One point of vanilla-style durability loss, honoring unbreaking.
 */
class BlockInteractListener(
    private val blocks: EcoBlockService,
    private val items: EcoItemService,
    private val broken: BrokenItems,
    private val worldGuard: WorldGuardFlags
) : Listener {
    /**
     * Right-clicking a custom note block would tune it - deny the vanilla
     * block use. The other backings have no block use, and sneaking with an
     * item skips it in vanilla, so those clicks are left alone.
     */
    @EventHandler(priority = EventPriority.LOWEST)
    fun onInteractCustomBlock(event: PlayerInteractEvent) {
        val block = event.clickedBlock?.takeIf { event.action == Action.RIGHT_CLICK_BLOCK && isCustomNoteBlock(it) }
        val inventory = event.player.inventory
        val isHolding = !(inventory.itemInMainHand.isEmptyStack && inventory.itemInOffHand.isEmptyStack)

        if (block != null && !(event.player.isSneaking && isHolding)) {
            event.setUseInteractedBlock(Event.Result.DENY)
        }
    }

    /**
     * Denying the block use also skips the held item, so run its vanilla
     * use here: torches, buttons and the like go on custom note blocks as
     * they would on any solid block.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    fun onUseItemOnCustomBlock(event: PlayerInteractEvent) {
        val isDeniedBlockUse = event.action == Action.RIGHT_CLICK_BLOCK &&
            event.useInteractedBlock() == Event.Result.DENY &&
            event.useItemInHand() != Event.Result.DENY
        val block = event.clickedBlock?.takeIf { isDeniedBlockUse && isCustomNoteBlock(it) }
        val hand = event.hand

        if (block != null && hand != null) {
            event.player.useItemOn(hand, block, event.blockFace, event.clickedPosition)
        }
    }

    /** Punch / right-click effects on placed custom blocks. */
    @EventHandler
    fun onClickEffects(event: PlayerInteractEvent) {
        val rightClick = event.action == Action.RIGHT_CLICK_BLOCK
        val isBlockClick = event.hand == EquipmentSlot.HAND && (rightClick || event.action == Action.LEFT_CLICK_BLOCK)
        val holding = if (isBlockClick && rightClick) items.itemOf(event.item) else null
        val isPlacing = holding?.block != null || holding?.furniture != null
        val block = event.clickedBlock?.takeIf { isBlockClick && !isPlacing }
        val placed = block?.let { blocks.blockAt(it) }

        if (block != null && placed != null &&
            worldGuard.test(event.player, block.location, WorldGuardFlags.BLOCK_INTERACT)
        ) {
            placed.block.effects.dispatch(
                placed.block.effects.clickEvent(rightClick, event.player.isSneaking),
                event.player,
                block.center,
                block
            )
        }
    }

    /** Right-clicking a custom log with an axe strips it, vanilla-style. */
    @EventHandler(priority = EventPriority.HIGH)
    fun onStrip(event: PlayerInteractEvent) {
        val isAxeClick = event.action == Action.RIGHT_CLICK_BLOCK && event.hand == EquipmentSlot.HAND
        val tool = event.item?.takeIf { isAxeClick && it.type.name.endsWith("_AXE") }
        val clicked = tool?.let { event.clickedBlock }
        val placed = clicked?.let { blocks.blockAt(it) }
        val target = placed?.run { block.stripsTo }?.let { blocks.getBlock(it) }

        val isStrippable = tool != null && clicked != null && placed != null && target != null
        if (isStrippable && ExternalAntigriefService.canBreakBlock(event.player, clicked)) {
            strip(event, tool, clicked, placed, target)
        }
    }

    private fun strip(
        event: PlayerInteractEvent,
        tool: ItemStack,
        block: Block,
        placed: PlacedBlock,
        target: EcoBlock
    ) {
        val player = event.player
        val isBroken = broken.isBroken(tool)
        val orientation = if (target.orientations.size == placed.block.orientations.size) placed.orientation else 0
        val data = if (isBroken) null else blocks.blockData(target, orientation)

        if (isBroken) {
            event.isCancelled = true
            broken.sendBrokenMessage(player)
        }

        if (data != null) {
            event.isCancelled = true
            block.setBlockData(data, false)
            block.world.playSound(block.center, Sound.ITEM_AXE_STRIP, SoundCategory.BLOCKS, 1.0f, 1.0f)
            player.swingMainHand()
            damageTool(player, tool)
        }
    }

    private fun isCustomNoteBlock(block: Block): Boolean =
        block.type == Material.NOTE_BLOCK && blocks.blockAt(block) != null

    private fun damageTool(player: Player, tool: ItemStack) {
        val isBreakable = (tool.itemMeta as? Damageable)?.isUnbreakable == false
        val unbreaking = tool.getEnchantmentLevel(Enchantment.UNBREAKING)
        val canDamage = player.gameMode != GameMode.CREATIVE && isBreakable &&
            (unbreaking <= 0 || Random.nextInt(unbreaking + 1) == 0)

        if (canDamage) {
            applyDamage(player, tool)
        }
    }

    private fun applyDamage(player: Player, tool: ItemStack) {
        val damageEvent = PlayerItemDamageEvent(player, tool, 1)
        Bukkit.getPluginManager().callEvent(damageEvent)
        val meta = if (damageEvent.isCancelled) null else tool.itemMeta as? Damageable

        if (meta != null) {
            meta.damage += damageEvent.damage
            val max = if (meta.hasMaxDamage()) meta.maxDamage else tool.type.maxDurability.toInt()
            if (meta.damage >= max) {
                tool.amount = 0
                player.world.playSound(player.location, Sound.ENTITY_ITEM_BREAK, SoundCategory.PLAYERS, 1.0f, 1.0f)
            } else {
                tool.itemMeta = meta
            }
        }
    }
}
