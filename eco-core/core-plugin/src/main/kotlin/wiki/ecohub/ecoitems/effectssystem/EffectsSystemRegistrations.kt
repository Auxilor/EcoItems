package wiki.ecohub.ecoitems.effectssystem

import wiki.ecohub.ecoitems.core.premium.PremiumFeatures
import wiki.ecohub.ecoitems.items.service.EcoItemService
import wiki.ecohub.ecoitems.materials.service.MaterialItems
import wiki.ecohub.ecoitems.materials.service.MaterialService
import wiki.ecohub.rules.condition.Conditions
import wiki.ecohub.rules.effect.Effects

/** Every effects system node EcoItems adds. */
class EffectsSystemRegistrations(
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
