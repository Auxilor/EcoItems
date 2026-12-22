package wiki.ecohub.ecoitems.materials.integration

import wiki.ecohub.ecoitems.items.service.EcoItem
import wiki.ecohub.ecoitems.materials.service.Material
import java.util.concurrent.ConcurrentHashMap
import org.bukkit.NamespacedKey
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.rules.condition.ConditionList
import wiki.ecohub.rules.effect.EffectList
import wiki.ecohub.rules.holder.Holder

/** One material in one slot of one modular item, active wherever that item is active. */
class MaterialHolder(
    override val id: NamespacedKey,
    val material: Material,
    val slotId: String,
    val item: EcoItem
) : Holder {
    override val effects: EffectList = material.effectsInSlot(slotId)

    override val conditions: ConditionList = material.conditions
}

/** One [MaterialHolder] per material, slot and item, built on first use and dropped on reload. */
class MaterialHolders(private val plugin: EcoPlugin) {
    private val holders = ConcurrentHashMap<String, MaterialHolder>()

    fun get(material: Material, slotId: String, item: EcoItem): MaterialHolder =
        holders.computeIfAbsent("${material.getID()}:$slotId:${item.id.key}") {
            MaterialHolder(
                plugin.createNamespacedKey("material_${material.getID()}_${slotId}_${item.id.key}"),
                material,
                slotId,
                item
            )
        }

    fun clear() {
        holders.clear()
    }
}
