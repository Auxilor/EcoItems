package wiki.ecohub.ecoitems.effectssystem

import wiki.ecohub.config.ArgType
import wiki.ecohub.config.Config
import wiki.ecohub.config.ViolationContext
import wiki.ecohub.config.arguments
import wiki.ecohub.core.registry.NoCompileData
import wiki.ecohub.ecoitems.core.premium.PremiumFeature
import wiki.ecohub.ecoitems.core.premium.PremiumFeatures
import wiki.ecohub.ecoitems.items.service.EcoItemService
import wiki.ecohub.ecoitems.materials.model.MiningTiers
import wiki.ecohub.ecoitems.materials.service.MaterialItems
import wiki.ecohub.ecoitems.materials.service.MaterialService
import wiki.ecohub.rules.effect.Effect
import wiki.ecohub.rules.trigger.TriggerData

class EffectRaiseMiningTier(
    private val premium: PremiumFeatures,
    private val items: EcoItemService,
    private val materials: MaterialService,
    private val materialItems: MaterialItems
) : Effect<NoCompileData>("raise_mining_tier") {
    override val description = "Raises the mining tier of the found modular item to at least the given tier."

    override val categories = setOf("inventory")

    override val additionalInfo = listOf(
        "Only changes modular items that mine. The tier stays when parts are swapped, and a lower tier does nothing.",
        "Requires the paid version of EcoItems."
    )

    override val isPermanent = false

    override val arguments = arguments {
        require(
            name = "tier",
            message = "You must specify a valid tier! (wooden, stone, iron, diamond or netherite)",
            getter = Config::getString,
            predicate = { MiningTiers.isKnown(it) }
        )
        describe(
            name = "tier",
            description = "The lowest tier the item mines at: wooden, stone, iron, diamond or netherite.",
            type = ArgType.STRING,
            choices = listOf("wooden", "stone", "iron", "diamond", "netherite"),
            example = "diamond"
        )
    }

    override fun makeCompileData(config: Config, context: ViolationContext): NoCompileData {
        premium.report(PremiumFeature.RAISE_MINING_TIER, context.toString().removeSuffix(" -> args"))
        return NoCompileData
    }

    override fun onTrigger(config: Config, data: TriggerData, compileData: NoCompileData): Boolean {
        val item = data.foundItem
            ?.takeIf { !premium.freeVersion && items.itemOf(it)?.modular?.miningBlocks != null }
            ?: return false

        materials.setMiningTier(
            item,
            MiningTiers.higher(first = materials.getMiningTier(item), second = config.getString("tier"))
        )
        item.itemMeta = materialItems.withMaterials(item).itemMeta
        return true
    }
}
