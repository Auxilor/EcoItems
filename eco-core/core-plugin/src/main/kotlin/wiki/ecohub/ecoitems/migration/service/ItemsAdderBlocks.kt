package wiki.ecohub.ecoitems.migration.service

import wiki.ecohub.ecoitems.blocks.service.BlockBacking
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.file.YamlConfiguration

private const val FACES = 6

/** An ItemsAdder item: its namespace, its id there, and the id it converts to. */
internal data class IaItem(val namespace: String, val rawId: String, val id: String)

private fun backingFor(type: String): BlockBacking? = when (type.uppercase()) {
    "REAL_NOTE" -> BlockBacking.NOTEBLOCK
    "REAL_WIRE" -> BlockBacking.STRINGBLOCK
    "REAL" -> BlockBacking.MUSHROOM
    else -> null
}

private fun convertBlockProperties(block: ConfigurationSection, out: YamlConfiguration) {
    if (block.contains("hardness")) {
        out["block.hardness"] = block.getDouble("hardness")
    }
    if (block.contains("light_level")) {
        out["block.light"] = block.getInt("light_level")
    }
    if (block.getBoolean("no_explosion")) {
        out["block.blast-resistant"] = true
    }

    val tools = block.getStringList("break_tools_whitelist")
        .mapNotNull { tool -> tool.substringAfterLast("_").takeIf { it.isNotEmpty() } }
        .distinct()
    if (tools.isNotEmpty()) {
        out["block.correct-tools"] = tools
    }

    if (!block.getBoolean("drop_when_mined", true)) {
        out["block.drops.items"] = emptyList<Any>()
    }

    val sound = block.getConfigurationSection("sound")
    for (event in listOf("place", "break")) {
        val name = sound?.getString("$event.name")
        if (name != null) {
            out["block.sounds.$event"] = name.lowercase().replace(oldChar = '_', newChar = '.')
        }
    }
}

private fun applyFaceTextures(textures: List<String>, out: YamlConfiguration) {
    val (down, east, north) = textures
    val (south, up, west) = textures.drop(FACES / 2)
    val isUniformSides = listOf(east, north, south, west).distinct().size == 1

    when {
        isUniformSides && up == down && up == east -> {
            out["block.texture"] = up
        }

        isUniformSides -> {
            out["block.textures.top"] = up
            out["block.textures.bottom"] = down
            out["block.textures.side"] = east
            out["block.texture-parent"] = "cube_bottom_top"
        }

        else -> {
            out["block.textures.up"] = up
            out["block.textures.down"] = down
            out["block.textures.north"] = north
            out["block.textures.south"] = south
            out["block.textures.east"] = east
            out["block.textures.west"] = west
            out["block.texture-parent"] = "cube"
        }
    }
}

/**
 * Converts ItemsAdder custom blocks, mapping their cached block states onto ours.
 *
 * `applyFaceTextures`: IA lists a block's faces in the fixed order down, east, north,
 * south, up, west, so a uniform list is an all-faces cube, a uniform-sided list is a
 * cube_bottom_top pillar, and anything else is a full per-face cube.
 *
 * In `convertBlock`: IA assigns state ids at runtime and caches them; note/wire ids use
 * the same legacy encoding as Oraxen, so they pin directly. Mushroom
 * (REAL) ids use an internal encoding we can't translate.
 *
 * The placed block renders its own generated model, built from the
 * IA resource textures; fall back to a flat item texture only if there
 * were none to generate from.
 *
 * IA uses enum-ish names (BLOCK_WOOD_PLACE); best effort.
 *
 * `applyBlockTextures`: Build our block texture keys from an IA `resource`. An explicit
 * model_path passes through; otherwise IA's `generate: true` texture list is collapsed
 * to the smallest vanilla parent that fits. Returns false if there was nothing to
 * generate from (the caller falls back to an item texture).
 */
internal class ItemsAdderBlocks(
    private val result: MigrationResult,
    private val noteIds: Map<String, Int>,
    private val wireIds: Map<String, Int>
) {
    fun convertBlock(
        item: IaItem,
        block: ConfigurationSection,
        resource: ConfigurationSection?,
        out: YamlConfiguration
    ): Boolean {
        val type = block.getString("placed_model.type") ?: block.getString("placed.type") ?: "REAL_NOTE"
        val backing = backingFor(type)

        if (backing == null) {
            result.warn("Item ${item.id}: IA block type '$type' has no EcoItems equivalent; block section skipped")
        } else {
            out["block.type"] = backing.id
            convertVariation(item, backing, out)

            if (!applyBlockTextures(item, resource, out)) {
                applyItemResource(item.namespace, resource, out)
            }

            convertBlockProperties(block, out)
            result.blocks++
        }

        return backing != null
    }

    private fun convertVariation(item: IaItem, backing: BlockBacking, out: YamlConfiguration) {
        val cache = when {
            backing == BlockBacking.NOTEBLOCK -> noteIds
            backing == BlockBacking.STRINGBLOCK -> wireIds
            else -> emptyMap()
        }
        val cached = cache["${item.namespace}:${item.rawId}"]

        if (cached != null && cached in backing.variations) {
            out["block.variation"] = cached
        } else if (cache.isNotEmpty()) {
            result.warn(
                "Item ${item.id}: no usable cached state id - " +
                    "auto-assigning (already-placed blocks of it will look wrong)"
            )
        } else if (backing in BlockBacking.mushrooms) {
            result.warn(
                "Item ${item.id}: IA REAL (mushroom) state ids can't be translated - " +
                    "new placements work, but already-placed blocks of it will render wrong"
            )
        }
    }

    private fun applyBlockTextures(item: IaItem, resource: ConfigurationSection?, out: YamlConfiguration): Boolean {
        val namespace = item.namespace
        val modelPath = resource?.getString("model_path")
        val rawTextures = resource?.run { getStringList("textures").ifEmpty { listOfNotNull(getString("texture")) } }
        val textures = rawTextures.orEmpty().map { "$namespace:${stripAssetPath(it)}" }

        when {
            modelPath != null -> {
                out["block.model"] = "$namespace:${stripAssetPath(modelPath)}"
            }

            textures.size == 1 -> {
                out["block.texture"] = textures[0]
            }

            textures.size == FACES -> {
                applyFaceTextures(textures, out)
            }

            textures.isNotEmpty() -> {
                out["block.texture"] = textures[0]
                result.warn(
                    "Item ${item.id}: block has ${textures.size} textures (expected 1 or 6) - " +
                        "only the first was used; set block.textures manually"
                )
            }
        }

        return modelPath != null || textures.isNotEmpty()
    }
}
