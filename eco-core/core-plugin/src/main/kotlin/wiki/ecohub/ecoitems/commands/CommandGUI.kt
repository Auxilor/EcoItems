package wiki.ecohub.ecoitems.commands

import org.bukkit.command.CommandSender
import wiki.ecohub.core.command.CommandBuilder

internal fun CommandBuilder<CommandSender>.guiCommand(services: CommandServices) = playerSubcommand(
    name = "gui",
    permission = "ecoitems.command.gui"
) {
    executes {
        services.itemsMenu.open(sender)
    }
}
