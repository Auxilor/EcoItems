package wiki.ecohub.ecoitems.materials.service

import wiki.ecohub.ecoitems.items.service.EcoItem
import wiki.ecohub.ecoitems.items.service.EcoItemService
import org.bukkit.inventory.ItemStack

/** The result of replacing one part of a modular item, and the part given back if any. */
data class PartSwap(
    val result: ItemStack,
    val returnedPart: ItemStack?,
    val cost: Int
)

/** Making parts, putting modular items together and swapping their parts. */
class ModularItemService(
    private val items: EcoItemService,
    private val materials: MaterialService
) {
    /**
     * The part item for a shape, used for textures and to give back a swapped-out part: the item whose
     * ID is the shape if it is a part of that shape, otherwise the first part item with the shape.
     */
    fun partItemForShape(shape: String): EcoItem? = items.find(shape)?.takeIf { it.part?.shape == shape }
        ?: items.all().firstOrNull { it.part?.shape == shape }

    /** A fresh part item of [item] made from [material]. */
    fun partOf(item: EcoItem, material: Material): ItemStack = materials.makeFrom(item.itemStack, material)

    /** [result] made from the material of [addition], or null if it isn't a material or there's too little. */
    fun partResult(result: ItemStack, part: PartConfig, addition: ItemStack?): ItemStack? =
        addition?.let { materials.getMaterial(it) }
            ?.takeIf { addition.amount >= part.cost }
            ?.let { materials.makeFrom(result, it) }

    /** [item] with the first slot of [part]'s shape replaced by its material, or null if nothing changes. */
    fun swap(item: ItemStack, part: ItemStack?): PartSwap? {
        val modular = items.itemOf(item)?.modular?.takeIf { it.isSwappable }
        val shape = items.itemOf(part)?.part?.shape
        val newMaterial = part?.let { materials.getPartMaterial(it) }

        if (modular == null || shape == null || newMaterial == null) {
            return null
        }

        val current = materials.getModularMaterials(item)
        val slotId = modular.slots.entries
            .firstOrNull { (slotId, slotShape) -> slotShape == shape && current[slotId] != newMaterial }
            ?.key

        return slotId?.let { swappedSlot ->
            PartSwap(
                result = materials.buildFrom(item, current + (swappedSlot to newMaterial)).singleCopy(),
                returnedPart = returnedPart(modular, shape, current[swappedSlot]),
                cost = modular.swapCost
            )
        }
    }

    /**
     * [result] built from the parts in [matrix], each slot taking the first part with its shape.
     *
     * A result that already has every material, as set in its recipe, stays as it is.
     */
    fun assembledFrom(result: ItemStack, matrix: Array<ItemStack?>): ItemStack? {
        val modular = items.itemOf(result)?.modular
        return when {
            modular == null -> null
            materials.getModularMaterials(result).keys.containsAll(modular.slots.keys) -> result
            else -> builtFromParts(result, modular, matrix)
        }
    }

    private fun builtFromParts(result: ItemStack, modular: ModularConfig, matrix: Array<ItemStack?>): ItemStack? {
        val parts = matrix.filterNotNull().filter { items.itemOf(it)?.part != null }.toMutableList()

        val slotMaterials = modular.slots.mapNotNull { (slotId, shape) ->
            parts.firstOrNull { items.itemOf(it)?.part?.shape == shape }
                ?.also { parts.remove(it) }
                ?.let { materials.getPartMaterial(it) }
                ?.let { slotId to it }
        }.toMap()

        return if (slotMaterials.size == modular.slots.size) materials.buildFrom(result, slotMaterials) else null
    }

    private fun returnedPart(modular: ModularConfig, shape: String, material: Material?): ItemStack? {
        val partItem = partItemForShape(shape)
        return if (modular.returnsSwappedPart && material != null && partItem != null) {
            partOf(partItem, material)
        } else {
            null
        }
    }

    private fun ItemStack.singleCopy(): ItemStack = clone().apply { amount = 1 }
}
