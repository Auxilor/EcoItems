package com.willfp.ecoitems.sounds.integration

import com.willfp.ecoitems.core.error.LoadContext
import com.willfp.ecoitems.core.premium.PremiumFeature
import com.willfp.ecoitems.core.premium.PremiumFeatures
import com.willfp.ecoitems.core.registry.ConfigLoader
import com.willfp.ecoitems.sounds.service.Sound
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
