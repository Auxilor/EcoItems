package com.willfp.ecoitems.api.dialog

import org.bukkit.entity.Player

interface DialogsManager {
    fun getDialogs(): Collection<Dialog>

    fun getDialog(id: String): Dialog?

    /**
     * Opens [dialog] for [player], as `/ecoitems dialog` does. Fires no event.
     *
     * @return False when the server has no dialog API or [dialog] is not loaded.
     */
    fun openDialog(player: Player, dialog: Dialog): Boolean
}
