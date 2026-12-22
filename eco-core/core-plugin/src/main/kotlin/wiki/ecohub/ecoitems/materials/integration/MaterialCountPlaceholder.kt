package wiki.ecohub.ecoitems.materials.integration

import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.ui.placeholder.PlaceholderContext
import wiki.ecohub.ui.placeholder.RegistrablePlaceholder
import wiki.ecohub.ecoitems.materials.service.MaterialService
import java.util.regex.Pattern

/**
 * %ecoitems_material_count_<material>%: how many slots of the modular item are made of that material.
 * Always 0 on the free version.
 */
class MaterialCountPlaceholder(
    private val plugin: EcoPlugin,
    private val materials: MaterialService,
    private val freeVersion: Boolean
) : RegistrablePlaceholder {
    private val pattern = Pattern.compile("material_count_[a-z0-9_]+")

    override fun getValue(args: String, context: PlaceholderContext): String {
        val materialId = args.removePrefix("material_count_")
        val stack = context.itemStack?.takeUnless { freeVersion }
        val count = stack?.let { item ->
            materials.getModularMaterials(item).values.count { it.getID() == materialId }
        }
        return (count ?: 0).toString()
    }

    override fun getPattern(): Pattern = pattern

    override fun getPlugin(): EcoPlugin = plugin
}
