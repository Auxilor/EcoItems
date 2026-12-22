package wiki.ecohub.ecoitems.commands

import wiki.ecohub.ecoitems.EcoItemsPlugin
import wiki.ecohub.core.command.command
import wiki.ecohub.core.command.reloadSubcommand

internal fun EcoItemsPlugin.ecoItemsCommand(services: CommandServices) = command(
    name = "ecoitems",
    permission = "ecoitems.command.ecoitems"
) {
    aliases("ei", "e", "ecoi", "items")

    reloadSubcommand(
        "ecoitems.command.reload",
        "count" to { services.items.all().size }
    ) {
        services.premium.notify(sender)
    }
    giveCommand(services)
    guiCommand(services)
    hudCommand(services)
    glyphCommand(services)
    glyphsCommand(services)
    totemCommand(services)
    dropCommand(services)
    takeCommand(services)
    renameCommand()
    repairCommand()
    durabilityCommand()
    hitboxCommand(services)
    dialogCommand(services)
    migrateCommand(services)
}
