package com.willfp.ecoitems.libreforge

import com.willfp.ecoitems.core.premium.PremiumFeatures
import com.willfp.ecoitems.items.service.EcoItemService
import com.willfp.ecoitems.materials.service.MaterialItems
import com.willfp.ecoitems.materials.service.MaterialService
import wiki.ecohub.rules.condition.Conditions
import wiki.ecohub.rules.effect.Effects

/** Every libreforge node EcoItems adds. */
class LibreforgeRegistrations(
    private val premium: PremiumFeatures,
    private val items: EcoItemService,
    private val materials: MaterialService,
    private val materialItems: MaterialItems
) {
    fun register() {
        Conditions.register(ConditionHasEcoItem)
        Effects.register(EffectRaiseMiningTier(premium, items, materials, materialItems))
    }
}
