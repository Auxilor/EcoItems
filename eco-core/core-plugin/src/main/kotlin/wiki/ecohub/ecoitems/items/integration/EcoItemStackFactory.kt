package wiki.ecohub.ecoitems.items.integration

import wiki.ecohub.ecoitems.core.persistence.ItemKeys
import wiki.ecohub.ecoitems.core.premium.PremiumFeature
import wiki.ecohub.ecoitems.core.premium.PremiumFeatures
import wiki.ecohub.ecoitems.items.model.LegacyAttribute
import wiki.ecohub.ecoitems.items.service.ItemPlacement
import wiki.ecohub.ecoitems.items.service.LORE_SEPARATOR
import wiki.ecohub.ecoitems.items.service.encoded
import wiki.ecohub.ecoitems.materials.service.ModularConfig
import wiki.ecohub.ecoitems.materials.service.PartConfig
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.ArmorMeta
import org.bukkit.persistence.PersistentDataType
import wiki.ecohub.config.Config
import wiki.ecohub.config.toPlainValues
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.core.plugin.startup.Prerequisite
import wiki.ecohub.core.registry.keyOf
import wiki.ecohub.game.entity.attributeOf
import wiki.ecohub.game.item.Items
import wiki.ecohub.game.item.builder.ItemStackBuilder
import wiki.ecohub.game.item.component.legacyToComponentValue
import wiki.ecohub.game.item.fast
import wiki.ecohub.game.item.lookup.EmptyTestableItem
import wiki.ecohub.game.item.withComponents
import wiki.ecohub.ui.display.Display

private val harnesses = Prerequisite.hasVersion(major = 1, minor = 21, patch = 6)

/** Components in the example items that older Minecraft versions do not have, with the version that added them. */
private val newerComponents = mapOf(
    "minecraft:equippable" to Prerequisite.hasVersion(major = 1, minor = 21, patch = 2),
    "minecraft:painting/variant" to Prerequisite.hasVersion(major = 1, minor = 21, patch = 5)
)

/** Values that components only accept from a later version on, as errors name them. */
private val newerValues = mapOf(
    "name:saddle" to Prerequisite.hasVersion(major = 1, minor = 21, patch = 5),
    "minecraft:happy_ghast" to harnesses
)

/** What the stack factory needs to know about an item beyond its config. */
data class ItemStackSpec(
    val id: String,
    val config: Config,
    val placement: ItemPlacement,
    val part: PartConfig?,
    val modular: ModularConfig?
)

/**
 * Builds the item stack an item config describes, with the baselines updates compare against.
 *
 * In `withComponents`: Keys without a namespace are minecraft components - saves quoting.
 *
 * In `withComponents`: name is shorthand for the item_name component (unlike display-name,
 * which sets a custom name through the display system). It's formatted
 * here, so it goes in as a component rather than as a plain string.
 *
 * In `withComponents`: Before components, combat stats were three top-level options holding
 * the item's total value, applied to the player as attribute modifiers
 * while the item was held. They're deprecated, but plenty of configs
 * still have them, so they're converted rather than ignored.
 *
 * In `withComponents`: The item_model component was added in 1.21.2.
 *
 * In `withComponents`: The pack system generates the matching assets on reload.
 */
