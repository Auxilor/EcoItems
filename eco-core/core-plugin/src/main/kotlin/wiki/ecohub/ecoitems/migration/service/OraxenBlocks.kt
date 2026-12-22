package wiki.ecohub.ecoitems.migration.service

import wiki.ecohub.ecoitems.blocks.service.BlockBacking
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.file.YamlConfiguration

private const val NEXO_NOTES_PER_INSTRUMENT = 50
private const val NOTES = 25
private const val POWERED_OFFSET = 400
private const val NOTE_STATE_OFFSET = 26
private const val NEXO_NORTH = 1
private const val NEXO_SOUTH = 2
private const val NEXO_EAST = 4
private const val NEXO_WEST = 8
private const val EAST = 1
private const val WEST = 2
private const val SOUTH = 4
private const val NORTH = 8
private const val SHARED_TRIPWIRE_BITS = 16 or 32 or 64

private val UNSUPPORTED_OPTIONS = listOf("storage", "logStrip", "farmblock", "sapling", "limited_placing")
private val DIRECTIONAL_TYPES = setOf("LOG", "FURNACE", "DROPPER")
private val TOOL_CATEGORIES = setOf("PICKAXE", "AXE", "SHOVEL", "HOE", "SWORD", "SHEARS")

private fun nexoNoteVariation(variation: Int): Int {
    val instrument = variation / NEXO_NOTES_PER_INSTRUMENT
    val rest = variation % NEXO_NOTES_PER_INSTRUMENT
    val powered = if (rest >= NOTES) POWERED_OFFSET else 0
    return instrument * NOTES + rest % NOTES + powered - NOTE_STATE_OFFSET
}

private fun nexoTripwireVariation(variation: Int): Int =
    listOf(NEXO_EAST to EAST, NEXO_WEST to WEST, NEXO_SOUTH to SOUTH, NEXO_NORTH to NORTH)
        .filter { (nexo, _) -> variation and nexo != 0 }
        .fold(variation and SHARED_TRIPWIRE_BITS) { ours, (_, bit) -> ours or bit }

private fun convertDrop(drop: ConfigurationSection, dialect: Dialect, out: YamlConfiguration) {
    if (drop.contains("silktouch")) {
        out["block.drops.silk-touch"] = drop.getBoolean("silktouch")
    }
    if (drop.contains("fortune")) {
        out["block.drops.fortune"] = drop.getBoolean("fortune")
    }
    drop.anyString("minimal_type")?.let {
        out["block.minimum-tier"] = if (it.equals("wood", true)) "wooden" else it.lowercase()
    }
    val tools = drop.getStringList("best_tools") + drop.getStringList("best_tool")
    if (tools.isNotEmpty()) {
        out["block.correct-tools"] = tools.map { it.uppercase() }
    }

    val loots = drop.getMapList("loots").mapNotNull { loot -> convertLoot(dialect, loot) }
    if (loots.isNotEmpty()) {
        out["block.drops.items"] = loots
    }
}

private fun convertTextures(raw: Map<String, String>, out: YamlConfiguration) {
    for ((key, texture) in normalizeTextureKeys(raw)) {
        out["block.textures.$key"] = assetRef(texture)
    }
    out["item.texture"] = null
}

/**
 * Converts Oraxen/Nexo custom block mechanics.
 *
 * `nexoNoteVariation`: Nexo numbers note blocks instrument*50+note+powered*25.
 *
 * `nexoTripwireVariation`: Nexo bits: N1 S2 E4 W8; ours: E1 W2 S4 N8. 16/32/64 match.
 *
 * In `convertLook`: The block's look: a map of textures (generated model, like our
 * block.textures), a positional textures list keyed by parent_model,
 * an explicit model, or the item's single texture - which then
 * belongs on the block, not the item. Mechanics-level `model` is often just Nexo's
 * internal model name (e.g. "andesite_bricks"), not an asset path - only trust it as a
 * literal override when it looks like a real location.
 *
 * In `convertDirectional`: Modern Nexo directional is a single config, like ours; the old
 * Oraxen parent/child form needs manual collapsing.
 *
 * In `convertBreaking`: Newer forks replace drop/hardness with a breaking: rule list; take
 * what maps cleanly from the first rule.
 *
 * In `translateVariation`: Oraxen variations are our variations (same state math). Nexo
 * renumbered note blocks and reordered the tripwire property bits - translate through
 * the actual blockstate. Oraxen/Nexo have no mushroom mechanic; nothing maps there.
 */
internal class OraxenBlocks(session: OraxenSession) {
    private val dialect = session.dialect
    private val result = session.result

    fun convertBlock(
        id: String,
        mechanic: String,
        config: ConfigurationSection,
        pack: ConfigurationSection?,
        out: YamlConfiguration
    ) {
        val backing = backingFor(mechanic, config)

        if (backing == null) {
            result.warn("Item $id: custom block type '${config.getString("type").orEmpty()}' is not supported")
        } else {
            out["block.type"] = backing.id
            (config.any("custom_variation") as? Number)?.let { convertVariation(id, backing, it, out) }
            convertLook(config, pack, out)
            config.getConfigurationSection("directional")?.let { convertDirectional(id, it, out) }
            convertProperties(id, config, out)
            result.blocks++
        }
    }

