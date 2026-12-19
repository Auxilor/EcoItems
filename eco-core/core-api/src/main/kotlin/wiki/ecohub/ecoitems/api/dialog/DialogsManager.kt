package wiki.ecohub.ecoitems.api.dialog

import org.bukkit.entity.Player

/** Looks up and opens configured dialogs. */
interface DialogsManager {
    /** Every loaded dialog. */
    fun getDialogs(): Collection<Dialog>

    /** The dialog with this id; null when none is loaded. */
    fun getDialog(id: String): Dialog?

    /**
     * Opens [dialog] for [player], as `/ecoitems dialog` does. Fires no event.
     *
     * @return False when the server has no dialog API or [dialog] is not loaded.
     */
    fun openDialog(player: Player, dialog: Dialog): Boolean
}
