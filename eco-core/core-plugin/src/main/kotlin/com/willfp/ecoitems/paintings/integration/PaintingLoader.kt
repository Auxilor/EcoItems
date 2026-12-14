package com.willfp.ecoitems.paintings.integration

import com.willfp.ecoitems.core.error.LoadContext
import com.willfp.ecoitems.core.premium.PremiumFeature
import com.willfp.ecoitems.core.premium.PremiumFeatures
import com.willfp.ecoitems.core.registry.ConfigLoader
import com.willfp.ecoitems.paintings.service.Painting
import wiki.ecohub.config.Config
import wiki.ecohub.core.plugin.EcoPlugin

/** Reads a painting from paintings/; reported as premium on the free version. */
class PaintingLoader(
    private val plugin: EcoPlugin,
    private val premium: PremiumFeatures
) : ConfigLoader<Painting> {
    override fun load(id: String, config: Config, context: LoadContext): Painting {
        premium.report(PremiumFeature.PAINTINGS, id)
        return Painting(plugin, id, config)
    }
}
