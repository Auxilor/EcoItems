package wiki.ecohub.ecoitems.commands

import org.bukkit.command.CommandSender
import wiki.ecohub.core.command.CommandBuilder

internal fun CommandBuilder<CommandSender>.glyphCommand(services: CommandServices) = subcommand(
    name = "glyph",
    permission = "ecoitems.command.glyph"
) {
    executes {
        val feature = services.pack() ?: fail("glyphs-require-paid")

        val id = args.firstOrNull()?.lowercase() ?: fail("invalid-glyph")

        val chars = feature.glyphRenderer.chars(id) ?: fail("invalid-glyph")

        sender.sendMessage(
            plugin.langYml.getMessage("glyph-message")
                .replace(oldValue = "%glyph%", newValue = id)
                .replace(oldValue = "%char%", newValue = chars)
        )
    }

    completes {
        if (args.size == 1) services.glyphs.all().map { it.id } else emptyList()
    }
}
