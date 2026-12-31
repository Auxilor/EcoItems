package wiki.ecohub.ecoitems.materials.integration

import wiki.ecohub.ecoitems.core.persistence.ItemKeys
import wiki.ecohub.ecoitems.items.service.EcoItem
import wiki.ecohub.ecoitems.items.service.EcoItemService
import wiki.ecohub.ecoitems.materials.service.MaterialItems
import wiki.ecohub.ecoitems.materials.service.MaterialService
import wiki.ecohub.game.lookup.LookupArg
import java.util.function.Predicate
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.Damageable
import org.bukkit.inventory.meta.ItemMeta
import org.bukkit.persistence.PersistentDataType
import wiki.ecohub.core.plugin.startup.Prerequisite
import wiki.ecohub.game.item.copyModelDataFrom
import wiki.ecohub.game.item.editItemMeta
import wiki.ecohub.game.item.getPersistentData
import wiki.ecohub.game.item.lookup.LookupArgParser

/**
 * Lets item lookups name materials: `ecoitems:<part> material:<id>` and
 * `ecoitems:<modular item> <slot>:<id> ...`. Lookups hand over the item to modify, so the item is
 * rebuilt with its materials and the rebuilt item's material data is copied across.
 */
@LookupArg(
    usage = "material:<id>",
    description = "Sets the material of the part.",
    example = "ecoitems:pickaxe_head material:iron",
    appliesTo = "Item parts"
)
@LookupArg(
    usage = "<slot>:<id>",
    description = "Sets the material of a slot. Use it once for each slot.",
    example = "ecoitems:modular_pickaxe head:iron handle:wood",
    appliesTo = "Modular items"
)
class MaterialArgParser(
    private val items: EcoItemService,
    private val materials: MaterialService,
    private val materialItems: MaterialItems
) : LookupArgParser {
    override fun parseArguments(args: Array<out String>, item: ItemStack): Predicate<ItemStack>? {
        val ecoItem = items.find(item.getPersistentData(ItemKeys.item, PersistentDataType.STRING))
            ?.takeIf { it.requestsMaterials(args) }
            ?: return null

        return builtWithMaterials(ecoItem, args)?.let { matching(built = it, item = item) } ?: Predicate { false }
    }

    private fun EcoItem.requestsMaterials(args: Array<out String>): Boolean {
        val requested = MaterialItems.materialArgs(args.toList()).keys
        return part != null && "material" in requested || modular?.run { slots.keys }.orEmpty().any { it in requested }
    }

    private fun matching(built: ItemStack, item: ItemStack): Predicate<ItemStack> {
        built.itemMeta?.let { from -> item.editItemMeta<ItemMeta> { copyMaterialData(from = from, to = it) } }

        val partMaterial = materials.getPartMaterial(built)
        val modularMaterials = materials.getModularMaterials(built)
        return Predicate { test ->
            materials.getPartMaterial(test) == partMaterial && materials.getModularMaterials(test) == modularMaterials
        }
    }

    override fun serializeBack(item: ItemStack): String? {
        val part = item.getPersistentData(ItemKeys.partMaterial, PersistentDataType.STRING)?.let { "material:$it" }
        val modular = item.getPersistentData(ItemKeys.modularMaterials, PersistentDataType.STRING)
            ?.run { replace(oldValue = "=", newValue = ":").replace(oldValue = ",", newValue = " ") }

        return part ?: modular
    }

    private fun builtWithMaterials(item: EcoItem, args: Array<out String>): ItemStack? =
        materialItems.withMaterialArgs(item.itemStack, args.toList())
            .takeIf { materials.getPartMaterial(it) != null || materials.getModularMaterials(it).isNotEmpty() }

    private fun copyMaterialData(from: ItemMeta, to: ItemMeta) {
        from.persistentDataContainer.copyTo(to.persistentDataContainer, true)

        if (Prerequisite.HAS_PAPER.isMet) {
            if (from.hasItemName()) {
                to.itemName(from.itemName())
            }
            to.lore(from.lore())
        } else {
            if (from.hasItemName()) {
                to.setItemName(from.itemName)
            }
            to.lore = from.lore
        }

        to.copyModelDataFrom(from)

        if (from is Damageable && to is Damageable && from.hasMaxDamage()) {
            to.setMaxDamage(from.maxDamage)
        }

        if (from.hasAttributeModifiers()) {
            to.attributeModifiers = from.attributeModifiers
        }

        if (from.hasTool()) {
            to.setTool(from.tool)
        }
    }
}
