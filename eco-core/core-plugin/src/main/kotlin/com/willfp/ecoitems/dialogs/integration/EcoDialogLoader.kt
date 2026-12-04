package com.willfp.ecoitems.dialogs.integration

import com.willfp.ecoitems.core.error.LoadContext
import com.willfp.ecoitems.core.registry.ConfigLoader
import com.willfp.ecoitems.dialogs.service.EcoDialog
import wiki.ecohub.config.Config
import wiki.ecohub.config.section.separatorAmbivalent
import wiki.ecohub.core.plugin.EcoPlugin

/** Reads a dialog from dialogs/. */
class EcoDialogLoader(
    private val plugin: EcoPlugin
) : ConfigLoader<EcoDialog> {
    override fun load(id: String, config: Config, context: LoadContext): EcoDialog =
        EcoDialog(plugin, id, config.separatorAmbivalent())
}
