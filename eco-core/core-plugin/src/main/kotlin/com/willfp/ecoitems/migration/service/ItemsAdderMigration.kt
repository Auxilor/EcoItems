package com.willfp.ecoitems.migration.service

import java.io.File
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.file.YamlConfiguration
import wiki.ecohub.core.plugin.EcoPlugin

/**
 * Imports an ItemsAdder setup: contents/<pack>/ config ymls, the storage
 * caches (for stable block-state ids), and the per-namespace assets. IA
 * assets keep their own namespaces, so texture/model refs inside copied
 * model jsons stay valid.
 */
class ItemsAdderMigration(private val plugin: EcoPlugin) {
    private val result = MigrationResult(plugin)
    private val source = resolveRoot(
        plugin,
        plugin.dataFolder.resolve("migrations/ItemsAdder"),
        "contents", "storage"
    )
    private val usedIds = mutableSetOf<String>()
    private val recipes = ItemsAdderRecipes(result)

    private val noteIds = loadCache("real_blocks_note_ids_cache.yml")
    private val wireIds = loadCache("real_wire_ids_cache.yml")
    private val blocks = ItemsAdderBlocks(result, noteIds, wireIds)
    private val furniture = ItemsAdderFurniture(result)

    fun run(): MigrationResult {
        val contents = source.resolve("contents")
        if (!contents.isDirectory) {
            result.warn("migrations/ItemsAdder/contents not found - copy the ItemsAdder folder contents in first")
            return result
        }

        val packs = contents.listFiles().orEmpty().filter { it.isDirectory }

        // Recipes first: they sit in their own section keyed by the item they make,
        // which needn't be in the same file as that item.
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

    /** IA storage caches: maps of "namespace:item" -> state id. */
    private fun loadCache(name: String): Map<String, Int> {
        val file = source.resolve("storage/$name")
        if (!file.exists()) return emptyMap()

        val yaml = YamlConfiguration.loadConfiguration(file)
        return yaml.getKeys(true)
            .filter { !yaml.isConfigurationSection(it) }
            .associate { it.replace(".", ":") to yaml.getInt(it) }
    }

    private fun convertItem(namespace: String, rawId: String, section: ConfigurationSection) {
        var id = rawId
        if (!usedIds.add(id)) {
            id = "${namespace}_$rawId"
            result.warn("Duplicate item id $rawId - imported as $id")
            if (!usedIds.add(id)) return
        }

        val out = YamlConfiguration()

        val resource = section.getConfigurationSection("resource")
        out.set("item.item", (resource?.getString("material") ?: "PAPER").lowercase())

        (section.getString("display_name") ?: section.getString("name"))?.let {
            out.set("item.name", it)
        }
        if (section.isList("lore")) out.set("item.lore", section.getStringList("lore"))

        recipes[rawId]?.let { recipe ->
            for ((key, value) in recipe) {
                out.set("item.recipes.$key", value)
            }
            result.recipes++
        }

        convertComponents(id, section, out)

        // Block/furniture behaviours live under behaviours: (modern IA) or
        // specific_properties: (legacy) - accept either regardless of which
        // top-level section exists.
        val behaviours = section.getConfigurationSection("behaviours")
        val blockConfig = behaviours?.getConfigurationSection("block")
            ?: section.getConfigurationSection("specific_properties.block")
        val furnitureConfig = behaviours?.getConfigurationSection("furniture")
            ?: section.getConfigurationSection("specific_properties.furniture")
        val sitConfig = behaviours?.getConfigurationSection("furniture_sit")
            ?: section.getConfigurationSection("specific_properties.furniture_sit")

        // A custom block renders as its generated block model, so its textures
        // belong on block.*, not as a flat item texture. Everything else (plain
        // items, furniture) keeps the item-level texture/model.
        val madeBlock = blockConfig != null && blocks.convertBlock(namespace, rawId, id, blockConfig, resource, out)
        if (!madeBlock) {
            applyItemResource(namespace, resource, out)
        }

        furnitureConfig?.let { furniture.convertFurniture(id, it, sitConfig, out) }

        behaviours?.getKeys(false)?.forEach { unsupported ->
            if (unsupported !in setOf("block", "furniture", "furniture_sit")) {
                result.warn("Item $id: behaviour '$unsupported' is not supported and was skipped")
            }
        }

        if (section.contains("events")) {
            result.warn("Item $id: IA events/actions are not converted - rebuild them as libreforge effects")
        }

        out.set("effects", emptyList<String>())
        out.set("conditions", emptyList<String>())

        val file = plugin.dataFolder.resolve("items/imported/itemsadder/$id.yml")
        if (writeConverted(result, file, out)) {
            result.items++
        }
    }

    private fun convertComponents(id: String, section: ConfigurationSection, out: YamlConfiguration) {
        val components = mutableMapOf<String, Any>()

        val enchants = section.getStringList("enchants")
        if (enchants.isNotEmpty()) {
            components["minecraft:enchantments"] = enchants.mapNotNull { raw ->
                val split = raw.split(":")
                val level = split.lastOrNull()?.toIntOrNull() ?: return@mapNotNull null
                val key = split.dropLast(1).joinToString(":").lowercase()
                (if (":" in key) key else "minecraft:$key") to level
            }.toMap()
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

        section.getConfigurationSection("attribute_modifiers")?.let { slots ->
            val list = mutableListOf<Map<String, Any>>()
            for (slot in slots.getKeys(false)) {
                val attributes = slots.getConfigurationSection(slot) ?: continue
                for (attribute in attributes.getKeys(false)) {
                    val snake = attribute.replace(Regex("([a-z])([A-Z])")) {
                        "${it.groupValues[1]}_${it.groupValues[2].lowercase()}"
                    }.lowercase()
                    list += mapOf(
                        "id" to "ecoitems:${slot}_$snake",
                        "type" to "minecraft:$snake",
                        "amount" to attributes.getDouble(attribute),
                        "operation" to "add_value",
                        "slot" to slot.lowercase()
                    )
                }
            }
            if (list.isNotEmpty()) components["minecraft:attribute_modifiers"] = list
        }

        if (section.contains("item_flags")) {
            result.warn("Item $id: item_flags are not converted")
        }

        for ((key, value) in components) {
            out.set("item.components.$key", value)
        }
    }

    /**
     * IA assets live per-pack in several possible layouts; copy them all into
     * pack/assets/<namespace>/ keeping the IA namespace.
     */
    private fun copyAssets(pack: File) {
        val namespace = pack.walkTopDown()
            .filter { it.extension == "yml" }
            .mapNotNull { YamlConfiguration.loadConfiguration(it).getString("info.namespace") }
            .firstOrNull() ?: pack.name

        val target = plugin.dataFolder.resolve("pack/assets/$namespace")

        for (root in listOf("textures", "models", "sounds", "font")) {
            result.assets += copyTree(pack.resolve(root), target.resolve(root))
            result.assets += copyTree(pack.resolve("resourcepack/$root"), target.resolve(root))
            result.assets += copyTree(pack.resolve("resourcepack/$namespace/$root"), target.resolve(root))
        }
        // Fully vanilla-structured variants copy as-is.
        result.assets += copyTree(pack.resolve("assets"), plugin.dataFolder.resolve("pack/assets"))
        result.assets += copyTree(pack.resolve("resourcepack/assets"), plugin.dataFolder.resolve("pack/assets"))

    }
}
