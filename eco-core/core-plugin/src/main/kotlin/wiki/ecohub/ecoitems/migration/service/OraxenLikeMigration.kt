package wiki.ecohub.ecoitems.migration.service

import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.file.YamlConfiguration
import java.util.concurrent.ConcurrentHashMap
import wiki.ecohub.core.plugin.EcoPlugin

/** The vanilla name of a Bukkit attribute operation; vanilla names stay as they are. */
private fun vanillaOperation(operation: String): String =
    when (val name = operation.lowercase()) {
        "add_number" -> "add_value"
        "add_scalar" -> "add_multiplied_base"
        "multiply_scalar_1" -> "add_multiplied_total"
        else -> name
    }

/** The vanilla name of a Bukkit equipment slot; vanilla names stay as they are. */
private fun vanillaSlot(slot: String): String =
    when (val name = slot.lowercase()) {
        "hand" -> "mainhand"
        "off_hand" -> "offhand"
        else -> name
    }

private fun attributeModifiersOf(attributes: ConfigurationSection): List<Map<String, Any>> =
    attributes.getKeys(false).mapNotNull { name ->
        val attr = attributes.getConfigurationSection(name)
        val type = attr?.getString("attribute")
        if (attr != null && type != null) {
            mapOf(
                "id" to "ecoitems:$name",
                "type" to "minecraft:" + type.lowercase().removePrefix("generic_"),
                "amount" to attr.getDouble("amount"),
                "operation" to vanillaOperation(attr.getString("operation") ?: "ADD_NUMBER"),
                "slot" to vanillaSlot(attr.getString("slot") ?: "any")
            )
        } else {
            null
        }
    }

enum class Dialect(val folder: String, val itemRef: String) {
    ORAXEN("Oraxen", "oraxen_item"),
    NEXO("Nexo", "nexo_item")
}

