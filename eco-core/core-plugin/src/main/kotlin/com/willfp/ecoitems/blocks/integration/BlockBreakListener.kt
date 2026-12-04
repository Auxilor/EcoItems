package com.willfp.ecoitems.blocks.integration

import com.willfp.ecoitems.blocks.service.BlockDropService
import com.willfp.ecoitems.blocks.service.BlockSoundState
import com.willfp.ecoitems.blocks.service.EcoBlockService
import com.willfp.ecoitems.core.content.ContentEvent
import org.bukkit.GameMode
import org.bukkit.SoundCategory
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockBreakEvent

/** Breaking custom blocks: their effects, sounds and own drops in place of the backing's. */
class BlockBreakListener(
    private val blocks: EcoBlockService,
    private val drops: BlockDropService,
    private val sounds: BlockSoundState
) : Listener {
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onBreak(event: BlockBreakEvent) {
        val placed = blocks.at(event.block) ?: return

        event.isDropItems = false
        event.expToDrop = 0

        val block = placed.block
        block.effects.dispatch(ContentEvent.BREAK, event.player, event.block.location.add(0.5, 0.5, 0.5), event.block)
        val sound = block.sounds?.breakSound ?: "minecraft:block.wood.break"
        event.block.world.playSound(
            event.block.location.add(0.5, 0.5, 0.5),
            sounds.remap(sound),
            SoundCategory.BLOCKS,
            block.sounds?.volume?.toFloat() ?: 1.0f,
            block.sounds?.pitch?.toFloat() ?: 0.8f
        )

        if (event.player.gameMode == GameMode.CREATIVE) {
            return
        }

        val tool = event.player.inventory.itemInMainHand
        drops.dropItems(placed, event.block, tool, event.player)
    }
}
