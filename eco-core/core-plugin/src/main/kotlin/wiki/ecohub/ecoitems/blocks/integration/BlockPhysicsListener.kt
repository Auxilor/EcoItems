package wiki.ecohub.ecoitems.blocks.integration

import wiki.ecohub.ecoitems.core.world.bottomCenter
import wiki.ecohub.ecoitems.blocks.model.NoteInstruments
import wiki.ecohub.ecoitems.blocks.service.BlockBacking
import wiki.ecohub.ecoitems.blocks.service.BlockDropService
import wiki.ecohub.ecoitems.blocks.service.BlockPlacements
import wiki.ecohub.ecoitems.blocks.service.EcoBlockService
import wiki.ecohub.ecoitems.items.service.EcoItemService
import org.bukkit.GameEvent
import org.bukkit.Material
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.data.BlockData
import org.bukkit.entity.FallingBlock
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockFromToEvent
import org.bukkit.event.block.BlockPhysicsEvent
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.event.block.NotePlayEvent
import org.bukkit.event.entity.EntityChangeBlockEvent
import org.bukkit.event.entity.EntityDropItemEvent
import org.bukkit.event.world.GenericGameEvent
import org.bukkit.event.world.StructureGrowEvent
import org.bukkit.inventory.ItemStack
import wiki.ecohub.core.plugin.EcoPlugin

private fun customItemOf(blocks: EcoBlockService, items: EcoItemService, data: BlockData): ItemStack? {
    val backing = BlockBacking.byMaterial(data.material)
    val variation = backing?.variationOf(data)
    val placed = variation?.let { blocks.lookup(backing, it) }
    return placed?.let { items.find(it.block.id) }?.itemStack
}
/**
 * Stops vanilla from normalizing the hijacked blockstates. On Paper the
 * block-updates flags in paper-global.yml make most of this a no-op; these
 * listeners are the belt-and-braces fallback that also covers Spigot.
 *
 * `reapplyAbove`: Re-push the canonical registry state up a note block stack. The state
 * in the world is already normalized by the time this runs - shape
 * updates are applied inside setBlock, before the events fire - so
 * re-writing the current data would be a no-op restore.
 */
