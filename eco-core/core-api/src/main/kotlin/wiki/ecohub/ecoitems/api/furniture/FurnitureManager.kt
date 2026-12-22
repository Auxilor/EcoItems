package wiki.ecohub.ecoitems.api.furniture

import wiki.ecohub.ecoitems.api.item.EcoItem
import org.bukkit.block.Block
import org.bukkit.entity.Entity

/** Looks up, places and removes furniture. */
interface FurnitureManager {
    /** The item placed as [entity], or any of its parts; null for any other entity. */
    fun getFurniture(entity: Entity): EcoItem?

    /**
     * Places [item] as furniture on [origin], facing [yaw], as a player placing it does. Fires no event.
     *
     * @return The furniture's display entity; null when [item] is not furniture.
     */
    fun placeFurniture(item: EcoItem, origin: Block, yaw: Float): Entity?

    /**
     * Removes the furniture [entity] is part of, with everything it placed, as breaking it does. Fires no event.
     *
     * @param entity The furniture's display entity, or any of its parts.
     * @param drop Whether to drop its item and storage contents.
     * @return False when [entity] is not furniture.
     */
    fun removeFurniture(entity: Entity, drop: Boolean): Boolean
}
