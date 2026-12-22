package wiki.ecohub.ecoitems.furniture.integration

import wiki.ecohub.ecoitems.core.content.ContentEvent
import wiki.ecohub.ecoitems.core.worldguard.WorldGuardFlags
import wiki.ecohub.ecoitems.furniture.service.Furniture
import wiki.ecohub.ecoitems.furniture.service.PlacedFurniture
import org.bukkit.entity.Player

/**
 * Right-clicking placed furniture.
 *
 * `use`: Opens the door, the storage, or the seat, whichever the furniture has first.
 */
internal class FurnitureInteractions(private val services: FurnitureListenerServices) {
    fun interact(placed: PlacedFurniture, player: Player) {
        val location = placed.base.location
        val effects = placed.furniture?.effects

        if (services.worldGuard.test(player, location, WorldGuardFlags.FURNITURE_INTERACT)) {
            if (player.isSneaking) {
                effects?.dispatch(ContentEvent.SHIFT_RIGHT_CLICK, player, location)
            } else {
                effects?.dispatch(ContentEvent.RIGHT_CLICK, player, location)
                use(placed, player)
            }
        }
    }

    private fun use(placed: PlacedFurniture, player: Player) {
        val furniture = placed.furniture
        val door = furniture?.door
        val storage = furniture?.storage
        val location = placed.base.location

        when {
            door != null -> placed.toggleDoor(door)

            storage != null -> if (services.worldGuard.test(player, location, WorldGuardFlags.FURNITURE_STORAGE)) {
                services.storage.openStorage(placed, storage, player)
            }

            !services.worldGuard.test(player, location, WorldGuardFlags.FURNITURE_SIT) -> Unit

            placed.sit(player) -> furniture?.run { effects.dispatch(ContentEvent.SIT, player, location) }

            else -> toggle(placed, furniture)
        }
    }

    private fun toggle(placed: PlacedFurniture, furniture: Furniture?) {
        if (furniture?.toggleableLights == true) {
            placed.toggleLights()
        }

        if (furniture != null && furniture.states.isNotEmpty() && furniture.cycleStatesOnClick) {
            placed.cycleState()
        }
    }
}
