package wiki.ecohub.ecoitems.commands

import org.bukkit.command.CommandSender
import wiki.ecohub.core.command.CommandBuilder

internal fun CommandBuilder<CommandSender>.hudCommand(services: CommandServices) = playerSubcommand(
    name = "hud",
    permission = "ecoitems.command.hud"
) {
    subcommand(name = "toggle", permission = "ecoitems.command.hud.toggle") {
        executes {
            val feature = services.pack() ?: fail("huds-require-paid")

            val id = args.firstOrNull()?.lowercase() ?: fail("invalid-hud")

            val enabled = feature.hudState.toggle(sender, id) ?: fail("invalid-hud")

            sender.sendMessage(
                plugin.langYml.getMessage(if (enabled) "hud-toggled-on" else "hud-toggled-off")
                    .replace(oldValue = "%hud%", newValue = id)
            )
        }

        completes {
            if (args.size == 1) services.huds.all().map { it.id } else emptyList()
        }
    }
}