class BlockPhysicsListener(
    private val plugin: EcoPlugin,
    private val blocks: EcoBlockService,
    private val items: EcoItemService,
    private val drops: BlockDropService,
    private val placements: BlockPlacements
) : Listener {
    /**
     * Only custom states need protecting. A neighbour update on a note
     * block writes `powered`, which is part of the state our identity is
     * encoded in - but it is also how vanilla note blocks respond to
     * redstone, so cancelling for every note block silences them.
     *
     * Vertically stacked note blocks chain updates - re-push the stack.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onPhysics(event: BlockPhysicsEvent) {
        val block = event.block

        if (blocks.blockAt(block) == null) {
            return
        }

        event.isCancelled = true

        if (block.type == Material.NOTE_BLOCK) {
            reapplyAbove(block)
        }
    }

    private fun reapplyAbove(block: Block) {
        var current = block
        while (current.type == Material.NOTE_BLOCK) {
            val placed = blocks.blockAt(current)
            val data = placed?.let { blocks.blockData(it.block, it.orientation) }
            current.setBlockData(data ?: current.blockData, false)
            current = current.getRelative(BlockFace.UP)
        }
    }

    /**
     * Silence custom note blocks; fix the instrument for vanilla ones.
     *
     * With note block updates disabled the server never recalculates the
     * instrument from the block below, so vanilla note blocks would stay
     * on harp forever - recompute it for the sound.
     * A mob head directly above takes priority over the block below, and
     * vanilla has already picked its instrument - leave it alone.
     */
    @EventHandler(ignoreCancelled = true)
    fun onNotePlay(event: NotePlayEvent) {
        if (blocks.blockAt(event.block) != null) {
            event.isCancelled = true
            return
        }

        if (event.block.getRelative(BlockFace.UP).type in NoteInstruments.HEAD_MATERIALS) {
            return
        }

        event.instrument = NoteInstruments.instrumentFor(event.block.getRelative(BlockFace.DOWN))
    }

    /**
     * A note play on a custom note block (punching plays a note) schedules a
     * state reset as a tune backstop. The reset must re-check the block: an
     * insta-mine removes it in the same tick, and blindly re-applying would
     * resurrect the block after its drops spawned.
     */
    @EventHandler(ignoreCancelled = true)
    fun onNoteBlockTuned(event: GenericGameEvent) {
        val block = event.location.block
        val placed = if (event.event == GameEvent.NOTE_BLOCK_PLAY) blocks.blockAt(block) else null
        val data = placed?.let { blocks.blockData(it.block, it.orientation) }

        if (placed != null && data != null) {
            plugin.scheduler.atLocation(block.location).run {
                if (block.type == placed.block.backing.material && blocks.blockAt(block)?.block == placed.block) {
                    block.setBlockData(data, false)
                }
            }
        }
    }

    /** String/chorus blocks break with drops instead of washing away. */
    @EventHandler(ignoreCancelled = true)
    fun onWaterFlow(event: BlockFromToEvent) {
        val placed = blocks.blockAt(event.toBlock) ?: return
        if (placed.block.backing.solid) {
            return
        }

        event.isCancelled = true
        event.toBlock.type = Material.AIR
        drops.dropItems(placed, event.toBlock, null)
    }

    /**
     * Giant mushrooms grown from bonemeal are built from assorted face
     * combinations that can collide with assigned mushroom variations - bump
     * colliding pieces to the vanilla all-faces state before they're placed.
     */
    @EventHandler(ignoreCancelled = true)
    fun onStructureGrow(event: StructureGrowEvent) {
        for (state in event.blocks) {
            val backing = BlockBacking.byMaterial(state.type)?.takeIf { it in BlockBacking.mushrooms }
            val variation = backing?.variationOf(state.blockData)

            if (variation != null && blocks.lookup(backing, variation) != null) {
                state.blockData = backing.material.createBlockData()
            }
        }
    }

    /**
     * Break a custom block an explosion reaches and drop its items, unless it is blast resistant.
     * Vanilla would drop nothing useful either way, so the explosion never breaks it itself.
     *
     * Custom blocks are also kept from pistons: moving custom states would let vanilla normalize
     * them on re-place.
     *
     * @param block The block.
     * @return Always true, which takes the block out of the explosion.
     */
    fun explode(block: Block): Boolean {
        val placed = blocks.blockAt(block) ?: return true

        if (!placed.block.blastResistant) {
            block.type = Material.AIR
            drops.dropItems(placed, block, null)
        }

        return true
    }

    /**
     * A vanilla note block / string / chorus item placed normally computes
     * connection state on place, which could collide with a custom
     * variation - reset it to the default state.
     *
     * Note blocks are placed with the instrument of the block below, and a
     * non-harp instrument moves them into assignable states as soon as
     * they're tuned or powered - always reset them, not just on an
     * immediate collision, so vanilla note blocks stay confined to the
     * states reserved for them.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onVanillaPlace(event: BlockPlaceEvent) {
        if (placements.placing || !blocks.active) {
            return
        }

        val block = event.blockPlaced
        val backing = BlockBacking.byMaterial(block.type) ?: return

        if (backing == BlockBacking.NOTEBLOCK || backing.variationOf(block.blockData) != null) {
            block.setBlockData(backing.material.createBlockData(), false)
        }
    }

    /**
     * Falling custom blocks: break of support spawns a falling entity.
     *
     * Spigot has already changed the state of the block above by then, so only its type is checked.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onSupportBroken(event: BlockBreakEvent) {
        val above = event.block.getRelative(BlockFace.UP)
        val placed = blocks.blockAt(above) ?: return
        val data = blocks.blockData(placed.block, placed.orientation)
        if (!placed.block.falling || data == null) {
            return
        }

        plugin.scheduler.atLocation(above.location).run {
            if (above.type == data.material) {
                above.type = Material.AIR
                above.world.spawnFallingBlock(above.bottomCenter, data)
            }
        }
    }

    /** A falling custom block that can't land drops our item, not a vanilla one. */
    @EventHandler(ignoreCancelled = true)
    fun onFallingBlockDrop(event: EntityDropItemEvent) {
        val item = (event.entity as? FallingBlock)?.run { customItemOf(blocks, items, blockData) }
        if (item != null) {
            event.itemDrop.itemStack = item
        }
    }

    /**
     * Keep custom identity when a falling custom block lands.
     *
     * The landed state is the falling entity's data verbatim, which is
     * already the custom state - nothing to fix, but re-push next tick
     * in case a neighbor update normalized it.
     */
    @EventHandler(ignoreCancelled = true)
    fun onFallingBlockLand(event: EntityChangeBlockEvent) {
        val data = (event.entity as? FallingBlock)?.run { blockData.takeIf { blocks.active } }

        if (data != null && BlockBacking.byMaterial(data.material) != null) {
            val block = event.block
            plugin.scheduler.atLocation(block.location).run {
                if (block.type == data.material) {
                    block.setBlockData(data, false)
                }
            }
        }
    }
}
