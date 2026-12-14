package com.willfp.ecoitems.crops.integration

import com.willfp.ecoitems.core.world.center
import com.willfp.ecoitems.blocks.service.BlockPlacements
import com.willfp.ecoitems.blocks.service.EcoBlockService
import com.willfp.ecoitems.blocks.service.boneMealUse
import com.willfp.ecoitems.blocks.service.showBonemealed
import com.willfp.ecoitems.blocks.service.useOne
import com.willfp.ecoitems.core.content.ContentEvent
import com.willfp.ecoitems.crops.service.CropTracker
import com.willfp.ecoitems.crops.service.EcoCrop
import com.willfp.ecoitems.items.service.EcoItemService
import org.bukkit.Material
import org.bukkit.SoundCategory
import org.bukkit.block.Block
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
import org.bukkit.inventory.ItemStack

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
    /**
     * Seeds never place their base item.
     */
    @EventHandler(priority = EventPriority.HIGH)
    fun onPlant(event: PlayerInteractEvent) {
        val isUsingItem = event.action == Action.RIGHT_CLICK_BLOCK &&
            event.hand == EquipmentSlot.HAND &&
            event.useItemInHand() != Event.Result.DENY
        val item = event.item?.takeIf { isUsingItem }
        val crop = item?.let { items.itemOf(it)?.crop }
        val against = event.clickedBlock?.takeIf { placements.enabledIn(it.world) }

        if (item != null && crop != null && against != null) {
            event.isCancelled = true
            plant(event, item, crop, against)
        }
    }

    private fun plant(event: PlayerInteractEvent, item: ItemStack, crop: EcoCrop, against: Block) {
        val player = event.player
        val isSupported = if (crop.requiresFarmland) against.type == Material.FARMLAND else against.type.isSolid
        val target = against.getRelative(BlockFace.UP)
        val data = blocks.blockData(crop.block, 0)
            ?.takeIf { event.blockFace == BlockFace.UP && isSupported && placements.isReplaceable(target) }
        val isPlanted = data != null && placements.place(
            BlockPlaceEvent(target, target.state, against, item, player, true, event.hand ?: EquipmentSlot.HAND),
            data,
            crop.block.id
        )

        if (isPlanted) {
            player.useOne(item)

            crop.block.effects.dispatch(ContentEvent.PLACE, player, target.center, target)
            target.world.playSound(
                target.center,
                crop.block.sounds?.place ?: "minecraft:item.crop.plant",
                SoundCategory.BLOCKS,
                1.0f,
                1.0f
            )

            crops.add(target)
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    fun onBonemeal(event: PlayerInteractEvent) {
        val use = event.boneMealUse()
        val placed = use?.let { blocks.at(it.block) }
        val crop = placed?.run { block.crop }

        if (use != null && placed != null && crop != null) {
            event.isCancelled = true

            if (crop.bonemeal && placed.orientation < crop.stages.lastIndex) {
                blocks.blockData(placed.block, placed.orientation + 1)?.let { use.block.setBlockData(it, false) }
                crops.resetTimer(use.block)

                event.player.useOne(use.item)
                use.block.showBonemealed()
            }
        }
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
