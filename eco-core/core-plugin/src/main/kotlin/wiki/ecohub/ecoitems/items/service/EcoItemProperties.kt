package wiki.ecohub.ecoitems.items.service

import wiki.ecohub.ecoitems.blocks.service.EcoBlock
import wiki.ecohub.ecoitems.crops.service.EcoCrop
import wiki.ecohub.ecoitems.furniture.service.Furniture
import wiki.ecohub.ecoitems.materials.service.ModularConfig
import wiki.ecohub.ecoitems.materials.service.PartConfig
import wiki.ecohub.ecoitems.rarity.service.Rarity
import wiki.ecohub.rules.holder.slot.SlotType

/** What an EcoItem places when used on a block: at most one of these is set per item, except crop seeds. */
data class ItemPlacement(
    /** The custom block this item places, if it has a block: section. */
    val block: EcoBlock?,
    /** The furniture this item places, if it has a furniture: section. */
    val furniture: Furniture?,
    /** The crop this item plants, if it has a crop: section (the item is the seed). */
    val crop: EcoCrop?
)

/** The settings read from an item's config, other than its item stack and effects. */
data class EcoItemProperties(
    val placement: ItemPlacement,
    val lore: List<String>,
    val displayName: String?,
    val slot: SlotType,
    /** Whether the item stops at its last point of durability and stays broken until repaired. */
    val keepsWhenBroken: Boolean,
    /**
     * Burn time override when used as furnace fuel. The base item must be a
     * vanilla fuel (furnaces only consume those); 0 blocks burning entirely.
     */
    val fuelBurnTicks: Int?,
    /** The part this item is, if it has a part: section. Its material is stored on each stack. */
    val part: PartConfig?,
    /** The modular item this is, if it has a modular: section. Built from parts, one material per slot. */
    val modular: ModularConfig?,
    /** Hidden from the /ecoitems gui browser. */
    val excludeFromGui: Boolean,
    /** Hidden from command tab-completion (the exact id still works). */
    val excludeFromCommands: Boolean,
    val rarity: Rarity?
)
