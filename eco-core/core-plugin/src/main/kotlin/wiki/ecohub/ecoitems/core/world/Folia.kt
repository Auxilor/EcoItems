package wiki.ecohub.ecoitems.core.world

import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import wiki.ecohub.core.platform.dispatchConsoleCommand
import wiki.ecohub.core.platform.runGlobal
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.core.plugin.startup.Prerequisite
import wiki.ecohub.game.entity.runOwned
import java.util.concurrent.CompletableFuture

/**
 * Teleports with any passengers still riding, completing with whether it
 * worked. Folia only allows async teleports; elsewhere this is a synchronous
 * teleport, already complete when it returns. Spigot refuses to teleport an
 * entity that has passengers, so they get off and back on around it there.
 */
@Suppress("F004")
fun Entity.teleportWithPassengers(location: Location): CompletableFuture<Boolean> {
    if (Prerequisite.HAS_PAPER.isMet) {
        return PaperTeleports.teleportWithPassengers(this, location)
    }

    val riders = passengers
    riders.forEach { removePassenger(it) }
    val teleported = teleport(location)
    riders.forEach { addPassenger(it) }
    return CompletableFuture.completedFuture(teleported)
}

/** Runs a command as [player], on the thread that owns them. */
fun EcoPlugin.dispatchAsPlayer(player: Player, command: String) {
    player.runOwned(this) { Bukkit.dispatchCommand(player, command) }
}

/** Runs a command as the console, which Folia only allows on the global region. */
fun EcoPlugin.dispatchAsConsole(command: String) {
    Bukkit.getServer().runGlobal(this) { Bukkit.getServer().dispatchConsoleCommand(command) }
}