/**
 * Imports an Oraxen or Nexo setup. Nexo is an Oraxen fork, so the shapes are
 * shared; the dialect handles the renamed keys and Nexo's renumbered block
 * variations (which get translated through the blockstate into ours, keeping
 * already-placed world blocks working).
 *
 * `loadItems`: All item sections across the items folder, with template inheritance applied.
 *
 * In `convertPack`: Map-form textures belong to a block model; convertBlock picks
 * them up. Non-block items fall back to the first entry.
 *
 * In `convertPack`: State models map 1:1 onto our convenience keys.
 *
 * In `convertComponents`: Leather-dye tint (LEATHER_* base + "color"); without it the tinted
 * model renders white.
 *
 * In `convertComponents`: Oraxen wraps the song key in a map; vanilla wants the string.
 *
 * In `convertComponents`: Enum-style slot names (LEGS) and the legacy model key
 * don't parse as the vanilla component.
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
    private val itemIds = ConcurrentHashMap.newKeySet<String>()
    private val equipmentAssets = ConcurrentHashMap.newKeySet<String>()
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

            resolved[id] = if (template != null) merged(base = template, over = section) else section
        }

        return resolved
    }

    private fun merged(base: ConfigurationSection, over: ConfigurationSection): ConfigurationSection {
        val out = YamlConfiguration()
        for (layer in listOf(base, over)) {
            for (key in layer.getKeys(true).filterNot { layer.isConfigurationSection(it) }) {
                out[key] = layer[key]
            }
        }
        return out
    }

    private fun convertItem(id: String, section: ConfigurationSection, recipe: Map<String, Any>?) {
        val out = YamlConfiguration()

        out["item.item"] = (section.getString("material") ?: "PAPER").lowercase()

        (section.getString("itemname") ?: section.getString("displayname"))?.let {
            out["item.name"] = it
        }
        if (section.isList("lore")) {
            out["item.lore"] = section.getStringList("lore")
        }

        section.getConfigurationSection("Pack")?.let { convertPack(it, out) }
        convertComponents(id, section, out)

        recipe?.let { entries ->
            for ((key, value) in entries) {
                out["item.recipes.$key"] = value
            }
            result.recipes++
        }

        section.getConfigurationSection("Mechanics")?.let { convertMechanics(id, section, it, out) }

        out["effects"] = emptyList<String>()
        out["conditions"] = emptyList<String>()

        val file = plugin.dataFolder.resolve("items/imported/${dialect.folder.lowercase()}/$id.yml")
        if (writeConverted(result, file, out)) {
            result.items++
        }
    }

    private fun convertMechanics(
        id: String,
        section: ConfigurationSection,
        mechanics: ConfigurationSection,
        out: YamlConfiguration
    ) {
        val pack = section.getConfigurationSection("Pack")
        for (mechanic in mechanics.getKeys(false)) {
            val config = mechanics.getConfigurationSection(mechanic) ?: continue
            when (mechanic) {
                "noteblock", "stringblock", "chorusblock", "block", "custom_block" ->
                    blocks.convertBlock(id, mechanic, config, pack, out)

                "furniture" -> furniture.convertFurniture(id, config, pack, out)

                else -> result.warn("Item $id: mechanic '$mechanic' is not supported and was skipped")
            }
        }
    }

    private fun convertPack(pack: ConfigurationSection, out: YamlConfiguration) {
        val model = pack.getString("model")
        val textureMap = pack.getConfigurationSection("textures")
        if (!model.isNullOrEmpty()) {
            out["item.model"] = assetRef(model)
        } else if (textureMap != null) {
            textureMap.getKeys(false).firstOrNull()?.let { textureMap.getString(it) }?.let { texture ->
                out["item.texture"] = assetRef(texture)
            }
        } else {
            textureList(pack, "textures", "texture").firstOrNull()?.let {
                out["item.texture"] = assetRef(it)
            }
            pack.getString("parent_model")?.takeIf { it.startsWith("item/") }?.let {
                out["item.texture-parent"] = it.removePrefix("item/")
            }
        }

        for (state in listOf("pulling", "charged", "firework", "blocking", "cast", "damaged")) {
            for (kind in listOf("model", "texture", "models", "textures")) {
                val key = "${state}_$kind"
                if (!pack.contains(key)) continue
                val ours = "item.$state-$kind"
                if (pack.isList(key)) {
                    out[ours] = pack.getStringList(key).map { assetRef(it) }
                } else {
                    pack.getString(key)?.let { out[ours] = assetRef(it) }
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

        section.getString("color")?.let { raw ->
            val rgb = parseDyeColor(raw)
            if (rgb != null) {
                components["minecraft:dyed_color"] = rgb
            } else {
                result.warn("Item $id: couldn't parse color '$raw' - dye tint not converted")
            }
        }

        section.getConfigurationSection("Components")?.let { components.putAll(convertComponentSection(it)) }
        val modifiers = section.getConfigurationSection("AttributeModifiers")
            ?.let { attributeModifiersOf(it) }
            .orEmpty()
        if (modifiers.isNotEmpty()) {
            components["minecraft:attribute_modifiers"] = modifiers
        }

        warnUnconverted(id, section)

        for ((key, value) in components) {
            out["item.components.$key"] = value
        }
    }

    private fun convertComponentSection(comps: ConfigurationSection): Map<String, Any> {
        val components = mutableMapOf<String, Any>()
        for (key in comps.getKeys(false)) {
            val value = plain(comps[key]) ?: continue
            when (key) {
                "durability" -> components["minecraft:max_damage"] = (value as? Map<*, *>)?.get("value") ?: value

                "fire_resistant" -> components["minecraft:damage_resistant"] = mapOf("types" to "#minecraft:is_fire")

                "jukebox_playable" -> components["minecraft:jukebox_playable"] =
                    (value as? Map<*, *>)?.get("song_key") ?: value

                "equippable" -> components["minecraft:equippable"] =
                    (value as? Map<*, *>)?.let { equippable(it) } ?: value

                else -> components[if (":" in key) key else "minecraft:$key"] = value
            }
        }
        return components
    }

    private fun equippable(value: Map<*, *>): Map<String, Any?> = value.entries.associate { (k, v) ->
        val name = if (k == "model" && "asset_id" !in value) "asset_id" else k?.toString().orEmpty()
        val text = v?.toString().orEmpty()
        if (name == "asset_id" && ":" in text) {
            equipmentAssets += text
        }
        name to if (name == "slot") text.lowercase() else v
    }

    private fun warnUnconverted(id: String, section: ConfigurationSection) {
        if (section.isList("AttributeModifiers")) {
            result.warn("Item $id: legacy list-style AttributeModifiers are not converted")
        }
        if (section.contains("ItemFlags")) {
            result.warn("Item $id: ItemFlags are not converted (use minecraft:tooltip_display components)")
        }
        if (section.contains("PotionEffects")) {
            result.warn("Item $id: PotionEffects are not converted")
        }
    }
}