class EcoItemStackFactory(
    private val plugin: EcoPlugin,
    private val premium: PremiumFeatures,
    private val pending: PendingRegistrations
) {
    fun build(spec: ItemStackSpec): ItemStack {
        val itemConfig = spec.config.getSubsection("item")
        val base = Items.lookup(itemConfig.getString("item"))
        if (base is EmptyTestableItem && !isNewerItem(itemConfig.getString("item"))) {
            plugin.logger.warning("Item ${spec.id} has an invalid base item '${itemConfig.getString("item")}'")
        }
        val displayName = if (itemConfig.has("display-name")) {
            itemConfig.getFormattedString("display-name")
        } else {
            null
        }

        val lore = itemConfig.getFormattedStrings("lore").map { "${Display.PREFIX}$it" }

        val built = ItemStackBuilder(base.getItem()).apply {
            if (displayName != null) {
                setDisplayName(displayName)
            }
            addLoreLines(lore)
        }.build().withComponents(spec, itemConfig)

        built.itemMeta = built.itemMeta?.apply {
            persistentDataContainer.set(ItemKeys.item, PersistentDataType.STRING, spec.id)
        }

        val loreComponents = built.fast().getLoreComponents().encoded()

        built.itemMeta = built.itemMeta?.apply {
            if (displayName != null) {
                persistentDataContainer.set(ItemKeys.baseDisplayName, PersistentDataType.STRING, displayName)
            }
            persistentDataContainer.set(ItemKeys.baseLore, PersistentDataType.STRING, lore.joinToString(LORE_SEPARATOR))
            persistentDataContainer.set(ItemKeys.baseLoreComponents, PersistentDataType.STRING, loreComponents)
            val armorTrim = (this as? ArmorMeta)?.trim
            if (armorTrim != null) {
                persistentDataContainer.set(ItemKeys.baseTrim, PersistentDataType.STRING, armorTrim.encoded())
            }
        }

        return built
    }

    private fun ItemStack.withComponents(spec: ItemStackSpec, itemConfig: Config): ItemStack {
        val components = itemConfig.getSubsection("components").toPlainValues()
            .mapKeys { (key, _) -> if (":" in key) key else "minecraft:$key" }
            .toMutableMap()

        if (itemConfig.has("name")) {
            components.putIfAbsent(
                "minecraft:item_name",
                legacyToComponentValue(itemConfig.getFormattedString("name"))
            )
        }

        val legacy = LegacyAttribute.modifiers(components["minecraft:attribute_modifiers"]) {
            spec.config.getDoubleOrNull(it)
        }
        if (legacy.isNotEmpty()) {
            plugin.logger.warning(
                "Item ${spec.id} uses the deprecated ${legacy.joinToString { it.option }} " +
                        "option(s); use the minecraft:attribute_modifiers component instead"
            )

            val configured = (components["minecraft:attribute_modifiers"] as? List<*>).orEmpty()
            components["minecraft:attribute_modifiers"] = legacy.map { it.modifier } + configured
        }

        (components["minecraft:attribute_modifiers"] as? List<*>)?.let { modifiers ->
            components["minecraft:attribute_modifiers"] = modifiers.map(::withServerAttribute)
        }

        if (hasTextureConfig(spec, itemConfig)) {
            premium.report(PremiumFeature.TEXTURES, spec.id)
        }

        val hasItemModel = Prerequisite.hasVersion(major = 1, minor = 21, patch = 2).isMet
        if (!premium.freeVersion && needsItemModel(spec, itemConfig) && hasItemModel) {
            components.putIfAbsent("minecraft:item_model", "ecoitems:${spec.id}")
        }

        if (components.isEmpty()) {
            return this
        }

        val result = withComponents(components)

        for (error in result.errors.filterNot(::isNewerComponent)) {
            val waiting = pending.describe(error)
            if (waiting != null) {
                plugin.logger.warning(
                    "Item ${spec.id} references the $waiting, which registers on the next server restart"
                )
            } else {
                plugin.logger.warning("Invalid component on item ${spec.id}: $error")
            }
        }

        return result.item
    }

    /** Before 1.21.2 attributes have other keys, such as generic.attack_damage. */
    private fun withServerAttribute(modifier: Any?): Any? {
        val type = (modifier as? Map<*, *>)?.get("type")?.toString() ?: return modifier
        val attribute = attributeOf(type) ?: return modifier
        return modifier + ("type" to keyOf(attribute).toString())
    }

    private fun isNewerItem(item: String): Boolean =
        item.endsWith("_harness") && !harnesses.isMet

    private fun isNewerComponent(error: String): Boolean =
        newerComponents[error.substringBefore(": ")]?.isMet == false ||
            newerValues.any { (value, version) -> value in error && !version.isMet }

    private fun hasTextureConfig(spec: ItemStackSpec, itemConfig: Config): Boolean =
        listOf("texture", "model", "definition", "hand-texture").any { itemConfig.has(it) } ||
            spec.placement.block?.hasAssets == true ||
            spec.placement.crop?.run { block.hasAssets } == true

    private fun needsItemModel(spec: ItemStackSpec, itemConfig: Config): Boolean =
        hasTextureConfig(spec, itemConfig) || spec.part?.texture != null || spec.modular != null
}
