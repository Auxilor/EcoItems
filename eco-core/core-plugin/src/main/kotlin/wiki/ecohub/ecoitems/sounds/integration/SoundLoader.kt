package wiki.ecohub.ecoitems.sounds.integration

import wiki.ecohub.ecoitems.core.error.LoadContext
import wiki.ecohub.ecoitems.core.premium.PremiumFeature
import wiki.ecohub.ecoitems.core.premium.PremiumFeatures
import wiki.ecohub.ecoitems.core.registry.ConfigLoader
import wiki.ecohub.ecoitems.sounds.service.Sound
import wiki.ecohub.config.Config
import wiki.ecohub.core.plugin.EcoPlugin

/** Reads a sound from sounds/; reported as premium on the free version. */
class SoundLoader(
    private val plugin: EcoPlugin,
    private val premium: PremiumFeatures
) : ConfigLoader<Sound> {
    override fun load(id: String, config: Config, context: LoadContext): Sound {
        premium.report(PremiumFeature.SOUNDS, id)
        return Sound(plugin, id, config)
    }
}
