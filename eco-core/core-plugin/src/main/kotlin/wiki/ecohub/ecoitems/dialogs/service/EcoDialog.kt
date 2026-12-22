package wiki.ecohub.ecoitems.dialogs.service

import wiki.ecohub.ecoitems.api.dialog.Dialog as ApiDialog
import wiki.ecohub.ecoitems.core.world.dispatchAsConsole
import wiki.ecohub.ecoitems.core.world.dispatchAsPlayer
import io.papermc.paper.dialog.Dialog
import io.papermc.paper.registry.data.dialog.ActionButton
import io.papermc.paper.registry.data.dialog.DialogBase
import io.papermc.paper.registry.data.dialog.action.DialogAction
import io.papermc.paper.registry.data.dialog.body.DialogBody
import io.papermc.paper.registry.data.dialog.type.DialogType
import java.util.Objects
import net.kyori.adventure.text.event.ClickCallback
import org.bukkit.entity.Player
import wiki.ecohub.config.Config
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.core.plugin.startup.Prerequisite
import wiki.ecohub.core.registry.KRegistrable
import wiki.ecohub.ui.text.StringUtils
import wiki.ecohub.ui.text.formatEco

// Paper added the dialog API in 1.21.7, and Spigot has none.
private val isSupported: Boolean
    get() = Prerequisite.HAS_PAPER.isMet && Prerequisite.hasVersion(major = 1, minor = 21, patch = 7).isMet

/**
 * A native Minecraft dialog screen (Paper 1.21.7+ servers): a title, body
 * text, and action buttons that run commands. Configs load everywhere;
 * opening refuses where the API doesn't exist.
 */
class EcoDialog(
    private val plugin: EcoPlugin,
    override val id: String,
    val config: Config
) : KRegistrable, ApiDialog {
    override val title: String = config.getFormattedString("title")

    override val body: List<String> = config.getFormattedStrings("body")

    override val canCloseWithEscape: Boolean = config.getBoolOrNull("can-close-with-escape") != false

    val buttons = config.getSubsections("buttons").map { button ->
        DialogButton(
            label = button.getFormattedString("label"),
            tooltip = button.getFormattedStringOrNull("tooltip"),
            commands = button.getStrings("commands"),
            consoleCommands = button.getStrings("console-commands")
        )
    }

    /** Opens the dialog; false when the platform can't show dialogs. */
    fun open(player: Player): Boolean {
        if (!isSupported) {
            plugin.logger.warning("Dialogs need Paper 1.21.7+")
            return false
        }

        Paper.open(plugin, this, player)
        return true
    }

    class DialogButton(
        val label: String,
        val tooltip: String?,
        val commands: List<String>,
        val consoleCommands: List<String>
    )

    /** The only object touching the (Paper-only) dialog API. */
    @Suppress("UnstableApiUsage")
    private object Paper {
        fun open(plugin: EcoPlugin, dialog: EcoDialog, player: Player) {
            val base = DialogBase.builder(
                dialog.title.toComponent()
            )
                .canCloseWithEscape(dialog.canCloseWithEscape)
                .body(dialog.body.map {
                    DialogBody.plainMessage(it.toComponent())
                })
                .build()

            val type = if (dialog.buttons.isEmpty()) {
                DialogType.notice()
            } else {
                DialogType.multiAction(
                    dialog.buttons.map { actionButton(plugin, it) }
                ).build()
            }

            val built = Dialog.create { factory ->
                factory.empty().base(base).type(type)
            }

            player.showDialog(built)
        }

        private fun actionButton(
            plugin: EcoPlugin,
            button: DialogButton
        ): ActionButton {
            val action = DialogAction.customClick(
                { _, audience ->
                    if (audience is Player) {
                        runCommands(plugin, button, audience)
                    }
                },
                ClickCallback.Options.builder().build()
            )

            return ActionButton.builder(button.label.toComponent())
                .tooltip(button.tooltip?.toComponent())
                .action(action)
                .build()
        }

        private fun runCommands(plugin: EcoPlugin, button: DialogButton, player: Player) {
            for (command in button.commands) {
                plugin.dispatchAsPlayer(player, command.replace(oldValue = "%player%", newValue = player.name))
            }
            for (command in button.consoleCommands) {
                plugin.dispatchAsConsole(command.replace(oldValue = "%player%", newValue = player.name))
            }
        }

        private fun String.toComponent() = StringUtils.toComponent(formatEco())
    }

    override fun equals(other: Any?): Boolean {
        if (other !is EcoDialog) {
            return false
        }

        return this.id == other.id
    }

    override fun hashCode(): Int = Objects.hash(this.id)

    override fun toString(): String = "EcoDialog{$id}"
}
