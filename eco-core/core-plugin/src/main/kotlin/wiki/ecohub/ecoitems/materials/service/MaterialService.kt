package wiki.ecohub.ecoitems.materials.service

import wiki.ecohub.ecoitems.api.material.ItemMaterial
import wiki.ecohub.ecoitems.api.material.MaterialsManager
import wiki.ecohub.ecoitems.core.persistence.ItemKeys
import wiki.ecohub.ecoitems.core.registry.ConfigDrivenRegistry
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType

/** Material lookups, and the materials stored on part and modular item stacks. */
class MaterialService(
    private val materials: ConfigDrivenRegistry<Material>,
    private val builder: () -> MaterialItems
) : MaterialsManager {
    fun find(id: String?): Material? = materials.find(id)

    override fun getMaterials(): Collection<Material> = materials.all()

    override fun getMaterial(id: String): Material? = find(id)

    override fun getMaterial(item: ItemStack): Material? = getMaterials().firstOrNull { it.matches(item) }

    override fun getPartMaterial(item: ItemStack): Material? =
        find(item.itemMeta?.run { persistentDataContainer.get(ItemKeys.partMaterial, PersistentDataType.STRING) })

    override fun getModularMaterials(item: ItemStack): Map<String, Material> =
        item.itemMeta?.run { persistentDataContainer.get(ItemKeys.modularMaterials, PersistentDataType.STRING) }
            .orEmpty()
            .split(",")
            .mapNotNull { entry -> find(entry.substringAfter("="))?.let { entry.substringBefore("=") to it } }
            .toMap()

    override fun getMiningTier(item: ItemStack): String? =
        item.itemMeta?.run { persistentDataContainer.get(ItemKeys.minimumMiningTier, PersistentDataType.STRING) }

    override fun setMiningTier(item: ItemStack, tier: String?) {
        item.itemMeta = item.itemMeta?.apply {
            if (tier == null) {
                persistentDataContainer.remove(ItemKeys.minimumMiningTier)
            } else {
                persistentDataContainer.set(ItemKeys.minimumMiningTier, PersistentDataType.STRING, tier)
            }
        }
    }

    override fun makeFrom(item: ItemStack, material: ItemMaterial): ItemStack =
        find(material.id)?.let { builder().madeFrom(item, it) } ?: item.clone()

    override fun buildFrom(item: ItemStack, materials: Map<String, ItemMaterial>): ItemStack =
        builder().builtFrom(
            item,
            materials.mapNotNull { (slot, material) -> find(material.id)?.let { slot to it } }.toMap()
        )
}
