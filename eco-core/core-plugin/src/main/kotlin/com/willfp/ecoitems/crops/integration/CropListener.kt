package com.willfp.ecoitems.crops.integration

import com.willfp.ecoitems.blocks.service.BlockPlacements
import com.willfp.ecoitems.blocks.service.EcoBlockService
import com.willfp.ecoitems.core.content.ContentEvent
import com.willfp.ecoitems.crops.service.CropTracker
import com.willfp.ecoitems.items.service.EcoItemService
import org.bukkit.GameMode
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.SoundCategory
import org.bukkit.block.BlockFace
import org.bukkit.event.Event
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.inventory.EquipmentSlot
import wiki.ecohub.provider.protection.ExternalAntigriefService

/**
 * Planting, bonemealing, and cleanup for custom crops. Growth itself runs in
 * [CropTracker]; breaking goes through the normal custom-block break path
 * (which routes crop drops by stage).
 */
class CropListener(
    private val blocks: EcoBlockService,
    private val items: EcoItemService,
    private val placements: BlockPlacements,
    private val crops: CropTracker
) : Listener {
    @EventHandler(priority = EventPriority.HIGH)
    fun onPlant(event: PlayerInteractEvent) {
        if (event.action != Action.RIGHT_CLICK_BLOCK || event.hand != EquipmentSlot.HAND) {
            return
        }
        if (event.useItemInHand() == Event.Result.DENY) {
            return
        }

        val item = event.item ?: return
        val crop = items.itemOf(item)?.crop ?: return
        val against = event.clickedBlock ?: return
        val player = event.player

        if (!placements.enabledIn(against.world)) {
            return
        }

        // Seeds never place their base item.
        event.isCancelled = true

        if (event.blockFace != BlockFace.UP) {
            return
        }

        val supported = if (crop.requiresFarmland) {
            against.type == Material.FARMLAND
        } else {
            against.type.isSolid
        }
        if (!supported) {
            return
        }

        val target = against.getRelative(BlockFace.UP)
        if (!placements.isReplaceable(target)) {
            return
        }

        if (!ExternalAntigriefService.canPlaceBlock(player, target)) {
            return
        }
        if (!placements.passesPlacementCooldown(player)) {
            return
        }

        val data = blocks.blockData(crop.block, 0) ?: return

        val previousState = target.state
        target.setBlockData(data, false)

        val placeEvent = BlockPlaceEvent(target, previousState, against, item, player, true, event.hand!!)
        if (!placements.callPlaceEvent(placeEvent, crop.block.id)) {
            previousState.update(true, false)
            return
        }

        if (player.gameMode != GameMode.CREATIVE) {
            item.amount -= 1
        }
        player.swingMainHand()

        crop.block.effects.dispatch(ContentEvent.PLACE, player, target.location.add(0.5, 0.5, 0.5), target)
        target.world.playSound(
            target.location.add(0.5, 0.5, 0.5),
            crop.block.sounds?.place ?: "minecraft:item.crop.plant",
            SoundCategory.BLOCKS,
            1.0f,
            1.0f
        )

        crops.add(target)
    }

    @EventHandler(priority = EventPriority.HIGH)
    fun onBonemeal(event: PlayerInteractEvent) {
        if (event.action != Action.RIGHT_CLICK_BLOCK || event.hand != EquipmentSlot.HAND) {
            return
        }

        val item = event.item ?: return
        if (item.type != Material.BONE_MEAL) {
            return
        }

        val block = event.clickedBlock ?: return
        val placed = blocks.at(block) ?: return
        val crop = placed.block.crop ?: return

        event.isCancelled = true

        if (!crop.bonemeal || placed.orientation >= crop.stages.lastIndex) {
            return
        }

        blocks.blockData(placed.block, placed.orientation + 1)?.let { block.setBlockData(it, false) }
        crops.resetTimer(block)

        if (event.player.gameMode != GameMode.CREATIVE) {
            item.amount -= 1
        }
        event.player.swingMainHand()
        block.world.spawnParticle(Particle.HAPPY_VILLAGER, block.location.add(0.5, 0.5, 0.5), 12, 0.3, 0.3, 0.3)
        block.world.playSound(
            block.location.add(0.5, 0.5, 0.5),
            "minecraft:item.bone_meal.use",
            SoundCategory.BLOCKS,
            1.0f,
            1.0f
        )
    }

    /** Player breaks are handled by the block path; just forget the crop. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onBreak(event: BlockBreakEvent) {
        val placed = blocks.at(event.block) ?: return
        if (placed.block.crop != null) {
            crops.remove(event.block)
        }
    }
}
