package wiki.ecohub.ecoitems.items.service

import wiki.ecohub.ecoitems.api.item.EcoItem as ApiEcoItem
import wiki.ecohub.ecoitems.blocks.service.EcoBlock
import wiki.ecohub.ecoitems.crops.service.EcoCrop
import wiki.ecohub.ecoitems.furniture.service.Furniture
import wiki.ecohub.ecoitems.materials.service.ModularConfig
import wiki.ecohub.ecoitems.materials.service.PartConfig
import wiki.ecohub.ecoitems.rarity.service.Rarity
import org.bukkit.NamespacedKey
import org.bukkit.inventory.ItemStack
import wiki.ecohub.config.Config
import wiki.ecohub.core.registry.Registrable
import wiki.ecohub.game.block.Blocks
import wiki.ecohub.game.block.lookup.EmptyTestableBlock
import wiki.ecohub.game.item.Items
import wiki.ecohub.game.item.lookup.EmptyTestableItem
import wiki.ecohub.game.item.lookup.TestableItem
import wiki.ecohub.rules.condition.ConditionList
import wiki.ecohub.rules.effect.EffectList
import wiki.ecohub.rules.holder.Holder
import wiki.ecohub.rules.holder.slot.SlotType

/** One loaded item config: its effects, its settings and the item stack it builds. */
class EcoItem(
    override val id: NamespacedKey,
    val config: Config,
    override val effects: EffectList,
    override val conditions: ConditionList,
    val properties: EcoItemProperties,
    private val template: ItemStack
) : Holder, Registrable, ApiEcoItem {
    val block: EcoBlock?
        get() = properties.placement.block

    val furniture: Furniture?
        get() = properties.placement.furniture

    val crop: EcoCrop?
        get() = properties.placement.crop

    override val lore: List<String>
        get() = properties.lore

    override val displayName: String?
        get() = properties.displayName

    val slot: SlotType
        get() = properties.slot

    val keepsWhenBroken: Boolean
        get() = properties.keepsWhenBroken

    val fuelBurnTicks: Int?
        get() = properties.fuelBurnTicks

    val part: PartConfig?
        get() = properties.part

    val modular: ModularConfig?
        get() = properties.modular

    val excludeFromGui: Boolean
        get() = properties.excludeFromGui

    val excludeFromCommands: Boolean
        get() = properties.excludeFromCommands

    override val rarity: Rarity?
        get() = properties.rarity

    /** The items that repair this one at an anvil, resolved on first use so they can name other EcoItems. */
    val repairItems: List<TestableItem> by lazy {
        config.getStrings("repair-items")
            .map { Items.lookup(it) }
            .filterNot { it is EmptyTestableItem }
    }

    private val isPlacer: Boolean
        get() = block != null || furniture != null || crop != null

    /**
     * Whether the base item is another plugin's custom block, which that plugin would place from this item.
     * Resolved on first use, once the other plugins have registered their blocks.
     */
    val hasCustomBlockBase: Boolean by lazy {
        val base = config.getString("item.item")
            .split(" || ", " ? ")
            .firstOrNull { Items.lookup(it) !is EmptyTestableItem }
            .orEmpty()
            .trim()
            .substringBefore(" ")

        !isPlacer && base.contains(":") && Blocks.lookup(base) !is EmptyTestableBlock
    }

    /** A fresh copy of the item this config builds. */
    override val itemStack: ItemStack
        get() = template.clone()

    override fun getID(): String = id.key

    override fun equals(other: Any?): Boolean = other is EcoItem && other.id == id

    override fun hashCode(): Int = id.hashCode()

    override fun toString(): String = "EcoItem{$id}"
}
