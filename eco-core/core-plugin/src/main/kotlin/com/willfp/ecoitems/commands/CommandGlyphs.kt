package com.willfp.ecoitems.commands

import org.bukkit.command.CommandSender
import wiki.ecohub.core.command.CommandBuilder

internal fun CommandBuilder<CommandSender>.glyphsCommand(services: CommandServices) = playerSubcommand(
    name = "glyphs",
    permission = "ecoitems.command.glyphs"
) {
    executes {
        val feature = services.pack() ?: fail("glyphs-require-paid")

        if (!feature.openGlyphPicker(sender)) {
            reply("no-glyphs")
        }
    }
}
