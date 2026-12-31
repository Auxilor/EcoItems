package wiki.ecohub.ecoitems.materials.service

import wiki.ecohub.ecoitems.core.persistence.ItemKeys
import wiki.ecohub.ecoitems.items.service.EcoItem
import wiki.ecohub.ecoitems.items.service.EcoItemService
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.game.item.withComponents

/** Builds part and modular item stacks from their materials. */
class MaterialItems(
    private val materials: MaterialService,
    private val items: EcoItemService,
    private val plugin: EcoPlugin
) {
    /** A copy of [stack], a part, made from [material]. */
    fun madeFrom(stack: ItemStack, material: Material): ItemStack {
        val copy = stack.clone()
        setPartMaterial(copy, material)
        return withMaterials(copy)
    }

    /** A copy of [stack], a modular item, with these slot materials. */
    fun builtFrom(stack: ItemStack, slotMaterials: Map<String, Material>): ItemStack {
        val copy = stack.clone()
        setModularMaterials(copy, slotMaterials)
        return withMaterials(copy)
    }

    /** [fresh], made from the same materials as [source]. */
    fun withMaterialsOf(fresh: ItemStack, source: ItemStack): ItemStack {
        val copy = fresh.clone()
        materials.getPartMaterial(source)?.let { setPartMaterial(copy, it) }
        materials.getModularMaterials(source).takeIf { it.isNotEmpty() }?.let { setModularMaterials(copy, it) }
        materials.setMiningTier(copy, materials.getMiningTier(source))
        return withMaterials(copy)
    }

    /**
     * Rebuilds the parts of [stack] that come from its materials: name, lore, merged components and
     * model data. Only the materials are stored, so this is safe on any fresh copy of the item.
     */
    fun withMaterials(stack: ItemStack): ItemStack {
        val item = items.itemOf(stack) ?: return stack
        val components = MaterialComponents.componentsOf(
            item,
            materials.getPartMaterial(stack),
            materials.getModularMaterials(stack),
            materials.getMiningTier(stack)
        )
        return if (components == null) stack else withComponentsOf(stack, item, components)
    }

    /**
     * Applies `material:<id>` (parts) or `<slot>:<id>` (modular items) arguments, as given to
     * `/ecoitems give`. Unless every slot gets a known material, the item stays its plain base item.
     */
    fun withMaterialArgs(stack: ItemStack, args: List<String>): ItemStack {
        val item = items.itemOf(stack)
        val pairs = materialArgs(args)
        val modular = item?.modular
        val slotMaterials = modular?.run { slots.keys }.orEmpty()
            .mapNotNull { slotId -> materials.find(pairs[slotId])?.let { slotId to it } }
            .toMap()

        return when {
            item?.part != null -> materials.find(pairs["material"])?.let { madeFrom(stack, it) } ?: stack
            modular != null && slotMaterials.size == modular.slots.size -> builtFrom(stack, slotMaterials)
            else -> stack
        }
    }

    private fun setPartMaterial(stack: ItemStack, material: Material) {
        stack.itemMeta = stack.itemMeta?.apply {
            persistentDataContainer.set(ItemKeys.partMaterial, PersistentDataType.STRING, material.getID())
        }
    }

    private fun setModularMaterials(stack: ItemStack, slotMaterials: Map<String, Material>) {
        stack.itemMeta = stack.itemMeta?.apply {
            persistentDataContainer.set(
                ItemKeys.modularMaterials,
                PersistentDataType.STRING,
                slotMaterials.entries.joinToString(",") { "${it.key}=${it.value.getID()}" }
            )
        }
    }

    private fun withComponentsOf(stack: ItemStack, item: EcoItem, components: Map<String, Any?>): ItemStack {
        val result = stack.withComponents(components)
        for (error in result.errors) {
            plugin.logger.warning("Invalid material component on item ${item.id.key}: $error")
        }
        return result.item
    }

    companion object {
        /** The `material:<id>` and `<slot>:<id>` pairs in lookup or command arguments. */
        fun materialArgs(args: List<String>): Map<String, String> =
            args.filter { ":" in it }.associate { it.substringBefore(":") to it.substringAfter(":") }
    }
}
