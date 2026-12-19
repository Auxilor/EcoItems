package wiki.ecohub.ecoitems.furniture.service

import wiki.ecohub.ecoitems.blocks.service.BlockDropService
import wiki.ecohub.ecoitems.blocks.service.DropSite
import wiki.ecohub.ecoitems.core.persistence.ItemKeys
import wiki.ecohub.ecoitems.items.service.EcoItem
import wiki.ecohub.ecoitems.items.service.EcoItemService
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.block.Block
import org.bukkit.entity.Entity
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.bukkit.util.BoundingBox
import wiki.ecohub.core.plugin.EcoPlugin

/**
 * Finds placed furniture in the world, and what placed furniture needs from other slices.
 *
 * `stateTimers`: Pending state-timer tokens per base entity; newer tokens win.
 */
class FurnitureService(
    val plugin: EcoPlugin,
    private val items: EcoItemService,
    private val drops: BlockDropService,
    private val storage: () -> FurnitureStorageManager,
    private val connections: () -> FurnitureConnections
) {
    private val stateTimers = ConcurrentHashMap<UUID, Int>()

    fun item(id: String): EcoItem? = items.find(id)

    /** Resolve from any furniture entity: base, hitbox, or seat. */
    fun fromEntity(entity: Entity?): PlacedFurniture? {
        val container = entity?.persistentDataContainer
        val base = if (entity is ItemDisplay && container?.has(ItemKeys.furniture, PersistentDataType.STRING) == true) {
            entity
        } else {
            container?.get(ItemKeys.furnitureBase, PersistentDataType.STRING)
                ?.let { runCatching { Bukkit.getEntity(UUID.fromString(it)) }.getOrNull() } as? ItemDisplay
        }
        val id = base?.run { persistentDataContainer.get(ItemKeys.furniture, PersistentDataType.STRING) }

        return if (base != null && id != null) PlacedFurniture(base, id, this) else null
    }

    /** Resolve from a barrier block one of the placed cells owns. */
    fun atBarrier(block: Block): PlacedFurniture? {
        val candidates = if (block.type == Material.BARRIER) {
            block.world.getNearbyEntities(BoundingBox.of(block).expand(SEARCH_RADIUS)) { it is ItemDisplay }
        } else {
            emptyList()
        }

        return candidates.asSequence()
            .mapNotNull { fromEntity(it) }
            .firstOrNull { placed ->
                placed.barrierBlocks().any { it.x == block.x && it.y == block.y && it.z == block.z }
            }
    }

    fun nextStateTimer(base: Entity): Int = stateTimers.merge(base.uniqueId, 1, Int::plus) ?: 1

    fun currentStateTimer(base: Entity): Int? = stateTimers[base.uniqueId]

    fun clearStateTimer(base: Entity) {
        stateTimers.remove(base.uniqueId)
    }

    fun takeStorage(placed: PlacedFurniture): List<ItemStack> = storage().takeContents(placed)

    fun updateNeighborsAfterRemoval(placed: PlacedFurniture) {
        connections().updateNeighborsAfterRemoval(placed)
    }

    /**
     * Furniture isn't a block: keep it out of the block drop
     * pipeline so block effects don't multiply or cancel it.
     */
    fun dropItems(furniture: Furniture?, item: EcoItem, location: Location, player: Player?) {
        drops.spawnDrops(
            furniture?.drops,
            item.itemStack,
            DropSite(location, player?.inventory?.itemInMainHand, player),
            pipeline = false
        ) { plugin.logger.warning("Furniture ${furniture?.id} drop '$it' is not a valid item") }
    }

    private companion object {
        const val SEARCH_RADIUS = 8.0
    }
}
