package com.willfp.ecoitems.dialogs.service

import com.willfp.ecoitems.api.dialog.Dialog
import com.willfp.ecoitems.api.dialog.DialogsManager
import com.willfp.ecoitems.core.registry.ConfigDrivenRegistry
import org.bukkit.entity.Player

/** Lookups over the loaded dialogs, and opening them. */
class DialogService(private val registry: ConfigDrivenRegistry<EcoDialog>) : DialogsManager {
    fun all(): Collection<EcoDialog> = registry.all()

    fun find(id: String?): EcoDialog? = registry.find(id)

    override fun getDialogs(): Collection<EcoDialog> = all()

    override fun getDialog(id: String): EcoDialog? = find(id)

    override fun openDialog(player: Player, dialog: Dialog): Boolean = find(dialog.id)?.open(player) == true
}
