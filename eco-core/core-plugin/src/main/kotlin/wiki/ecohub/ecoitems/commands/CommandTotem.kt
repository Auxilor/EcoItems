package wiki.ecohub.ecoitems.commands

import wiki.ecohub.ecoitems.items.service.EcoItem
import org.bukkit.Bukkit
import org.bukkit.EntityEffect
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import wiki.ecohub.core.command.CommandBuilder
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.game.entity.runOwned

internal fun CommandBuilder<CommandSender>.totemCommand(services: CommandServices) = subcommand(
    name = "totem",
    permission = "ecoitems.command.totem"
) {
    executes {
        val ecoItem = services.items.find(args.getOrNull(0)) ?: fail("invalid-item")

        val player = if (args.size > 1) {
            argument(1, missingKey = "invalid-player", invalidKey = "invalid-player") { Bukkit.getPlayer(it) }
        } else {
            sender as? Player ?: fail("invalid-player")
        }

        player.runOwned(plugin) { playTotemAnimation(plugin, player, ecoItem) }

        sender.sendMessage(
            plugin.langYml.getMessage("totem-played")
                .replace(oldValue = "%item%", newValue = ecoItem.id.key)
                .replace(oldValue = "%recipient%", newValue = player.name)
        )
    }

    completes {
        when (args.size) {
            1 -> services.items.all().filterNot { it.excludeFromCommands }.map { it.id.key }
            2 -> playerNames()
            else -> emptyList()
        }
    }
}

/**
 * The client renders the totem pop with whatever sits in the offhand, so
 * the item goes there for a tick around the effect and is put back after.
 */
fun playTotemAnimation(plugin: EcoPlugin, player: Player, item: EcoItem) {
    val previous = player.inventory.itemInOffHand

    player.inventory.setItemInOffHand(item.itemStack)
    player.playEffect(EntityEffect.TOTEM_RESURRECT)

    plugin.scheduler.onEntity(player).run {
        if (player.isOnline) {
            player.inventory.setItemInOffHand(previous)
        }
    }
}
