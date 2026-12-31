package wiki.ecohub.ecoitems.items.integration

import wiki.ecohub.ecoitems.blocks.service.EcoBlock
import wiki.ecohub.ecoitems.core.error.LoadContext
import wiki.ecohub.ecoitems.core.premium.PremiumFeature
import wiki.ecohub.ecoitems.core.premium.PremiumFeatures
import wiki.ecohub.ecoitems.core.registry.ConfigLoader
import wiki.ecohub.ecoitems.crops.service.EcoCrop
import wiki.ecohub.ecoitems.furniture.service.Furniture
import wiki.ecohub.ecoitems.items.service.EcoItem
import wiki.ecohub.ecoitems.items.service.EcoItemProperties
import wiki.ecohub.ecoitems.items.service.EcoItemService
import wiki.ecohub.ecoitems.items.service.ItemPlacement
import wiki.ecohub.ecoitems.materials.service.ModularConfig
import wiki.ecohub.ecoitems.materials.service.PartConfig
import wiki.ecohub.ecoitems.rarity.service.RarityService
import wiki.ecohub.game.lookup.LookupKey
import java.util.concurrent.atomic.AtomicInteger
import wiki.ecohub.config.Config
import wiki.ecohub.config.ViolationContext
import wiki.ecohub.config.section.separatorAmbivalent
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.game.item.CustomItem
import wiki.ecohub.rules.condition.Conditions
import wiki.ecohub.rules.effect.Effects
import wiki.ecohub.rules.holder.slot.SlotTypeMainhand
import wiki.ecohub.rules.holder.slot.SlotTypes

/** Reads an item from items/, after merging its templates, and registers it as a custom item. */
class EcoItemLoader(
    private val plugin: EcoPlugin,
    private val premium: PremiumFeatures,
    private val templates: ItemTemplates,
    private val rarities: RarityService,
    private val stacks: EcoItemStackFactory,
    private val items: () -> EcoItemService
) : ConfigLoader<EcoItem> {
    private val loaded = AtomicInteger()

    /** Starts the free version's item count again, before a reload. */
    fun reset() {
        loaded.set(0)
        templates.load()
    }

    override fun load(id: String, config: Config, context: LoadContext): EcoItem? {
        if (loaded.get() >= PremiumFeatures.FREE_LIMIT && premium.isLocked(PremiumFeature.ITEM_LIMIT, id)) {
            return null
        }

        val resolved = templates.resolve(id, config).separatorAmbivalent()
        val placement = placement(id, resolved)
        val part = resolved.getSubsectionOrNull("part")
            ?.takeUnless { premium.isLocked(PremiumFeature.PARTS, id) }
            ?.let { PartConfig(it, plugin) }
        val modular = resolved.getSubsectionOrNull("modular")
            ?.takeUnless { premium.isLocked(PremiumFeature.MODULAR_ITEMS, id) }
            ?.let { ModularConfig(it, plugin) }
        val violationContext = ViolationContext(plugin, "Item ID $id")

        val item = EcoItem(
            id = plugin.createNamespacedKey(id),
            config = resolved,
            effects = Effects.compile(resolved.getSubsections("effects"), violationContext),
            conditions = Conditions.compile(resolved.getSubsections("conditions"), violationContext),
            properties = properties(id, resolved, placement, part, modular),
            template = stacks.build(ItemStackSpec(id, resolved, placement, part, modular))
        )

        @LookupKey("ecoitems:<id>")
        CustomItem(
            plugin.namespacedKeyFactory.create(id),
            { test -> items().itemOf(test) == item },
            item.itemStack
        ).register()

        loaded.incrementAndGet()
        return item
    }

    private fun properties(
        id: String,
        config: Config,
        placement: ItemPlacement,
        part: PartConfig?,
        modular: ModularConfig?
    ) = EcoItemProperties(
        placement = placement,
        lore = config.getStrings("item.lore"),
        displayName = config.getStringOrNull("item.display-name"),
        slot = SlotTypes[config.getString("slot")] ?: SlotTypeMainhand,
        keepsWhenBroken = config.getBool("keep-when-broken") &&
            !premium.isLocked(PremiumFeature.KEEP_WHEN_BROKEN, id),
        fuelBurnTicks = config.getIntOrNull("fuel.burn-ticks"),
        part = part,
        modular = modular,
        excludeFromGui = config.getBool("exclude-from-gui"),
        excludeFromCommands = config.getBool("exclude-from-commands"),
        rarity = rarities.find(config.getString("rarity"))
    )

    private fun placement(id: String, config: Config): ItemPlacement {
        val block = if (config.has("block")) EcoBlock(plugin, id, config.getSubsection("block")) else null
        val hasCrop = config.has("crop")
        val crop = if (hasCrop && block == null) EcoCrop(plugin, id, config.getSubsection("crop")) else null

        if (hasCrop && block != null) {
            plugin.logger.warning("Item $id has both block: and crop: sections; ignoring crop")
        }

        return ItemPlacement(
            block = block,
            furniture = furnitureOf(id, config),
            crop = crop
        )
    }

    private fun furnitureOf(id: String, config: Config): Furniture? {
        if (!config.has("furniture")) {
            return null
        }

        val furniture = Furniture(plugin, id, config.getSubsection("furniture"))
        if (furniture.stateModels.any { it.hasAssets }) {
            premium.report(PremiumFeature.FURNITURE_STATES, id)
        }
        return furniture
    }
}
