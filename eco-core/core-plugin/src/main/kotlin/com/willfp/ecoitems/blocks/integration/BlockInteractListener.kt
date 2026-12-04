package com.willfp.ecoitems.blocks.integration

import com.willfp.ecoitems.blocks.service.EcoBlockService
import com.willfp.ecoitems.core.worldguard.WorldGuardFlags
import com.willfp.ecoitems.items.service.BrokenItems
import com.willfp.ecoitems.items.service.EcoItemService
import kotlin.random.Random
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.Material
import org.bukkit.Sound
import org.bukkit.SoundCategory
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

/** Clicking placed custom blocks: note block tuning, click effects and stripping. */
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
        if (event.action != Action.RIGHT_CLICK_BLOCK) {
            return
        }

        val block = event.clickedBlock ?: return
        if (block.type != Material.NOTE_BLOCK || blocks.at(block) == null) {
            return
        }

        val inventory = event.player.inventory
        if (event.player.isSneaking &&
            !(inventory.itemInMainHand.isEmptyStack && inventory.itemInOffHand.isEmptyStack)
        ) {
            return
        }

        event.setUseInteractedBlock(Event.Result.DENY)
    }

    /**
     * Denying the block use also skips the held item, so run its vanilla
     * use here: torches, buttons and the like go on custom note blocks as
     * they would on any solid block.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    fun onUseItemOnCustomBlock(event: PlayerInteractEvent) {
        if (event.action != Action.RIGHT_CLICK_BLOCK) {
            return
        }
        if (event.useInteractedBlock() != Event.Result.DENY || event.useItemInHand() == Event.Result.DENY) {
            return
        }

        val block = event.clickedBlock ?: return
        if (block.type != Material.NOTE_BLOCK || blocks.at(block) == null) {
            return
        }

        event.player.useItemOn(event.hand ?: return, block, event.blockFace, event.clickedPosition)
    }

    /** Punch / right-click effects on placed custom blocks. */
    @EventHandler
    fun onClickEffects(event: PlayerInteractEvent) {
        if (event.hand != EquipmentSlot.HAND) {
            return
        }

        val rightClick = when (event.action) {
            Action.RIGHT_CLICK_BLOCK -> true
            Action.LEFT_CLICK_BLOCK -> false
            else -> return
        }

        // Placing something is not a click on the block underneath.
        val holding = items.itemOf(event.item)
        if (rightClick && (holding?.block != null || holding?.furniture != null)) {
            return
        }

        val block = event.clickedBlock ?: return
        val placed = blocks.at(block) ?: return

        if (!worldGuard.test(event.player, block.location, WorldGuardFlags.BLOCK_INTERACT)) {
            return
        }

        placed.block.effects.dispatch(
            placed.block.effects.clickEvent(rightClick, event.player.isSneaking),
            event.player,
            block.location.add(0.5, 0.5, 0.5),
            block
        )
    }

    /** Right-clicking a custom log with an axe strips it, vanilla-style. */
    @EventHandler(priority = EventPriority.HIGH)
    fun onStrip(event: PlayerInteractEvent) {
        if (event.action != Action.RIGHT_CLICK_BLOCK || event.hand != EquipmentSlot.HAND) {
            return
        }

        val tool = event.item ?: return
        if (!tool.type.name.endsWith("_AXE")) {
            return
        }

        val block = event.clickedBlock ?: return
        val placed = blocks.at(block) ?: return
        val target = placed.block.stripsTo?.let { blocks.getBlock(it) } ?: return
        val player = event.player

        if (!ExternalAntigriefService.canBreakBlock(player, block)) {
            return
        }

        if (broken.isBroken(tool)) {
            event.isCancelled = true
            broken.sendBrokenMessage(player)
            return
        }

        // Keep the orientation when the stripped variant is directional too.
        val orientation = if (target.orientations.size == placed.block.orientations.size) {
            placed.orientation
        } else {
            0
        }
        val data = blocks.blockData(target, orientation) ?: return

        event.isCancelled = true
        block.setBlockData(data, false)
        block.world.playSound(
            block.location.add(0.5, 0.5, 0.5),
            Sound.ITEM_AXE_STRIP,
            SoundCategory.BLOCKS,
            1.0f,
            1.0f
        )
        player.swingMainHand()
        damageTool(player, tool)
    }

    /** One point of vanilla-style durability loss, honoring unbreaking. */
    private fun damageTool(player: Player, tool: ItemStack) {
        if (player.gameMode == GameMode.CREATIVE) {
            return
        }

        if ((tool.itemMeta as? Damageable)?.isUnbreakable != false) {
            return
        }

        val unbreaking = tool.getEnchantmentLevel(Enchantment.UNBREAKING)
        if (unbreaking > 0 && Random.nextInt(unbreaking + 1) != 0) {
            return
        }

        val damageEvent = PlayerItemDamageEvent(player, tool, 1)
        Bukkit.getPluginManager().callEvent(damageEvent)
        if (damageEvent.isCancelled) {
            return
        }

        val meta = tool.itemMeta as? Damageable ?: return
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
