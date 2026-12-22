package wiki.ecohub.ecoitems.migration.service

import java.io.File
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.file.YamlConfiguration
import java.util.concurrent.ConcurrentHashMap
import wiki.ecohub.core.plugin.EcoPlugin

private val CAMEL_HUMP = Regex("([a-z])([A-Z])")
private val HANDLED_BEHAVIOURS = setOf("block", "furniture", "furniture_sit")

private fun enchantmentsOf(enchants: List<String>): Map<String, Int> = enchants.mapNotNull { raw ->
    val split = raw.split(":")
    val key = split.dropLast(1).joinToString(":").lowercase()
    split.lastOrNull()?.toIntOrNull()?.let { level -> (if (":" in key) key else "minecraft:$key") to level }
}.toMap()

private fun attributeModifiersOf(slots: ConfigurationSection): List<Map<String, Any>> =
    slots.getKeys(false).flatMap { slot ->
    slots.getConfigurationSection(slot)?.let { attributeModifiersOf(slot, it) }.orEmpty()
    }

private fun attributeModifiersOf(slot: String, attributes: ConfigurationSection): List<Map<String, Any>> =
    attributes.getKeys(false).map { attribute ->
            val snake = attribute.replace(CAMEL_HUMP) { match ->
                "${match.groupValues[1]}_${match.groupValues[2].lowercase()}"
            }.lowercase()
            mapOf(
                "id" to "ecoitems:${slot}_$snake",
                "type" to "minecraft:$snake",
                "amount" to attributes.getDouble(attribute),
                "operation" to "add_value",
                "slot" to slot.lowercase()
            )
    }

/**
 * Imports an ItemsAdder setup: contents/<pack>/ config ymls, the storage
 * caches (for stable block-state ids), and the per-namespace assets. IA
 * assets keep their own namespaces, so texture/model refs inside copied
 * model jsons stay valid.
 *
 * In `convertItem`: Block/furniture behaviours live under behaviours: (modern IA) or
 * specific_properties: (legacy) - accept either regardless of which
 * top-level section exists.
 *
 * In `convertItem`: A custom block renders as its generated block model, so its textures
 * belong on block.*, not as a flat item texture. Everything else (plain
 * items, furniture) keeps the item-level texture/model.
 *
 * `loadCache`: IA storage caches: maps of "namespace:item" -> state id.
 *
 * `copyAssets`: IA assets live per-pack in several possible layouts; copy them all into
 * pack/assets/<namespace>/ keeping the IA namespace.
 *
 * In `copyAssets`: Fully vanilla-structured variants copy as-is.
 */
class ItemsAdderMigration(private val plugin: EcoPlugin) {
    private val result = MigrationResult(plugin)
    private val source = resolveRoot(
        plugin,
        plugin.dataFolder.resolve("migrations/ItemsAdder"),
        "contents", "storage"
    )
    private val usedIds = ConcurrentHashMap.newKeySet<String>()
    private val recipes = ItemsAdderRecipes(result)

    private val noteIds = loadCache("real_blocks_note_ids_cache.yml")
    private val wireIds = loadCache("real_wire_ids_cache.yml")
    private val blocks = ItemsAdderBlocks(result, noteIds, wireIds)
    private val furniture = ItemsAdderFurniture(result)

    /**
     * Recipes first: they sit in their own section keyed by the item they make,
     * which needn't be in the same file as that item.
     */
    fun run(): MigrationResult {
        val contents = source.resolve("contents")
        if (!contents.isDirectory) {
            result.warn("migrations/ItemsAdder/contents not found - copy the ItemsAdder folder contents in first")
            return result
        }

        val packs = contents.listFiles().orEmpty().filter { it.isDirectory }

        for (pack in packs) {
            for (file in pack.walkTopDown().filter { it.extension == "yml" }) {
                YamlConfiguration.loadConfiguration(file)
                    .getConfigurationSection("recipes")
                    ?.let { recipes.load(it) }
            }
        }

        recipes.finish()

        for (pack in packs) {
            for (file in pack.walkTopDown().filter { it.extension == "yml" }) {
                val yaml = YamlConfiguration.loadConfiguration(file)
                val items = yaml.getConfigurationSection("items") ?: continue
                val namespace = yaml.getString("info.namespace") ?: pack.name

                for (id in items.getKeys(false)) {
                    items.getConfigurationSection(id)?.let { convertItem(namespace, id, it) }
                }
            }

            copyAssets(pack)
        }

        return result
    }

    private fun loadCache(name: String): Map<String, Int> {
        val file = source.resolve("storage/$name")
        if (!file.exists()) return emptyMap()

        val yaml = YamlConfiguration.loadConfiguration(file)
        return yaml.getKeys(true)
            .filter { !yaml.isConfigurationSection(it) }
            .associate { it.replace(oldValue = ".", newValue = ":") to yaml.getInt(it) }
    }

