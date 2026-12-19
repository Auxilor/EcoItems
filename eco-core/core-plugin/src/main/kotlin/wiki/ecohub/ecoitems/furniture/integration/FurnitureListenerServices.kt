package wiki.ecohub.ecoitems.furniture.integration

import wiki.ecohub.ecoitems.blocks.service.BlockPlacements
import wiki.ecohub.ecoitems.blocks.service.BlockSoundState
import wiki.ecohub.ecoitems.blocks.service.EcoBlockService
import wiki.ecohub.ecoitems.core.event.EventDispatcher
import wiki.ecohub.ecoitems.core.worldguard.WorldGuardFlags
import wiki.ecohub.ecoitems.furniture.service.FurnitureConnections
import wiki.ecohub.ecoitems.furniture.service.FurniturePlacer
import wiki.ecohub.ecoitems.furniture.service.FurnitureService
import wiki.ecohub.ecoitems.furniture.service.FurnitureStorageManager
import wiki.ecohub.ecoitems.items.service.EcoItemService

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
