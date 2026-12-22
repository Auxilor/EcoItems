package wiki.ecohub.ecoitems.huds.integration

import wiki.ecohub.ecoitems.core.error.LoadContext
import wiki.ecohub.ecoitems.core.premium.PremiumFeature
import wiki.ecohub.ecoitems.core.premium.PremiumFeatures
import wiki.ecohub.ecoitems.core.registry.ConfigLoader
import wiki.ecohub.ecoitems.huds.service.Hud
import wiki.ecohub.config.Config
import wiki.ecohub.core.plugin.EcoPlugin

/** Reads a HUD from huds/; reported as premium on the free version. */
class HudLoader(
    private val plugin: EcoPlugin,
    private val premium: PremiumFeatures
) : ConfigLoader<Hud> {
    override fun load(id: String, config: Config, context: LoadContext): Hud {
        premium.report(PremiumFeature.HUDS, id)
        return Hud(plugin, id, config)
    }
}
