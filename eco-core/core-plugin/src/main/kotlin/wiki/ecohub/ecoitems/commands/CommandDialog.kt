package wiki.ecohub.ecoitems.commands

import org.bukkit.Bukkit
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import wiki.ecohub.core.command.CommandBuilder
import wiki.ecohub.game.entity.runOwned

internal fun CommandBuilder<CommandSender>.dialogCommand(services: CommandServices) = subcommand(
    name = "dialog",
    permission = "ecoitems.command.dialog"
) {
    executes {
        val dialog = services.dialogs.find(args.getOrNull(0)) ?: fail("invalid-dialog")

        val player = if (args.size > 1) {
            argument(1, missingKey = "invalid-player", invalidKey = "invalid-player") { Bukkit.getPlayer(it) }
        } else {
            sender as? Player ?: fail("invalid-player")
        }

        player.runOwned(plugin) {
            if (!dialog.open(player)) {
                reply("dialogs-unsupported")
            }
        }
    }

    completes {
        when (args.size) {
            1 -> services.dialogs.all().map { it.id }
            2 -> playerNames()
            else -> emptyList()
        }
    }
}
