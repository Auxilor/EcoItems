package com.willfp.ecoitems.materials.integration

import com.willfp.ecoitems.core.error.LoadContext
import com.willfp.ecoitems.core.premium.PremiumFeature
import com.willfp.ecoitems.core.premium.PremiumFeatures
import com.willfp.ecoitems.core.registry.ConfigLoader
import com.willfp.ecoitems.materials.service.Material
import wiki.ecohub.config.Config
import wiki.ecohub.config.ViolationContext
import wiki.ecohub.core.plugin.EcoPlugin

/** Reads a material from materials/; skipped on the free version. */
class MaterialLoader(
    private val plugin: EcoPlugin,
    private val premium: PremiumFeatures
) : ConfigLoader<Material> {
    override fun load(id: String, config: Config, context: LoadContext): Material? {
        if (premium.isLocked(PremiumFeature.MATERIALS, id)) {
            return null
        }
        return Material(id, config, ViolationContext(plugin, "Material ID $id"))
    }
}
