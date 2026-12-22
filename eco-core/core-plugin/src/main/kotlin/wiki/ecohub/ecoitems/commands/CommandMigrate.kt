package wiki.ecohub.ecoitems.commands

import wiki.ecohub.ecoitems.migration.service.Migrations
import org.bukkit.command.CommandSender
import wiki.ecohub.core.command.CommandBuilder

internal fun CommandBuilder<CommandSender>.migrateCommand(services: CommandServices) = subcommand(
    name = "migrate",
    permission = "ecoitems.command.migrate"
) {
    executes {
        val source = args.firstOrNull() ?: fail("migrate-usage")

        val result = services.migrations.migrate(source) ?: fail("migrate-usage")

        sender.sendMessage(
            plugin.langYml.getMessage("migrated")
                .replace(oldValue = "%summary%", newValue = result.summary())
        )

        plugin.reload()
    }

    completes {
        if (args.size == 1) Migrations.SOURCES.map { it.lowercase() } else emptyList()
    }
}
