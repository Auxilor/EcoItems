package com.willfp.ecoitems.materials.integration

import com.willfp.ecoitems.core.placeholders.PlaceholderSource
import com.willfp.ecoitems.materials.service.MaterialService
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
