package com.willfp.ecoitems.blocks.integration

import com.willfp.ecoitems.blocks.service.BlockPlacements
import com.willfp.ecoitems.blocks.service.BlockSoundState
import com.willfp.ecoitems.blocks.service.EcoBlock
import com.willfp.ecoitems.blocks.service.EcoBlockService
import com.willfp.ecoitems.blocks.service.SaplingGrowth
import com.willfp.ecoitems.blocks.service.orientationFor
import com.willfp.ecoitems.core.content.ContentEvent
import com.willfp.ecoitems.items.service.EcoItemService
import org.bukkit.GameMode
import org.bukkit.SoundCategory
import org.bukkit.block.Block
import org.bukkit.entity.Player
import org.bukkit.event.Event
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.util.BoundingBox
import wiki.ecohub.provider.protection.ExternalAntigriefService

/**
 * Placing custom blocks. The item in hand is a normal item - placement
 * intercepts the interact, writes the assigned blockstate, and runs a real
 * BlockPlaceEvent so protection plugins have their say.
 */
class BlockPlaceListener(
    private val blocks: EcoBlockService,
    private val items: EcoItemService,
    private val placements: BlockPlacements,
    private val sounds: BlockSoundState,
    private val saplings: SaplingGrowth
) : Listener {
    @EventHandler
    fun onQuit(event: PlayerQuitEvent) {
        placements.forget(event.player)
    }

    // Not ignoreCancelled: denying block use (above) marks the event
    // cancelled, but item use - placing - must still run.
    @EventHandler(priority = EventPriority.HIGH)
    fun onPlace(event: PlayerInteractEvent) {
        if (event.action != Action.RIGHT_CLICK_BLOCK || event.hand != EquipmentSlot.HAND) {
            return
        }
        if (event.useItemInHand() == Event.Result.DENY) {
            return
        }

        val item = event.item ?: return
        val block = items.itemOf(item)?.block ?: return
        val against = event.clickedBlock ?: return
        val player = event.player

        if (!placements.enabledIn(against.world)) {
            return
        }

        // Stacking: clicking a stackable block with its own placer grows it.
        val againstPlaced = blocks.at(against)
        if (block.stackable != null && againstPlaced?.block == block &&
            againstPlaced.orientation + 1 < block.orientations.size
        ) {
            event.isCancelled = true
            growStack(block, against, againstPlaced.orientation + 1, item, player, event.hand!!)
            return
        }

        // Let chests/doors/etc open unless sneaking - but custom blocks only
        // look interactable (their backing is), so they don't count.
        if (!player.isSneaking && against.type.isInteractable && againstPlaced == null) {
            return
        }

        val target = if (placements.isReplaceable(against)) against else against.getRelative(event.blockFace)
        if (!placements.isReplaceable(target)) {
            return
        }

        event.setCancelled(true)

        val orientation = block.directional
            ?.orientationFor(event.blockFace, player)
            ?: 0
        val data = blocks.blockData(block, orientation) ?: return

        // Don't place inside the player.
        if (player.boundingBox.overlaps(BoundingBox.of(target))) {
            return
        }

        // Claim plugins integrate two ways: eco's antigrief wrappers and
        // listening to the (synthetic) place event below.
        if (!ExternalAntigriefService.canPlaceBlock(player, target)) {
            return
        }

        if (!placements.passesPlacementCooldown(player)) {
            return
        }

        val previousState = target.state
        target.setBlockData(data, false)

        if (!placements.callPlaceEvent(
                BlockPlaceEvent(target, previousState, against, item, player, true, event.hand!!),
                block.id
            )
        ) {
            previousState.update(true, false)
            return
        }

        if (player.gameMode != GameMode.CREATIVE) {
            item.amount -= 1
        }
        player.swingMainHand()

        block.effects.dispatch(ContentEvent.PLACE, player, target.location.add(0.5, 0.5, 0.5), target)

        if (block.sapling != null) {
            saplings.add(target)
        }

        val sound = block.sounds?.place ?: "minecraft:block.wood.place"
        target.world.playSound(
            target.location.add(0.5, 0.5, 0.5),
            sounds.remap(sound),
            SoundCategory.BLOCKS,
            block.sounds?.volume?.toFloat() ?: 1.0f,
            block.sounds?.pitch?.toFloat() ?: 0.8f
        )
    }

    /** Adds one to a stackable block's count, vanilla sea-pickle-style. */
    private fun growStack(
        block: EcoBlock,
        worldBlock: Block,
        newOrientation: Int,
        item: ItemStack,
        player: Player,
        hand: EquipmentSlot
    ) {
        val data = blocks.blockData(block, newOrientation) ?: return

        if (!ExternalAntigriefService.canPlaceBlock(player, worldBlock)) {
            return
        }
        if (!placements.passesPlacementCooldown(player)) {
            return
        }

        val previousState = worldBlock.state
        worldBlock.setBlockData(data, false)

        if (!placements.callPlaceEvent(
                BlockPlaceEvent(worldBlock, previousState, worldBlock, item, player, true, hand),
                block.id
            )
        ) {
            previousState.update(true, false)
            return
        }

        if (player.gameMode != GameMode.CREATIVE) {
            item.amount -= 1
        }
        player.swingMainHand()

        block.effects.dispatch(
            ContentEvent.PLACE,
            player,
            worldBlock.location.add(0.5, 0.5, 0.5),
            worldBlock
        )

        val sound = block.sounds?.place ?: "minecraft:block.wood.place"
        worldBlock.world.playSound(
            worldBlock.location.add(0.5, 0.5, 0.5),
            sounds.remap(sound),
            SoundCategory.BLOCKS,
            block.sounds?.volume?.toFloat() ?: 1.0f,
            block.sounds?.pitch?.toFloat() ?: 0.8f
        )
    }
}