    private fun backingFor(mechanic: String, config: ConfigurationSection): BlockBacking? = when {
        mechanic == "noteblock" -> BlockBacking.NOTEBLOCK
        mechanic == "stringblock" -> BlockBacking.STRINGBLOCK
        mechanic == "chorusblock" -> BlockBacking.CHORUS
        else -> when (config.getString("type")?.uppercase()) {
            "FULL", "NOTEBLOCK" -> BlockBacking.NOTEBLOCK
            "STRING", "STRINGBLOCK" -> BlockBacking.STRINGBLOCK
            "CHORUS", "CHORUSBLOCK" -> BlockBacking.CHORUS
            else -> null
        }
    }

    private fun convertVariation(id: String, backing: BlockBacking, raw: Number, out: YamlConfiguration) {
        val variation = translateVariation(backing, raw.toInt())
        if (variation != null) {
            out["block.variation"] = variation
        } else {
            result.warn(
                "Item $id: variation $raw doesn't translate; " +
                    "auto-assigning (already-placed blocks of it will look wrong)"
            )
        }
    }

    private fun convertLook(config: ConfigurationSection, pack: ConfigurationSection?, out: YamlConfiguration) {
        val textureMap = pack?.getConfigurationSection("textures")
        val listTextures = pack?.let { textureList(it, "textures", "texture") }.orEmpty()
        val parentModel = pack?.getString("parent_model")?.removePrefix("block/")
        val listKeys = parentModel?.let { LIST_TEXTURE_KEYS[it] }
        val model = (config.anyString("model") ?: config.anySection("appearance")?.anyString("model"))
            ?.takeIf { "/" in it || ":" in it }
        val isListLook = listKeys != null && listKeys.size == listTextures.size && listTextures.size > 1

        val textures = when {
            textureMap != null ->
                textureMap.getKeys(false).mapNotNull { key -> textureMap.getString(key)?.let { key to it } }.toMap()

            listKeys != null && isListLook -> listKeys.zip(listTextures).toMap()

            else -> null
        }

        if (textures != null) {
            convertTextures(textures, out)
            normalizeTextureParent(parentModel, textures)?.let { out["block.texture-parent"] = it }
        } else {
            convertModelTexture(model, isGenerated = pack?.getBoolean("generate_model") == true, out = out)
        }
    }

    private fun convertModelTexture(model: String?, isGenerated: Boolean, out: YamlConfiguration) {
        val keepsItemTexture = (model == null || isGenerated) && out.contains("item.texture")
        val blockTexture = if (keepsItemTexture) out.getString("item.texture") else model?.let { assetRef(it) }

        blockTexture?.let { out["block.texture"] = it }

        if (keepsItemTexture) {
            out["item.texture"] = null
            out["item.texture-parent"] = null
        }
    }

    private fun convertDirectional(id: String, directional: ConfigurationSection, out: YamlConfiguration) {
        val type = directional.getString("type")
        val oldForm = directional.getKeys(false).any { it == "parent_block" || it.endsWith("_block") }
        when {
            oldForm -> {
                result.warn(
                    "Item $id: old-style directional (parent/child items) needs manual conversion - " +
                        "use one item with block.directional and delete the children"
                )
            }

            type != null && type.uppercase() in DIRECTIONAL_TYPES -> {
                out["block.directional"] = type.lowercase()
                if (out.contains("block.variation")) {
                    out["block.variation"] = null
                    result.warn("Item $id: directional blocks re-assign their states; placed ones may change look")
                }
            }

            else -> {
                result.warn("Item $id: directional type '${type.orEmpty()}' is not supported")
            }
        }
    }

    private fun convertProperties(id: String, config: ConfigurationSection, out: YamlConfiguration) {
        if (config.contains("hardness")) {
            out["block.hardness"] = config.getDouble("hardness")
        }
        if (config.contains("light")) {
            out["block.light"] = config.getInt("light")
        }
        if (config.getBoolean("is_falling")) {
            out["block.falling"] = true
        }

        config.anySection("drop")?.let { convertDrop(it, dialect, out) }
        config.getMapList("breaking").firstOrNull()?.let { convertBreaking(id, it, out) }
        config.anySection("block_sounds")?.let { convertBlockSounds(it, out, "block") }

        for (unsupported in UNSUPPORTED_OPTIONS.filter { config.contains(it) }) {
            result.warn("Item $id: block option '$unsupported' is not supported and was skipped")
        }
    }

    private fun convertBreaking(id: String, rule: Map<*, *>, out: YamlConfiguration) {
        (rule["hardness"] as? Number)?.let { out["block.hardness"] = it.toDouble() }
        val categories = (rule["when"] as? List<*>).orEmpty().asSequence().filterNotNull().map { tool ->
            tool.toString().substringAfterLast(":").substringAfterLast("_").uppercase()
        }.filter { it in TOOL_CATEGORIES }.distinct().toList()
        if (categories.isNotEmpty()) {
            out["block.correct-tools"] = categories
        }
        result.warn("Item $id: breaking: rules partially converted - review hardness/drops")
    }

    private fun translateVariation(backing: BlockBacking, variation: Int): Int? {
        val translated = when {
            dialect == Dialect.ORAXEN -> variation
            backing == BlockBacking.NOTEBLOCK -> nexoNoteVariation(variation)
            backing == BlockBacking.STRINGBLOCK -> nexoTripwireVariation(variation)
            backing == BlockBacking.CHORUS -> variation
            else -> null
        }

        return translated?.takeIf { it in backing.variations }
    }
}
