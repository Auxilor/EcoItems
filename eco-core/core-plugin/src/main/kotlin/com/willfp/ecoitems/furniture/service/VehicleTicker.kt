package com.willfp.ecoitems.furniture.service

import com.willfp.ecoitems.core.lifecycle.PlayerTickers
import com.willfp.ecoitems.core.world.teleportWithPassengers
import com.willfp.ecoitems.core.worldguard.WorldGuardFlags
import com.willfp.ecoitems.furniture.model.FurnitureGeometry
import com.willfp.ecoitems.items.service.EcoItemService
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.cos
import kotlin.math.sin
import org.bukkit.Location
import org.bukkit.entity.ArmorStand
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
        val stand = player.vehicle as? ArmorStand ?: run {
            fuelClock.remove(player.uniqueId)
            return
        }
        val placed = furnitureService.fromEntity(stand) ?: return
        val furniture = placed.furniture ?: return
        val vehicle = furniture.vehicle ?: return

        // Only the first seat drives.
        if (placed.seatEntities().firstOrNull()?.uniqueId != stand.uniqueId) {
            return
        }

        if (!worldGuard.test(player, placed.base.location, WorldGuardFlags.VEHICLE)) {
            return
        }

        val input = player.currentInput
        var throttle = 0.0
        if (input.isForward) throttle += 1.0
        if (input.isBackward) throttle -= BACKWARD_FACTOR

        val flying = vehicle.flySpeed > 0
        var vertical = 0.0
        if (flying && input.isJump) {
            vertical = vehicle.flySpeed
        }

        val base = placed.base
        val from = base.location

        // The whole stack moves together or not at all; on Folia a piece
        // straddling a region border can't be moved from this thread.
        val parts = listOf(base) + placed.seatEntities() + placed.interactionEntities()
        if (!parts.all { it.isReachable() }) {
            return
        }

        if ((throttle != 0.0 || vertical != 0.0) && !consumeFuel(player, vehicle)) {
            return
        }

        val radians = Math.toRadians(player.location.yaw.toDouble())
        var target = from.clone().add(
            -sin(radians) * vehicle.speed * throttle,
            vertical,
            cos(radians) * vehicle.speed * throttle
        )

        // Two blocks of headroom, with a one-block step up on the ground.
        if (blocked(target)) {
            val stepped = target.clone().add(0.0, 1.0, 0.0)
            target = if (!blocked(stepped) && !passable(from.clone().add(0.0, -0.6, 0.0))) {
                stepped
            } else {
                from.clone().add(0.0, vertical, 0.0)
            }
        }

        // Ground vehicles fall; flying vehicles hover.
        if (!flying && passable(target.clone().add(0.0, -0.6, 0.0))) {
            target.add(0.0, -GRAVITY, 0.0)
        }

        val delta = target.clone().subtract(from)
        if (delta.lengthSquared() < 1.0E-6 && player.location.yaw == from.yaw - 180f) {
            return
        }

        val yaw = player.location.yaw

        val particle = vehicle.smokeParticle
        if (particle != null && (throttle != 0.0 || vertical != 0.0)) {
            val (sx, sz) = FurnitureGeometry.rotate(vehicle.smokeOffset[0], vehicle.smokeOffset[2], yaw)
            target.world?.spawnParticle(
                particle,
                target.clone().add(sx, vehicle.smokeOffset[1], sz),
                vehicle.smokeAmount,
                0.05, 0.05, 0.05,
                0.01
            )
        }

        // Move every entity of the furniture by the same offset; the ridden
        // seat keeps its passenger through the teleport.
        for (entity in parts) {
            val to = entity.location.add(delta.x, delta.y, delta.z)
            if (entity is ItemDisplay) {
                to.yaw = yaw + 180f
            }
            entity.teleportWithPassengers(to).exceptionally { error ->
                plugin.logger.warning("Could not move vehicle part: $error")
                false
            }
        }
    }

    private fun blocked(displayLocation: Location): Boolean =
        !passable(displayLocation) || !passable(displayLocation.clone().add(0.0, 1.0, 0.0))

    // Blocks this thread can't read (a region border, on Folia) count as solid.
    private fun passable(location: Location): Boolean =
        location.isReachable() && location.block.isPassable

    /** True while there's fuel to burn (or none is needed). */
    private fun consumeFuel(player: Player, vehicle: FurnitureVehicle): Boolean {
        if (!vehicle.needsFuel) {
            return true
        }

        val now = System.currentTimeMillis()
        val burningSince = fuelClock[player.uniqueId]
        if (burningSince != null && now - burningSince < vehicle.fuelSeconds * 1000L) {
            return true
        }

        for (stack in player.inventory.storageContents) {
            if (stack == null || vehicle.fuelTestables().none { it.matches(stack) }) {
                continue
            }

            stack.amount -= 1
            fuelClock[player.uniqueId] = now
            return true
        }

        // Rate-limit the warning to once a second.
        if (now - (lastFuelWarning[player.uniqueId] ?: 0) > 1000) {
            lastFuelWarning[player.uniqueId] = now
            player.asAudience().sendActionBar(
                plugin.langYml.getString("messages.vehicle-no-fuel").formatEco().toComponent()
            )
        }
        return false
    }

    private companion object {
        const val GRAVITY = 0.4
        const val BACKWARD_FACTOR = 0.4
    }
}
