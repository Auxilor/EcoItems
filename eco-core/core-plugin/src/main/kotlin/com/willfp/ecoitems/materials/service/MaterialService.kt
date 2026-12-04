package com.willfp.ecoitems.materials.service

import com.willfp.ecoitems.core.persistence.ItemKeys
import com.willfp.ecoitems.core.registry.ConfigDrivenRegistry
import com.willfp.ecoitems.items.service.EcoItem
import com.willfp.ecoitems.items.service.EcoItemService
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.game.item.withComponents

/** Material lookups, and the materials stored on part and modular item stacks. */
class MaterialService(
    private val materials: ConfigDrivenRegistry<Material>,
    private val items: EcoItemService,
    private val plugin: EcoPlugin
) {
    fun all(): Collection<Material> = materials.all()

    fun find(id: String?): Material? = materials.find(id)

    /** The first material whose items match [item]. */
    fun forItem(item: ItemStack?): Material? = all().firstOrNull { it.matches(item) }

    /** The material [stack] is made from, if it is a part. */
    fun partMaterial(stack: ItemStack): Material? =
        find(stack.itemMeta?.persistentDataContainer?.get(ItemKeys.partMaterial, PersistentDataType.STRING))

    /** The material in each slot of [stack], if it is a modular item. */
    fun modularMaterials(stack: ItemStack): Map<String, Material> =
        stack.itemMeta?.persistentDataContainer?.get(ItemKeys.modularMaterials, PersistentDataType.STRING)
            .orEmpty()
            .split(",")
            .mapNotNull { entry -> find(entry.substringAfter("="))?.let { entry.substringBefore("=") to it } }
            .toMap()

    /** The lowest tier a modular item mines at, whatever its materials, or null for its materials' tier. */
    fun minimumMiningTier(stack: ItemStack): String? =
        stack.itemMeta?.persistentDataContainer?.get(ItemKeys.minimumMiningTier, PersistentDataType.STRING)

    fun setMinimumMiningTier(stack: ItemStack, tier: String?) {
        stack.itemMeta = stack.itemMeta?.apply {
            if (tier == null) {
                persistentDataContainer.remove(ItemKeys.minimumMiningTier)
            } else {
                persistentDataContainer.set(ItemKeys.minimumMiningTier, PersistentDataType.STRING, tier)
            }
        }
    }

    /** A copy of [stack], a part, made from [material]. */
    fun madeFrom(stack: ItemStack, material: Material): ItemStack {
        val copy = stack.clone()
        setPartMaterial(copy, material)
        return withMaterials(copy)
    }

    /** A copy of [stack], a modular item, with these slot materials. */
    fun builtFrom(stack: ItemStack, materials: Map<String, Material>): ItemStack {
        val copy = stack.clone()
        setModularMaterials(copy, materials)
        return withMaterials(copy)
    }

    /** [fresh], made from the same materials as [source]. */
    fun withMaterialsOf(fresh: ItemStack, source: ItemStack): ItemStack {
        val copy = fresh.clone()
        partMaterial(source)?.let { setPartMaterial(copy, it) }
        modularMaterials(source).takeIf { it.isNotEmpty() }?.let { setModularMaterials(copy, it) }
        setMinimumMiningTier(copy, minimumMiningTier(source))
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
            partMaterial(stack),
            modularMaterials(stack),
            minimumMiningTier(stack)
        ) ?: return stack
        return withComponentsOf(stack, item, components)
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
            .mapNotNull { slotId -> find(pairs[slotId])?.let { slotId to it } }
            .toMap()

        return when {
            item?.part != null -> find(pairs["material"])?.let { madeFrom(stack, it) } ?: stack
            modular != null && slotMaterials.size == modular.slots.size -> builtFrom(stack, slotMaterials)
            else -> stack
        }
    }

    private fun setPartMaterial(stack: ItemStack, material: Material) {
        stack.itemMeta = stack.itemMeta?.apply {
            persistentDataContainer.set(ItemKeys.partMaterial, PersistentDataType.STRING, material.getID())
        }
    }

    private fun setModularMaterials(stack: ItemStack, materials: Map<String, Material>) {
        stack.itemMeta = stack.itemMeta?.apply {
            persistentDataContainer.set(
                ItemKeys.modularMaterials,
                PersistentDataType.STRING,
                materials.entries.joinToString(",") { "${it.key}=${it.value.getID()}" }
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