    private fun convertItem(namespace: String, rawId: String, section: ConfigurationSection) {
        val id = if (usedIds.add(rawId)) {
            rawId
        } else {
            "${namespace}_$rawId".also { result.warn("Duplicate item id $rawId - imported as $it") }
                .takeIf { usedIds.add(it) }
        }

        if (id != null) {
            convertItem(IaItem(namespace, rawId, id), section)
        }
    }

    private fun convertItem(item: IaItem, section: ConfigurationSection) {
        val (namespace, rawId, id) = item
        val out = YamlConfiguration()

        val resource = section.getConfigurationSection("resource")
        out["item.item"] = (resource?.getString("material") ?: "PAPER").lowercase()

        (section.getString("display_name") ?: section.getString("name"))?.let {
            out["item.name"] = it
        }
        if (section.isList("lore")) {
            out["item.lore"] = section.getStringList("lore")
        }

        recipes[rawId]?.let { recipe ->
            for ((key, value) in recipe) {
                out["item.recipes.$key"] = value
            }
            result.recipes++
        }

        convertComponents(id, section, out)

        val behaviours = section.getConfigurationSection("behaviours")
        val blockConfig = behaviours?.getConfigurationSection("block")
            ?: section.getConfigurationSection("specific_properties.block")
        val furnitureConfig = behaviours?.getConfigurationSection("furniture")
            ?: section.getConfigurationSection("specific_properties.furniture")
        val sitConfig = behaviours?.getConfigurationSection("furniture_sit")
            ?: section.getConfigurationSection("specific_properties.furniture_sit")

        val madeBlock = blockConfig != null && blocks.convertBlock(item, blockConfig, resource, out)
        if (!madeBlock) {
            applyItemResource(namespace, resource, out)
        }

        furnitureConfig?.let { furniture.convertFurniture(id = id, furniture = it, sit = sitConfig, out = out) }

        warnUnsupported(id, section, behaviours)

        out["effects"] = emptyList<String>()
        out["conditions"] = emptyList<String>()

        val file = plugin.dataFolder.resolve("items/imported/itemsadder/$id.yml")
        if (writeConverted(result, file, out)) {
            result.items++
        }
    }

    private fun warnUnsupported(id: String, section: ConfigurationSection, behaviours: ConfigurationSection?) {
        for (unsupported in behaviours?.getKeys(false).orEmpty()) {
            if (unsupported !in HANDLED_BEHAVIOURS) {
                result.warn("Item $id: behaviour '$unsupported' is not supported and was skipped")
            }
        }

        if (section.contains("events")) {
            result.warn("Item $id: IA events/actions are not converted - rebuild them as libreforge effects")
        }
    }

    private fun convertComponents(id: String, section: ConfigurationSection, out: YamlConfiguration) {
        val components = mutableMapOf<String, Any>()

        val enchants = section.getStringList("enchants")
        if (enchants.isNotEmpty()) {
            components["minecraft:enchantments"] = enchantmentsOf(enchants)
        }

        if (section.contains("durability.max_durability")) {
            components["minecraft:max_damage"] = section.getInt("durability.max_durability")
        }
        if (section.getBoolean("durability.unbreakable")) {
            components["minecraft:unbreakable"] = emptyMap<String, Any>()
        }
        if (section.contains("max_stack_size")) {
            components["minecraft:max_stack_size"] = section.getInt("max_stack_size")
        }

        val modifiers = section.getConfigurationSection("attribute_modifiers")?.let { attributeModifiersOf(it) }
        if (!modifiers.isNullOrEmpty()) {
            components["minecraft:attribute_modifiers"] = modifiers
        }

        if (section.contains("item_flags")) {
            result.warn("Item $id: item_flags are not converted")
        }

        for ((key, value) in components) {
            out["item.components.$key"] = value
        }
    }

    private fun copyAssets(pack: File) {
        val namespace = pack.walkTopDown()
            .filter { it.extension == "yml" }
            .mapNotNull { YamlConfiguration.loadConfiguration(it).getString("info.namespace") }
            .firstOrNull()
            ?: pack.name

        val target = plugin.dataFolder.resolve("pack/assets/$namespace")

        for (root in listOf("textures", "models", "sounds", "font")) {
            result.assets += copyTree(from = pack.resolve(root), to = target.resolve(root))
            result.assets += copyTree(from = pack.resolve("resourcepack/$root"), to = target.resolve(root))
            result.assets += copyTree(from = pack.resolve("resourcepack/$namespace/$root"), to = target.resolve(root))
        }
        result.assets += copyTree(from = pack.resolve("assets"), to = plugin.dataFolder.resolve("pack/assets"))
        result.assets += copyTree(
            from = pack.resolve("resourcepack/assets"),
            to = plugin.dataFolder.resolve("pack/assets")
        )
    }
}
