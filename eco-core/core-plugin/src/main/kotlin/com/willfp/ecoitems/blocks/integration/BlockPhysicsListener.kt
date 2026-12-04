package com.willfp.ecoitems.blocks.integration

import com.willfp.ecoitems.blocks.model.NoteInstruments
import com.willfp.ecoitems.blocks.service.BlockBacking
import com.willfp.ecoitems.blocks.service.BlockDropService
import com.willfp.ecoitems.blocks.service.BlockPlacements
import com.willfp.ecoitems.blocks.service.EcoBlockService
import com.willfp.ecoitems.items.service.EcoItemService
import org.bukkit.GameEvent
import org.bukkit.Material
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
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
import wiki.ecohub.core.plugin.EcoPlugin

/**
 * Stops vanilla from normalizing the hijacked blockstates. On Paper the
 * block-updates flags in paper-global.yml make most of this a no-op; these
 * listeners are the belt-and-braces fallback that also covers Spigot.
 */
class BlockPhysicsListener(
    private val plugin: EcoPlugin,
    private val blocks: EcoBlockService,
    private val items: EcoItemService,
    private val drops: BlockDropService,
    private val placements: BlockPlacements
) : Listener {
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onPhysics(event: BlockPhysicsEvent) {
        val block = event.block

        // Only custom states need protecting. A neighbour update on a note
        // block writes `powered`, which is part of the state our identity is
        // encoded in - but it is also how vanilla note blocks respond to
        // redstone, so cancelling for every note block silences them.
        if (blocks.at(block) == null) {
            return
        }

        event.isCancelled = true

        // Vertically stacked note blocks chain updates - re-push the stack.
        if (block.type == Material.NOTE_BLOCK) {
            reapplyAbove(block)
        }
    }

    /**
     * Re-push the canonical registry state up a note block stack. The state
     * in the world is already normalized by the time this runs - shape
     * updates are applied inside setBlock, before the events fire - so
     * re-writing the current data would be a no-op restore.
     */
    private fun reapplyAbove(block: Block) {
        var current = block
        while (current.type == Material.NOTE_BLOCK) {
            val placed = blocks.at(current)
            val data = placed?.let { blocks.blockData(it.block, it.orientation) }
            current.setBlockData(data ?: current.blockData, false)
            current = current.getRelative(BlockFace.UP)
        }
    }

    /** Silence custom note blocks; fix the instrument for vanilla ones. */
    @EventHandler(ignoreCancelled = true)
    fun onNotePlay(event: NotePlayEvent) {
        if (blocks.at(event.block) != null) {
            event.isCancelled = true
            return
        }

        // With note block updates disabled the server never recalculates the
        // instrument from the block below, so vanilla note blocks would stay
        // on harp forever - recompute it for the sound.
        // A mob head directly above takes priority over the block below, and
        // vanilla has already picked its instrument - leave it alone.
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
        if (event.event != GameEvent.NOTE_BLOCK_PLAY) {
            return
        }

        val block = event.location.block
        val placed = blocks.at(block) ?: return
        val data = blocks.blockData(placed.block, placed.orientation) ?: return

        plugin.scheduler.at(block.location).run {
            if (block.type == placed.block.backing.material && blocks.at(block)?.block == placed.block) {
                block.setBlockData(data, false)
            }
        }
    }

    /** String/chorus blocks break with drops instead of washing away. */
    @EventHandler(ignoreCancelled = true)
    fun onWaterFlow(event: BlockFromToEvent) {
        val placed = blocks.at(event.toBlock) ?: return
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
            val backing = BlockBacking.byMaterial(state.type) ?: continue
            if (backing !in BlockBacking.mushrooms) {
                continue
            }

            val variation = backing.variationOf(state.blockData) ?: continue
            if (blocks.lookup(backing, variation) != null) {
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
        val placed = blocks.at(block) ?: return true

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
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onVanillaPlace(event: BlockPlaceEvent) {
        if (placements.placing || !blocks.active) {
            return
        }

        val block = event.blockPlaced
        val backing = BlockBacking.byMaterial(block.type) ?: return

        // Note blocks are placed with the instrument of the block below, and a
        // non-harp instrument moves them into assignable states as soon as
        // they're tuned or powered - always reset them, not just on an
        // immediate collision, so vanilla note blocks stay confined to the
        // states reserved for them.
        if (backing == BlockBacking.NOTEBLOCK || backing.variationOf(block.blockData) != null) {
            block.setBlockData(backing.material.createBlockData(), false)
        }
    }

    /** Falling custom blocks: break of support spawns a falling entity. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onSupportBroken(event: BlockBreakEvent) {
        val above = event.block.getRelative(BlockFace.UP)
        val placed = blocks.at(above) ?: return
        if (!placed.block.falling) {
            return
        }

        plugin.scheduler.at(above.location).run {
            if (blocks.at(above)?.block != placed.block) {
                return@run
            }
            val data = above.blockData
            above.type = Material.AIR
            above.world.spawnFallingBlock(above.location.add(0.5, 0.0, 0.5), data)
        }
    }

    /** A falling custom block that can't land drops our item, not a vanilla one. */
    @EventHandler(ignoreCancelled = true)
    fun onFallingBlockDrop(event: EntityDropItemEvent) {
        val falling = event.entity as? FallingBlock ?: return
        val backing = BlockBacking.byMaterial(falling.blockData.material) ?: return
        val variation = backing.variationOf(falling.blockData) ?: return
        val placed = blocks.lookup(backing, variation) ?: return

        val item = items.find(placed.block.id)?.itemStack ?: return
        event.itemDrop.itemStack = item
    }

    /** Keep custom identity when a falling custom block lands. */
    @EventHandler(ignoreCancelled = true)
    fun onFallingBlockLand(event: EntityChangeBlockEvent) {
        if (!blocks.active) {
            return
        }

        val falling = event.entity as? FallingBlock ?: return
        if (BlockBacking.byMaterial(falling.blockData.material) == null) {
            return
        }

        // The landed state is the falling entity's data verbatim, which is
        // already the custom state - nothing to fix, but re-push next tick
        // in case a neighbor update normalized it.
        val block = event.block
        val data = falling.blockData
        plugin.scheduler.at(block.location).run {
            if (block.type == data.material) {
                block.setBlockData(data, false)
            }
        }
    }
}
