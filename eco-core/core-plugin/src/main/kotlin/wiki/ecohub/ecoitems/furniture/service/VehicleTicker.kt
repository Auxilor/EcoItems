package wiki.ecohub.ecoitems.furniture.service

import wiki.ecohub.ecoitems.core.lifecycle.PlayerTickers
import wiki.ecohub.ecoitems.core.world.teleportWithPassengers
import wiki.ecohub.ecoitems.core.worldguard.WorldGuardFlags
import wiki.ecohub.ecoitems.furniture.model.FurnitureGeometry
import wiki.ecohub.ecoitems.items.service.EcoItemService
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.cos
import kotlin.math.sin
import org.bukkit.Location
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.Entity
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.Player
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.core.plugin.startup.Prerequisite
import wiki.ecohub.game.entity.isReachable
import wiki.ecohub.game.entity.player.asAudience
import wiki.ecohub.game.world.isReachable
import wiki.ecohub.ui.text.formatEco
import wiki.ecohub.ui.text.toComponent

/**
 * Drives vehicle furniture. The player in the first seat steers with their
 * look direction and WASD (read from the player input API - vehicles need
 * 1.21.3+ and stay parked elsewhere). The whole entity stack
 * (display, hitboxes, seats) translates together each tick.
 *
 * In `drive`: Only the first seat drives.
 *
 * In `consumeFuel`: True while there's fuel to burn (or none is needed).
 *
 * In `steer`: The whole stack moves together or not at all; on Folia a piece
 * straddling a region border can't be moved from this thread. Every entity of
 * the furniture moves by the same offset; the ridden seat keeps its passenger
 * through the teleport.
 *
 * In `targetFor`: Two blocks of headroom, with a one-block step up on the ground.
 * Ground vehicles fall; flying vehicles hover.
 *
 * `warnNoFuel`: Rate-limits the warning to once a second.
 *
 * `passable`: Blocks this thread can't read (a region border, on Folia) count as solid.
 */
