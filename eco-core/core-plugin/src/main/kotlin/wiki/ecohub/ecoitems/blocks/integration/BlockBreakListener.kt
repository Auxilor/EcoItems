package wiki.ecohub.ecoitems.blocks.integration

import wiki.ecohub.ecoitems.core.world.center
import wiki.ecohub.ecoitems.api.event.EcoBlockBreakEvent
import wiki.ecohub.ecoitems.blocks.service.BlockDropService
import wiki.ecohub.ecoitems.blocks.service.BlockSoundState
import wiki.ecohub.ecoitems.blocks.service.EcoBlockService
import wiki.ecohub.ecoitems.core.content.ContentEvent
import wiki.ecohub.ecoitems.core.event.EventDispatcher
import org.bukkit.GameMode
import org.bukkit.SoundCategory
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockBreakEvent

private const val DEFAULT_BREAK_PITCH = 0.8f
/** Breaking custom blocks: their effects, sounds and own drops in place of the backing's. */
class BlockBreakListener(
    private val blocks: EcoBlockService,
    private val drops: BlockDropService,
    private val sounds: BlockSoundState,
    private val events: EventDispatcher
) : Listener {
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onBreak(event: BlockBreakEvent) {
        val placed = blocks.blockAt(event.block) ?: return
        if (!events.dispatch(EcoBlockBreakEvent(event.block, placed.block.id, event.player))) {
            event.isCancelled = true
            return
        }

        event.isDropItems = false
        event.expToDrop = 0

        val block = placed.block
        block.effects.dispatch(ContentEvent.BREAK, event.player, event.block.center, event.block)
        val sound = block.sounds?.breakSound ?: "minecraft:block.wood.break"
        event.block.world.playSound(
            event.block.center,
            sounds.remap(sound),
            SoundCategory.BLOCKS,
            block.sounds?.run { volume.toFloat() } ?: 1.0f,
            block.sounds?.run { pitch.toFloat() } ?: DEFAULT_BREAK_PITCH
        )

        if (event.player.gameMode != GameMode.CREATIVE) {
            drops.dropItems(placed, event.block, event.player.inventory.itemInMainHand, event.player)
        }
    }
}
