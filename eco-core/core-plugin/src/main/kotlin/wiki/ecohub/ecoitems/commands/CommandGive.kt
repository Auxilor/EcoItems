package wiki.ecohub.ecoitems.commands

import org.bukkit.Bukkit
import org.bukkit.command.CommandSender
import wiki.ecohub.core.command.CommandBuilder
import wiki.ecohub.game.entity.player.giveOrDrop
import wiki.ecohub.game.entity.runOwned

private const val AMOUNT_ARGUMENT_COUNT = 3

private val numbers = listOf(
    "1",
    "2",
    "3",
    "4",
    "5",
    "10",
    "32",
    "64"
)

internal fun CommandBuilder<CommandSender>.giveCommand(services: CommandServices) = subcommand(
    name = "give",
    permission = "ecoitems.command.give"
) {
    executes {
        val player = argument(0, missingKey = "invalid-player", invalidKey = "invalid-player") { Bukkit.getPlayer(it) }

        val ecoItem = services.items.find(args.getOrNull(1)) ?: fail("invalid-item")

        val amountArg = args.getOrNull(2)?.toIntOrNull()
        val amount = amountArg?.takeIf { it > 0 } ?: 1

        val message = plugin.langYml.getMessage("give-success")
            .replace(oldValue = "%item%", newValue = ecoItem.id.key)
            .replace(oldValue = "%recipient%", newValue = player.name)

        sender.sendMessage(message)

        val materialArgs = args.drop(if (amountArg == null) 2 else 3)
        val item = services.materialItems.withMaterialArgs(ecoItem.itemStack, materialArgs)

        item.amount = amount

        player.runOwned(plugin) {
            player.giveOrDrop(item)
        }
    }

    completes {
        when (args.size) {
            1 -> playerNames()
            2 -> services.items.all().filterNot { it.excludeFromCommands }.map { it.id.key }
            AMOUNT_ARGUMENT_COUNT -> numbers
            else -> emptyList()
        }
    }
}
