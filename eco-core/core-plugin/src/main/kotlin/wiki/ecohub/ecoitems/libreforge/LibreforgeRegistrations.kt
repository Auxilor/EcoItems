package wiki.ecohub.ecoitems.libreforge

import wiki.ecohub.ecoitems.core.premium.PremiumFeatures
import wiki.ecohub.ecoitems.items.service.EcoItemService
import wiki.ecohub.ecoitems.materials.service.MaterialItems
import wiki.ecohub.ecoitems.materials.service.MaterialService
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
