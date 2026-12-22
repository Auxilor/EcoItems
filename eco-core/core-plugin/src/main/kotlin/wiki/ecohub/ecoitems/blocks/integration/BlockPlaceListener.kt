package wiki.ecohub.ecoitems.blocks.integration

import wiki.ecohub.ecoitems.core.world.center
import wiki.ecohub.ecoitems.blocks.service.BlockPlacements
import wiki.ecohub.ecoitems.blocks.service.BlockSoundState
import wiki.ecohub.ecoitems.blocks.service.EcoBlock
import wiki.ecohub.ecoitems.blocks.service.EcoBlockService
import wiki.ecohub.ecoitems.blocks.service.SaplingGrowth
import wiki.ecohub.ecoitems.blocks.service.orientationFor
import wiki.ecohub.ecoitems.blocks.service.useOne
import wiki.ecohub.ecoitems.core.content.ContentEvent
import wiki.ecohub.ecoitems.items.service.EcoItemService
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

private const val DEFAULT_PLACE_SOUND = "minecraft:block.wood.place"
private const val DEFAULT_PLACE_PITCH = 0.8f

/**
 * Placing custom blocks. The item in hand is a normal item - placement
 * intercepts the interact, writes the assigned blockstate, and runs a real
 * BlockPlaceEvent so protection plugins have their say.
 *
 * In `place`: Stacking: clicking a stackable block with its own placer grows it,
 * vanilla sea-pickle-style. Let chests/doors/etc open unless sneaking - but custom
 * blocks only look interactable (their backing is), so they don't count. Don't
 * place inside the player.
 *
 * `commit`: Writes the block's state at the target and runs a real place event for
 * it, rolling back if anything refuses. Returns whether the block was placed.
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

    /**
     * Not ignoreCancelled: denying block use (above) marks the event
     * cancelled, but item use - placing - must still run.
     *
     * Claim plugins integrate two ways: eco's antigrief wrappers and
     * listening to the (synthetic) place event below.
     */
    @EventHandler(priority = EventPriority.HIGH)
    fun onPlace(event: PlayerInteractEvent) {
        val isPlacingClick = event.action == Action.RIGHT_CLICK_BLOCK &&
            event.hand == EquipmentSlot.HAND &&
            event.useItemInHand() != Event.Result.DENY
        val item = event.item?.takeIf { isPlacingClick }
        val block = item?.let { items.itemOf(it)?.block }
        val against = event.clickedBlock?.takeIf { placements.enabledIn(it.world) }

        if (item != null && block != null && against != null) {
            place(event, Placement(block, item, event.player, event.hand ?: EquipmentSlot.HAND), against)
        }
    }

    private fun place(event: PlayerInteractEvent, placement: Placement, against: Block) {
        val block = placement.block
        val player = placement.player
        val againstPlaced = blocks.blockAt(against)
        val grownOrientation = againstPlaced
            ?.takeIf { block.stackable != null && it.block == block }
            ?.let { placed -> (placed.orientation + 1).takeIf { it < block.orientations.size } }
        val opensInstead = !player.isSneaking && against.type.isInteractable && againstPlaced == null
        val target = if (placements.isReplaceable(against)) against else against.getRelative(event.blockFace)

        if (grownOrientation != null) {
            event.isCancelled = true
            commit(placement, target = against, against = against, orientation = grownOrientation)
        } else if (!opensInstead && placements.isReplaceable(target)) {
            event.setCancelled(true)

            val orientation = block.directional?.orientationFor(event.blockFace, player) ?: 0
            val isInsidePlayer = player.boundingBox.overlaps(BoundingBox.of(target))

            if (!isInsidePlayer && commit(placement, target, against, orientation) && block.sapling != null) {
                saplings.add(target)
            }
        }
    }

    private fun commit(placement: Placement, target: Block, against: Block, orientation: Int): Boolean {
        val data = blocks.blockData(placement.block, orientation)
        val isPlaced = data != null && placements.place(
            BlockPlaceEvent(target, target.state, against, placement.item, placement.player, true, placement.hand),
            data,
            placement.block.id
        )

        if (isPlaced) {
            onPlaced(placement, target)
        }

        return isPlaced
    }

    private fun onPlaced(placement: Placement, target: Block) {
        val (block, item, player) = placement

        player.useOne(item)

        block.effects.dispatch(ContentEvent.PLACE, player, target.center, target)

        val blockSounds = block.sounds
        target.world.playSound(
            target.center,
            sounds.remap(blockSounds?.place ?: DEFAULT_PLACE_SOUND),
            SoundCategory.BLOCKS,
            blockSounds?.run { volume.toFloat() } ?: 1.0f,
            blockSounds?.run { pitch.toFloat() } ?: DEFAULT_PLACE_PITCH
        )
    }

    /** The block being placed, the item placing it, and who is placing it with which hand. */
    private data class Placement(
        val block: EcoBlock,
        val item: ItemStack,
        val player: Player,
        val hand: EquipmentSlot
    )
}
