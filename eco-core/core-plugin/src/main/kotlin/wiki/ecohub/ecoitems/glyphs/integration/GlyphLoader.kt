package wiki.ecohub.ecoitems.glyphs.integration

import wiki.ecohub.ecoitems.core.error.LoadContext
import wiki.ecohub.ecoitems.core.premium.PremiumFeature
import wiki.ecohub.ecoitems.core.premium.PremiumFeatures
import wiki.ecohub.ecoitems.core.registry.ConfigLoader
import wiki.ecohub.ecoitems.glyphs.service.Glyph
import wiki.ecohub.config.Config
import wiki.ecohub.core.plugin.EcoPlugin

/** Reads a glyph from glyphs/; reported as premium on the free version. */
class GlyphLoader(
    private val plugin: EcoPlugin,
    private val premium: PremiumFeatures
) : ConfigLoader<Glyph> {
    override fun load(id: String, config: Config, context: LoadContext): Glyph {
        premium.report(PremiumFeature.GLYPHS, id)
        return Glyph(plugin, id, config)
    }
}
