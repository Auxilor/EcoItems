package com.willfp.ecoitems.furniture.integration

import com.willfp.ecoitems.blocks.service.BlockPlacements
import com.willfp.ecoitems.blocks.service.BlockSoundState
import com.willfp.ecoitems.blocks.service.EcoBlockService
import com.willfp.ecoitems.core.event.EventDispatcher
import com.willfp.ecoitems.core.worldguard.WorldGuardFlags
import com.willfp.ecoitems.furniture.service.FurnitureConnections
import com.willfp.ecoitems.furniture.service.FurniturePlacer
import com.willfp.ecoitems.furniture.service.FurnitureService
import com.willfp.ecoitems.furniture.service.FurnitureStorageManager
import com.willfp.ecoitems.items.service.EcoItemService

/** What placing, breaking and using furniture touches. */
data class FurnitureListenerServices(
    val furniture: FurnitureService,
    val placer: FurniturePlacer,
    val connections: FurnitureConnections,
    val storage: FurnitureStorageManager,
    val items: EcoItemService,
    val blocks: EcoBlockService,
    val placements: BlockPlacements,
    val sounds: BlockSoundState,
    val worldGuard: WorldGuardFlags,
    val events: EventDispatcher
)
