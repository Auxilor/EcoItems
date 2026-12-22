package wiki.ecohub.ecoitems.furniture.service

import wiki.ecohub.ecoitems.core.persistence.ItemKeys
import wiki.ecohub.ecoitems.items.service.EcoItem
import java.util.UUID
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.SoundCategory
import org.bukkit.block.Block
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.Entity
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.Player
import org.bukkit.persistence.PersistentDataType
import wiki.ecohub.game.item.withComponents

private const val COORDINATES = 3

private fun ItemDisplay.cells(key: NamespacedKey): List<Block> {
    val origin = location.block
    return persistentDataContainer.get(key, PersistentDataType.STRING)?.run {
        split(";").mapNotNull { entry ->
            val parts = entry.split(",").mapNotNull { it.toIntOrNull() }
            if (parts.size == COORDINATES) origin.getRelative(parts[0], parts[1], parts[2]) else null
        }
    }.orEmpty()
}

private fun ItemDisplay.entities(key: NamespacedKey): List<Entity> =
    persistentDataContainer.get(key, PersistentDataType.STRING)?.run {
        split(";").mapNotNull { raw -> runCatching { Bukkit.getEntity(UUID.fromString(raw)) }.getOrNull() }
    }.orEmpty()

/**
 * A furniture instance in the world: a persistent ItemDisplay carrying the
 * furniture id plus the placed cell/entity references in its PDC. Everything
 * else (barriers, interaction hitboxes, seats, lights) is resolved from it.
 *
 * `scheduleStateTimer`: Self-advancing states: next-state-after cycles onward, reset-after
 * returns to the default. Timers are in-memory - a state a chunk loads
 * back in stays put until something switches it again.
 *
 * In `scheduleStateTimer`: A newer setState invalidates every older pending timer.
 */
class PlacedFurniture(
    val base: ItemDisplay,
    val id: String,
    private val service: FurnitureService
) {
    val item: EcoItem? get() = service.item(id)
    val furniture: Furniture? get() = item?.furniture

    fun barrierBlocks(): List<Block> = base.cells(ItemKeys.furnitureBarriers)
    fun lightBlocks(): List<Block> = base.cells(ItemKeys.furnitureLights)
    fun seatEntities(): List<ArmorStand> = base.entities(ItemKeys.furnitureSeats).filterIsInstance<ArmorStand>()
    fun interactionEntities(): List<Entity> = base.entities(ItemKeys.furnitureInteractions)

    /**
     * Removes the furniture and everything it placed.
     *
     * Shared storage contents always drop, like a broken chest.
     */
    fun remove(player: Player?, drop: Boolean) {
        if (furniture?.storage?.type == StorageType.STORAGE) {
            val contents = service.takeStorage(this)
            contents.forEach { base.world.dropItemNaturally(base.location, it) }
        }

        if (furniture?.connectable != null) {
            service.updateNeighborsAfterRemoval(this)
        }

        service.clearStateTimer(base)

        for (barrier in barrierBlocks()) {
            if (barrier.type == Material.BARRIER) {
                barrier.type = Material.AIR
            }
        }

        for (light in lightBlocks()) {
            if (light.type == Material.LIGHT) {
                light.type = Material.AIR
            }
        }

        for (seat in seatEntities()) {
            seat.passengers.forEach(seat::removePassenger)
            seat.remove()
        }
        interactionEntities().forEach(Entity::remove)

        val location = base.location
        base.remove()

        if (drop && player?.gameMode != GameMode.CREATIVE) {
            val item = this.item
            val furniture = this.furniture
            if (item != null) {
                service.dropItems(furniture, item, location, player)
            }
        }
    }

    /**
     * Toggles the light blocks between their level and off.
     *
     * The stored cells parallel the config's light list, in order.
     */
    fun toggleLights() {
        val furniture = this.furniture ?: return
        val lit = lightBlocks().any { it.type == Material.LIGHT }

        if (lit) {
            lightBlocks().forEach { if (it.type == Material.LIGHT) it.type = Material.AIR }
            return
        }

        for ((block, light) in lightBlocks().zip(furniture.lights)) {
            FurniturePlacer.placeLight(block, light.level)
        }
    }

    /** The current state name, or null when the furniture has none. */
    fun state(): String? =
        base.persistentDataContainer.get(ItemKeys.furnitureState, PersistentDataType.STRING)

    /** Switches the displayed model to a named state. */
    fun setState(name: String) {
        val furniture = this.furniture ?: return
        val state = furniture.states[name] ?: return

        base.persistentDataContainer.set(ItemKeys.furnitureState, PersistentDataType.STRING, name)
        applyModel(state.modelKey)
        scheduleStateTimer(furniture, state)
    }

    private fun scheduleStateTimer(furniture: Furniture, state: FurnitureState) {
        val ticks = state.nextStateAfter ?: state.resetAfter ?: return

        val token = service.nextStateTimer(base)

        service.plugin.scheduler.onEntity(base).runLater(ticks.coerceAtLeast(1).toLong()) {
            val isCurrent = base.isValid && service.currentStateTimer(base) == token && state() == state.name

            when {
                !isCurrent -> Unit
                state.nextStateAfter != null -> cycleState()
                else -> furniture.defaultState?.let { setState(it) }
            }
        }
    }

    /** Shows an alternative item_model on the display (null = the item's own look). */
    fun applyModel(modelKey: String?) {
        val stack = item?.itemStack ?: return
        base.setItemStack(modelKey?.let { model ->
            stack.withComponents(mapOf("minecraft:item_model" to model)).item
        } ?: stack)
    }

    /** Advances to the next configured state, wrapping around. */
    fun cycleState() {
        val furniture = this.furniture ?: return
        val names = furniture.states.keys.toList()
        if (names.isEmpty()) {
            return
        }

        val current = state() ?: furniture.defaultState
        setState(names[(names.indexOf(current) + 1).mod(names.size)])
    }

    fun isDoorOpen(): Boolean =
        base.persistentDataContainer.get(ItemKeys.furnitureDoorOpen, PersistentDataType.BYTE) == 1.toByte()

    /** Opens or closes a door: toggles barrier collision and the look. */
    fun toggleDoor(door: FurnitureDoor) {
        val open = !isDoorOpen()
        base.persistentDataContainer.set(ItemKeys.furnitureDoorOpen, PersistentDataType.BYTE, if (open) 1 else 0)

        for (barrier in barrierBlocks()) {
            if (open) {
                if (barrier.type == Material.BARRIER) {
                    barrier.type = Material.AIR
                }
            } else if (barrier.type.isAir || barrier.isLiquid) {
                barrier.type = Material.BARRIER
            }
        }

        applyModel(if (open) door.openState?.modelKey else null)

        base.world.playSound(
            base.location,
            if (open) door.openSound else door.closeSound,
            SoundCategory.BLOCKS,
            1.0f,
            1.0f
        )
    }

    /**
     * Seats the player on the nearest free seat, if any.
     *
     * Mounting mid-interact-packet desyncs the client; next tick is safe.
     */
    fun sit(player: Player): Boolean {
        val seat = seatEntities()
            .filter { it.passengers.isEmpty() }
            .minByOrNull { it.location.distanceSquared(player.location) }
            ?: return false

        service.plugin.scheduler.onEntity(seat).run {
            if (seat.isValid && seat.passengers.isEmpty()) {
                seat.addPassenger(player)
            }
        }
        return true
    }
}
