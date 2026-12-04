package com.willfp.ecoitems.furniture.integration

import com.willfp.ecoitems.blocks.integration.BlockComponents
import com.willfp.ecoitems.core.lifecycle.PlayerTickers
import com.willfp.ecoitems.core.worldguard.WorldGuardFlags
import com.willfp.ecoitems.furniture.service.FurnitureActions
import com.willfp.ecoitems.furniture.service.FurnitureConnections
import com.willfp.ecoitems.furniture.service.FurniturePlacer
import com.willfp.ecoitems.furniture.service.FurnitureService
import com.willfp.ecoitems.furniture.service.FurnitureStorageManager
import com.willfp.ecoitems.furniture.service.VehicleTicker
import com.willfp.ecoitems.items.service.EcoItemService
import org.bukkit.event.Listener
import wiki.ecohub.core.plugin.EcoPlugin

/** Wires the furniture services, so the composition root stays small. */
class FurnitureComponents(
    private val plugin: EcoPlugin,
    private val items: EcoItemService,
    private val blocks: BlockComponents,
    tickers: PlayerTickers,
    private val worldGuard: WorldGuardFlags
) {
    val storage = FurnitureStorageManager(plugin)
    val furniture: FurnitureService = FurnitureService(plugin, items, blocks.drops, { storage }, ::connections)
    private val connectionsOf = FurnitureConnections(furniture)
    val vehicles = VehicleTicker(plugin, items, furniture, tickers, worldGuard)
    private val placer = FurniturePlacer(furniture)
    val actions = FurnitureActions(furniture, placer, connectionsOf)

    fun listeners(): List<Listener> = listOf(
        FurnitureListener(
            plugin,
            FurnitureListenerServices(
                furniture = furniture,
                placer = placer,
                connections = connectionsOf,
                storage = storage,
                items = items,
                blocks = blocks.blocks,
                placements = blocks.placements,
                sounds = blocks.sounds,
                worldGuard = worldGuard,
                events = blocks.events
            )
        ),
        storage
    )

    private fun connections(): FurnitureConnections = connectionsOf
}
