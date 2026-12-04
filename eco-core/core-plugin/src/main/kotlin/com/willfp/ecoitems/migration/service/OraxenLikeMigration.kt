package com.willfp.ecoitems.migration.service

import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.file.YamlConfiguration
import wiki.ecohub.core.plugin.EcoPlugin

enum class Dialect(val folder: String, val itemRef: String) {
    ORAXEN("Oraxen", "oraxen_item"),
    NEXO("Nexo", "nexo_item")
}

/**
 * Imports an Oraxen or Nexo setup. Nexo is an Oraxen fork, so the shapes are
 * shared; the dialect handles the renamed keys and Nexo's renumbered block
 * variations (which get translated through the blockstate into ours, keeping
 * already-placed world blocks working).
 */
class OraxenLikeMigration(
    private val plugin: EcoPlugin,
    private val dialect: Dialect
) {
    private val result = MigrationResult(plugin)
    private val source = resolveRoot(
        plugin,
        plugin.dataFolder.resolve("migrations/${dialect.folder}"),
        "items", "pack", "glyphs"
    )
    private val itemIds = mutableSetOf<String>()
    private val equipmentAssets = mutableSetOf<String>()
    private val session = OraxenSession(plugin, dialect, result, source, equipmentAssets)
    private val blocks = OraxenBlocks(session)
    private val furniture = OraxenFurniture(session)
    private val recipes = OraxenRecipes(session)
    private val glyphsAndSounds = OraxenGlyphsAndSounds(session)
    private val packCopy = OraxenPackCopy(session)

    fun run(): MigrationResult {
        val items = loadItems()
        itemIds.addAll(items.keys)

        val recipes = recipes.loadRecipes()

        for ((id, section) in items) {
            convertItem(id, section, recipes[id])
        }

        glyphsAndSounds.convertGlyphs()
        glyphsAndSounds.convertSounds()
        packCopy.copyPack()

        return result
    }


    /** All item sections across the items folder, with template inheritance applied. */
    private fun loadItems(): Map<String, ConfigurationSection> {
        val raw = mutableMapOf<String, ConfigurationSection>()
        for (file in source.resolve("items").walkTopDown().filter { it.extension == "yml" }) {
            val yaml = YamlConfiguration.loadConfiguration(file)
            for (id in yaml.getKeys(false)) {
                yaml.getConfigurationSection(id)?.let { raw[id] = it }
            }
        }

        val resolved = mutableMapOf<String, ConfigurationSection>()
        for ((id, section) in raw) {
            if (section.getBoolean("template")) {
                continue
            }

            val templateId = section.getString("template")
            val template = templateId?.let { raw[it] }
            if (templateId != null && template == null) {
                result.warn("Item $id references missing template '$templateId'")
            }

            resolved[id] = if (template != null) merged(template, section) else section
        }

        return resolved
    }

    private fun merged(base: ConfigurationSection, over: ConfigurationSection): ConfigurationSection {
        val out = YamlConfiguration()
        for (key in base.getKeys(true)) {
            if (!base.isConfigurationSection(key)) out.set(key, base.get(key))
        }
        for (key in over.getKeys(true)) {
            if (!over.isConfigurationSection(key)) out.set(key, over.get(key))
        }
        return out
    }

    private fun convertItem(id: String, section: ConfigurationSection, recipe: Map<String, Any>?) {
        val out = YamlConfiguration()

        out.set("item.item", (section.getString("material") ?: "PAPER").lowercase())

        (section.getString("itemname") ?: section.getString("displayname"))?.let {
            out.set("item.name", it)
        }
        if (section.isList("lore")) {
            out.set("item.lore", section.getStringList("lore"))
        }

        convertPack(id, section.getConfigurationSection("Pack"), out)
        convertComponents(id, section, out)

        recipe?.let {
            for ((key, value) in it) {
                out.set("item.recipes.$key", value)
            }
            result.recipes++
        }

        section.getConfigurationSection("Mechanics")?.let { mechanics ->
            for (mechanic in mechanics.getKeys(false)) {
                val config = mechanics.getConfigurationSection(mechanic) ?: continue
                when (mechanic) {
                    "noteblock", "stringblock", "chorusblock", "block", "custom_block" ->
                        blocks.convertBlock(id, mechanic, config, section.getConfigurationSection("Pack"), out)

                    "furniture" -> furniture.convertFurniture(id, config, section.getConfigurationSection("Pack"), out)

                    else -> result.warn("Item $id: mechanic '$mechanic' is not supported and was skipped")
                }
            }
        }

        out.set("effects", emptyList<String>())
        out.set("conditions", emptyList<String>())

        val file = plugin.dataFolder.resolve("items/imported/${dialect.folder.lowercase()}/$id.yml")
        if (writeConverted(result, file, out)) {
            result.items++
        }
    }

    private fun convertPack(id: String, pack: ConfigurationSection?, out: YamlConfiguration) {
        if (pack == null) return

        val model = pack.getString("model")
        if (!model.isNullOrEmpty()) {
            out.set("item.model", assetRef(model))
        } else if (pack.isConfigurationSection("textures")) {
            // Map-form textures belong to a block model; convertBlock picks
            // them up. Non-block items fall back to the first entry.
            val map = pack.getConfigurationSection("textures")!!
            map.getKeys(false).firstOrNull()?.let { key ->
                out.set("item.texture", assetRef(map.getString(key)!!))
            }
        } else {
            textureList(pack, "textures", "texture").firstOrNull()?.let {
                out.set("item.texture", assetRef(it))
            }
            pack.getString("parent_model")?.takeIf { it.startsWith("item/") }?.let {
                out.set("item.texture-parent", it.removePrefix("item/"))
            }
        }

        // State models map 1:1 onto our convenience keys.
        for (state in listOf("pulling", "charged", "firework", "blocking", "cast", "damaged")) {
            for (kind in listOf("model", "texture", "models", "textures")) {
                val key = "${state}_$kind"
                if (!pack.contains(key)) continue
                val ours = "item.$state-$kind"
                if (pack.isList(key)) {
                    out.set(ours, pack.getStringList(key).map { assetRef(it) })
                } else {
                    pack.getString(key)?.let { out.set(ours, assetRef(it)) }
                }
            }
        }
    }

    private fun convertComponents(id: String, section: ConfigurationSection, out: YamlConfiguration) {
        val components = mutableMapOf<String, Any>()

        section.getConfigurationSection("Enchantments")?.let { enchants ->
            components["minecraft:enchantments"] = enchants.getKeys(false).associate { key ->
                (if (":" in key) key else "minecraft:$key") to enchants.getInt(key)
            }
        }

        if (section.getBoolean("unbreakable")) {
            components["minecraft:unbreakable"] = emptyMap<String, Any>()
        }

        // Leather-dye tint (LEATHER_* base + "color"); without it the tinted
        // model renders white.
        section.getString("color")?.let { raw ->
            val rgb = parseDyeColor(raw)
            if (rgb != null) {
                components["minecraft:dyed_color"] = rgb
            } else {
                result.warn("Item $id: couldn't parse color '$raw' - dye tint not converted")
            }
        }

        section.getConfigurationSection("Components")?.let { comps ->
            for (key in comps.getKeys(false)) {
                val value = plain(comps.get(key)) ?: continue
                when (key) {
                    "durability" -> components["minecraft:max_damage"] =
                        (value as? Map<*, *>)?.get("value") ?: value

                    "fire_resistant" -> components["minecraft:damage_resistant"] =
                        mapOf("types" to "#minecraft:is_fire")

                    // Oraxen wraps the song key in a map; vanilla wants the string.
                    "jukebox_playable" -> components["minecraft:jukebox_playable"] =
                        (value as? Map<*, *>)?.get("song_key") ?: value

                    // Enum-style slot names (LEGS) and the legacy model key
                    // don't parse as the vanilla component.
                    "equippable" -> components["minecraft:equippable"] =
                        (value as? Map<*, *>)?.entries?.associate { (k, v) ->
                            val name = if (k == "model" && "asset_id" !in value) "asset_id" else k.toString()
                            if (name == "asset_id" && ":" in v.toString()) {
                                equipmentAssets += v.toString()
                            }
                            name to if (name == "slot") v.toString().lowercase() else v
                        } ?: value

                    else -> components[if (":" in key) key else "minecraft:$key"] = value
                }
            }
        }

        section.getConfigurationSection("AttributeModifiers")?.let { attributes ->
            val list = attributes.getKeys(false).mapNotNull { name ->
                val attr = attributes.getConfigurationSection(name) ?: return@mapNotNull null
                val type = attr.getString("attribute") ?: return@mapNotNull null
                mapOf(
                    "id" to "ecoitems:$name",
                    "type" to "minecraft:" + type.lowercase().removePrefix("generic_"),
                    "amount" to attr.getDouble("amount"),
                    "operation" to (attr.getString("operation") ?: "ADD_NUMBER").lowercase(),
                    "slot" to (attr.getString("slot") ?: "any").lowercase()
                )
            }
            if (list.isNotEmpty()) {
                components["minecraft:attribute_modifiers"] = list
            }
        }
        if (section.isList("AttributeModifiers")) {
            result.warn("Item $id: legacy list-style AttributeModifiers are not converted")
        }

        if (section.contains("ItemFlags")) {
            result.warn("Item $id: ItemFlags are not converted (use minecraft:tooltip_display components)")
        }
        if (section.contains("PotionEffects")) {
            result.warn("Item $id: PotionEffects are not converted")
        }

        for ((key, value) in components) {
            out.set("item.components.$key", value)
        }
    }

}
