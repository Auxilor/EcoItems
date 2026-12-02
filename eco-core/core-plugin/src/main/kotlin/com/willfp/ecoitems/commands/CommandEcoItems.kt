package com.willfp.ecoitems.commands

import com.willfp.ecoitems.EcoItemsPlugin
import com.willfp.ecoitems.items.EcoItems
import com.willfp.ecoitems.premium.PremiumFeatures
import wiki.ecohub.core.command.command
import wiki.ecohub.core.command.reloadSubcommand

internal fun EcoItemsPlugin.ecoItemsCommand() = command(name = "ecoitems", permission = "ecoitems.command.ecoitems") {
    aliases("ei", "e", "ecoi", "items")

    reloadSubcommand(
        "ecoitems.command.reload",
        "count" to { EcoItems.values().size }
    ) {
        PremiumFeatures.notify(sender)
    }
    giveCommand()
    guiCommand()
    hudCommand()
    glyphCommand()
    glyphsCommand()
    totemCommand()
    dropCommand()
    takeCommand()
    renameCommand()
    repairCommand()
    durabilityCommand()
    hitboxCommand()
    dialogCommand()
    migrateCommand()
}
