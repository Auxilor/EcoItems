package wiki.ecohub.ecoitems.api.material

import org.bukkit.inventory.ItemStack

/** Looks up materials and the materials items are made from. */
interface MaterialsManager {
    /** Every loaded material. */
    fun getMaterials(): Collection<ItemMaterial>

    /** The material with this id; null when none is loaded. */
    fun getMaterial(id: String): ItemMaterial?

    /** The first material whose items match [item]. */
    fun getMaterial(item: ItemStack): ItemMaterial?

    /** The material [item] is made from, if it is a part. */
    fun getPartMaterial(item: ItemStack): ItemMaterial?

    /** The material in each slot of a modular [item], by slot id. */
    fun getModularMaterials(item: ItemStack): Map<String, ItemMaterial>

    /** The lowest mining tier [item] mines at, as stored by a raise_mining_tier effect. */
    fun getMiningTier(item: ItemStack): String?

    /** Stores the lowest mining tier on [item]; null clears it. Fires no event. */
    fun setMiningTier(item: ItemStack, tier: String?)

    /** A copy of part [item] made from [material], as `/ecoitems give <item> <material>` makes. */
    fun makeFrom(item: ItemStack, material: ItemMaterial): ItemStack

    /** A copy of modular [item] built from [materials] by slot id, as `/ecoitems give` with slot arguments makes. */
    fun buildFrom(item: ItemStack, materials: Map<String, ItemMaterial>): ItemStack
}
