package wiki.ecohub.ecoitems.materials.integration

import wiki.ecohub.ecoitems.core.placeholders.PlaceholderSource
import wiki.ecohub.ecoitems.materials.service.MaterialService
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.ui.placeholder.Placeholder

/** The materials slice's placeholders. */
class MaterialPlaceholders(
    private val materials: MaterialService,
    private val freeVersion: Boolean
) : PlaceholderSource {
    override fun externalPlaceholders(plugin: EcoPlugin): List<Placeholder> =
        listOf(MaterialCountPlaceholder(plugin, materials, freeVersion))
}
