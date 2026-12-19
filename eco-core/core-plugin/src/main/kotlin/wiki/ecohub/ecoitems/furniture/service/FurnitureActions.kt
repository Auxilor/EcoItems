package wiki.ecohub.ecoitems.furniture.service

import wiki.ecohub.ecoitems.api.furniture.FurnitureManager
import wiki.ecohub.ecoitems.api.item.EcoItem
import org.bukkit.block.Block
import org.bukkit.entity.Entity

/** Furniture lookups and the place and remove actions, as the API exposes them. */
class FurnitureActions(
    private val furniture: FurnitureService,
    private val placer: FurniturePlacer,
    private val connections: FurnitureConnections
) : FurnitureManager {
    override fun getFurniture(entity: Entity): EcoItem? = furniture.fromEntity(entity)?.item

    override fun placeFurniture(item: EcoItem, origin: Block, yaw: Float): Entity? {
        val ecoItem = furniture.item(item.id.key)
        val config = ecoItem?.furniture ?: return null
        val placed = placer.place(ecoItem, config, origin, yaw, 0f)
        connections.update(placed)
        return placed.base
    }

    override fun removeFurniture(entity: Entity, drop: Boolean): Boolean {
        val placed = furniture.fromEntity(entity) ?: return false
        placed.remove(player = null, drop = drop)
        return true
    }
}
