package wiki.ecohub.ecoitems.paintings.integration

import wiki.ecohub.ecoitems.core.error.LoadContext
import wiki.ecohub.ecoitems.core.premium.PremiumFeature
import wiki.ecohub.ecoitems.core.premium.PremiumFeatures
import wiki.ecohub.ecoitems.core.registry.ConfigLoader
import wiki.ecohub.ecoitems.paintings.service.Painting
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