class VehicleTicker(
    private val plugin: EcoPlugin,
    private val items: EcoItemService,
    private val furnitureService: FurnitureService,
    private val tickers: PlayerTickers,
    private val worldGuard: WorldGuardFlags
) {
    private val supported: Boolean
        get() = Prerequisite.hasVersion(major = 1, minor = 21, patch = 3).isMet

    private val fuelClock = ConcurrentHashMap<UUID, Long>()
    private val lastFuelWarning = ConcurrentHashMap<UUID, Long>()

    fun start() {
        val anyVehicles = items.all().any { it.furniture?.vehicle != null }
        if (!anyVehicles) {
            return
        }

        if (!supported) {
            plugin.logger.warning("Vehicle furniture needs 1.21.3+ for player input; vehicles stay parked")
            return
        }

        tickers.register(1) { drive(it) }
    }

    private fun drive(player: Player) {
        val stand = player.vehicle as? ArmorStand

        if (stand == null) {
            fuelClock.remove(player.uniqueId)
        }

        val placed = stand?.let { furnitureService.fromEntity(it) }
        val vehicle = placed?.furniture?.vehicle
        val isDriver = placed != null && placed.seatEntities.firstOrNull()?.uniqueId == stand.uniqueId
        val canDrive = isDriver && worldGuard.test(player, placed.base.location, WorldGuardFlags.VEHICLE)

        if (placed != null && vehicle != null && canDrive) {
            steer(player, placed, vehicle)
        }
    }

    private fun steer(player: Player, placed: PlacedFurniture, vehicle: FurnitureVehicle) {
        val movement = movementOf(player, vehicle)
        val parts = listOf(placed.base) + placed.seatEntities + placed.interactionEntities
        val canMove = parts.all { it.isReachable() } && (!movement.isMoving || consumeFuel(player, vehicle))
        val from = placed.base.location
        val target = if (canMove) targetFor(from, movement) else null
        val delta = target?.run { clone().subtract(from) }
        val isStill = delta != null && delta.lengthSquared() < MIN_MOVE_SQUARED && movement.yaw == from.yaw - HALF_TURN

        if (target != null && delta != null && !isStill) {
            if (movement.isMoving) {
                smoke(vehicle, target, movement.yaw)
            }

            move(parts, delta, movement.yaw)
        }
    }

    private fun movementOf(player: Player, vehicle: FurnitureVehicle): Movement {
        val input = player.currentInput
        val throttle = (if (input.isForward) 1.0 else 0.0) - if (input.isBackward) BACKWARD_FACTOR else 0.0
        val isFlying = vehicle.flySpeed > 0
        val vertical = if (isFlying && input.isJump) vehicle.flySpeed else 0.0

        return Movement(
            yaw = player.location.yaw,
            forward = vehicle.speed * throttle,
            vertical = vertical,
            isFlying = isFlying,
            isMoving = throttle != 0.0 || vertical != 0.0
        )
    }

    private fun move(parts: List<Entity>, delta: Location, yaw: Float) {
        for (entity in parts) {
            val to = entity.location.add(delta.x, delta.y, delta.z)
            if (entity is ItemDisplay) {
                to.yaw = yaw + HALF_TURN
            }
            entity.teleportWithPassengers(to).exceptionally { error ->
                plugin.logger.warning("Could not move vehicle part: $error")
                false
            }
        }
    }

    private fun targetFor(from: Location, movement: Movement): Location {
        val radians = Math.toRadians(movement.yaw.toDouble())
        val ahead = from.clone().add(
            -sin(radians) * movement.forward,
            movement.vertical,
            cos(radians) * movement.forward
        )
        val stepped = ahead.clone().add(0.0, 1.0, 0.0)
        val target = when {
            !blocked(ahead) -> ahead
            !blocked(stepped) && !passable(from.clone().add(0.0, -GROUND_PROBE, 0.0)) -> stepped
            else -> from.clone().add(0.0, movement.vertical, 0.0)
        }

        if (!movement.isFlying && passable(target.clone().add(0.0, -GROUND_PROBE, 0.0))) {
            target.add(0.0, -GRAVITY, 0.0)
        }

        return target
    }

    private fun smoke(vehicle: FurnitureVehicle, target: Location, yaw: Float) {
        val particle = vehicle.smokeParticle
        val (sx, sz) = FurnitureGeometry.rotate(x = vehicle.smokeOffset[0], z = vehicle.smokeOffset[2], yaw = yaw)

        if (particle != null) {
            target.world?.spawnParticle(
                particle,
                target.clone().add(sx, vehicle.smokeOffset[1], sz),
                vehicle.smokeAmount,
                SMOKE_SPREAD,
                SMOKE_SPREAD,
                SMOKE_SPREAD,
                SMOKE_SPEED
            )
        }
    }

    private fun blocked(displayLocation: Location): Boolean =
        !passable(displayLocation) || !passable(displayLocation.clone().add(0.0, 1.0, 0.0))

    private fun passable(location: Location): Boolean =
        location.isReachable() && location.block.isPassable

    private fun consumeFuel(player: Player, vehicle: FurnitureVehicle): Boolean {
        val now = System.currentTimeMillis()
        val burningSince = fuelClock[player.uniqueId]
        val isBurning = !vehicle.needsFuel ||
            burningSince != null && now - burningSince < vehicle.fuelSeconds * MILLIS_PER_SECOND
        val fuel = if (isBurning) {
            null
        } else {
            player.inventory.storageContents.firstOrNull { stack ->
                stack != null && vehicle.fuelTestables().any { it.matches(stack) }
            }
        }

        if (fuel != null) {
            fuel.amount -= 1
            fuelClock[player.uniqueId] = now
        } else if (!isBurning) {
            warnNoFuel(player, now)
        }

        return isBurning || fuel != null
    }

    private fun warnNoFuel(player: Player, now: Long) {
        var shouldWarn = false

        lastFuelWarning.compute(player.uniqueId) { _, last ->
            shouldWarn = now - (last ?: 0) > MILLIS_PER_SECOND
            if (shouldWarn) now else last
        }

        if (shouldWarn) {
            player.asAudience().sendActionBar(
                plugin.langYml.getString("messages.vehicle-no-fuel").formatEco().toComponent()
            )
        }
    }

    /** One tick of steering: facing, blocks forward, blocks up, whether gravity is off, and whether any key is held. */
    private data class Movement(
        val yaw: Float,
        val forward: Double,
        val vertical: Double,
        val isFlying: Boolean,
        val isMoving: Boolean
    )

    private companion object {
        const val GROUND_PROBE = 0.6
        const val MIN_MOVE_SQUARED = 1.0E-6
        const val HALF_TURN = 180f
        const val SMOKE_SPREAD = 0.05
        const val SMOKE_SPEED = 0.01
        const val MILLIS_PER_SECOND = 1000L
        const val GRAVITY = 0.4
        const val BACKWARD_FACTOR = 0.4
    }
}
