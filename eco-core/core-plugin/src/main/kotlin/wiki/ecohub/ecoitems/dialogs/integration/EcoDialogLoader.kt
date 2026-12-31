package wiki.ecohub.ecoitems.dialogs.integration

import wiki.ecohub.ecoitems.core.error.LoadContext
import wiki.ecohub.ecoitems.core.registry.ConfigLoader
import wiki.ecohub.ecoitems.dialogs.service.EcoDialog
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
