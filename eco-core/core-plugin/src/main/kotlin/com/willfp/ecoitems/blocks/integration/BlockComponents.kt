package com.willfp.ecoitems.blocks.integration

import com.willfp.ecoitems.blocks.service.BlockDropService
import com.willfp.ecoitems.blocks.service.BlockPlacements
import com.willfp.ecoitems.blocks.service.BlockSoundState
import com.willfp.ecoitems.blocks.service.BlockVariations
import com.willfp.ecoitems.blocks.service.EcoBlockRegistrations
import com.willfp.ecoitems.blocks.service.EcoBlockService
import com.willfp.ecoitems.blocks.service.SaplingGrowth
import com.willfp.ecoitems.core.config.EcoItemsSettings
import com.willfp.ecoitems.core.event.EventDispatcher
import com.willfp.ecoitems.core.world.ChunkSweeps
import com.willfp.ecoitems.core.worldguard.WorldGuardFlags
import com.willfp.ecoitems.crops.integration.CropListener
import com.willfp.ecoitems.crops.service.CropTracker
import com.willfp.ecoitems.items.service.BrokenItems
import com.willfp.ecoitems.items.service.EcoItemService
import org.bukkit.event.Listener
import wiki.ecohub.core.plugin.EcoPlugin

/** Wires the custom block, sapling and crop services, so the composition root stays small. */
class BlockComponents(
    plugin: EcoPlugin,
    settings: EcoItemsSettings,
    private val items: EcoItemService,
    sweeps: ChunkSweeps,
    val events: EventDispatcher
) {
    val drops: BlockDropService = BlockDropService(plugin, items, ::blockService, events)
    val blocks: EcoBlockService = EcoBlockService(plugin, items, BlockVariations(plugin))
    val registrations = EcoBlockRegistrations(plugin, blocks, drops::dropsFor)
    val placements = BlockPlacements(plugin, settings, events) { blocks.active }
    val sounds = BlockSoundState()
    val worldEdit = WorldEditIntegration(plugin, blocks)
    val saplings = SaplingGrowth(plugin, blocks, sweeps, worldEdit)
    val crops = CropTracker(blocks, drops, sweeps)
    val physics = BlockPhysicsListener(plugin, blocks, items, drops, placements)
    val breakSpeed = BlockBreakSpeed(settings, blocks)
    val paperFlags = PaperFlagAdvisor(plugin, blocks)

    fun listeners(broken: BrokenItems, worldGuard: WorldGuardFlags): List<Listener> = listOf(
        BlockInteractListener(blocks, items, broken, worldGuard),
        BlockPlaceListener(blocks, items, placements, sounds, saplings),
        BlockBreakListener(blocks, drops, sounds, events),
        physics,
        breakSpeed,
        saplings,
        CropListener(blocks, items, placements, crops)
    ) + listOfNotNull(PaperBlockListener.createIfSupported(blocks))

    private fun blockService(): EcoBlockService = blocks

    /** Rebuilds the block registry for the pack state, then syncs eco's custom blocks with it. */
    fun reload(packEnabled: Boolean) {
        blocks.reload(packEnabled)
        registrations.sync()
    }
}
