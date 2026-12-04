package com.willfp.ecoitems.migration.service

import com.willfp.ecoitems.blocks.service.BlockBacking
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.file.YamlConfiguration

/** Converts ItemsAdder custom blocks, mapping their cached block states onto ours. */
internal class ItemsAdderBlocks(
    private val result: MigrationResult,
    private val noteIds: Map<String, Int>,
    private val wireIds: Map<String, Int>
) {
    fun convertBlock(
        namespace: String,
        rawId: String,
        id: String,
        block: ConfigurationSection,
        resource: ConfigurationSection?,
        out: YamlConfiguration
    ): Boolean {
        val type = block.getString("placed_model.type") ?: block.getString("placed.type") ?: "REAL_NOTE"
        val backing = when (type.uppercase()) {
            "REAL_NOTE" -> BlockBacking.NOTEBLOCK
            "REAL_WIRE" -> BlockBacking.STRINGBLOCK
            "REAL" -> BlockBacking.MUSHROOM
            else -> {
                result.warn("Item $id: IA block type '$type' has no EcoItems equivalent; block section skipped")
                return false
            }
        }

        out.set("block.type", backing.id)

        // IA assigns state ids at runtime and caches them; note/wire ids use
        // the same legacy encoding as Oraxen, so they pin directly. Mushroom
        // (REAL) ids use an internal encoding we can't translate.
        val cache = when (backing) {
            BlockBacking.NOTEBLOCK -> noteIds
            BlockBacking.STRINGBLOCK -> wireIds
            else -> emptyMap()
        }
        val cached = cache["$namespace:$rawId"]
        if (cached != null && cached in backing.variations) {
            out.set("block.variation", cached)
        } else if (cache.isNotEmpty()) {
            result.warn("Item $id: no usable cached state id - auto-assigning (already-placed blocks of it will look wrong)")
        } else if (backing in BlockBacking.mushrooms) {
            result.warn(
                "Item $id: IA REAL (mushroom) state ids can't be translated - " +
                    "new placements work, but already-placed blocks of it will render wrong"
            )
        }

        // The placed block renders its own generated model, built from the
        // IA resource textures; fall back to a flat item texture only if there
        // were none to generate from.
        if (!applyBlockTextures(id, namespace, resource, out)) {
            applyItemResource(namespace, resource, out)
        }

        if (block.contains("hardness")) out.set("block.hardness", block.getDouble("hardness"))
        if (block.contains("light_level")) out.set("block.light", block.getInt("light_level"))
        if (block.getBoolean("no_explosion")) out.set("block.blast-resistant", true)

        val tools = block.getStringList("break_tools_whitelist")
            .mapNotNull { it.substringAfterLast("_").takeIf { t -> t.isNotEmpty() } }
            .distinct()
        if (tools.isNotEmpty()) out.set("block.correct-tools", tools)

        if (!block.getBoolean("drop_when_mined", true)) {
            out.set("block.drops.items", emptyList<Any>())
        }

        block.getConfigurationSection("sound")?.let { sound ->
            for (event in listOf("place", "break")) {
                sound.getString("$event.name")?.let {
                    // IA uses enum-ish names (BLOCK_WOOD_PLACE); best effort.
                    out.set("block.sounds.$event", it.lowercase().replace("_", "."))
                }
            }
        }

        result.blocks++
        return true
    }

    /**
     * Build our block texture keys from an IA `resource`. An explicit model_path
     * passes through; otherwise IA's `generate: true` texture list is collapsed
     * to the smallest vanilla parent that fits. IA lists a block's faces in the
     * fixed order down, east, north, south, up, west, so a single texture is an
     * all-faces cube, a uniform-sided list is a cube_bottom_top pillar, and
     * anything else is a full per-face cube. Returns false if there was nothing
     * to generate from (the caller falls back to an item texture).
     */
    private fun applyBlockTextures(
        id: String,
        namespace: String,
        resource: ConfigurationSection?,
        out: YamlConfiguration
    ): Boolean {
        resource ?: return false

        resource.getString("model_path")?.let {
            out.set("block.model", "$namespace:${stripAssetPath(it)}")
            return true
        }

        val textures = resource.getStringList("textures").ifEmpty {
            listOfNotNull(resource.getString("texture"))
        }.map { "$namespace:${stripAssetPath(it)}" }

        when (textures.size) {
            0 -> return false

            1 -> out.set("block.texture", textures[0])

            6 -> {
                val down = textures[0]; val east = textures[1]; val north = textures[2]
                val south = textures[3]; val up = textures[4]; val west = textures[5]
                val sides = listOf(east, north, south, west)
                when {
                    sides.distinct().size == 1 && up == down && up == east ->
                        out.set("block.texture", up)

                    sides.distinct().size == 1 -> {
                        out.set("block.textures.top", up)
                        out.set("block.textures.bottom", down)
                        out.set("block.textures.side", east)
                        out.set("block.texture-parent", "cube_bottom_top")
                    }

                    else -> {
                        out.set("block.textures.up", up)
                        out.set("block.textures.down", down)
                        out.set("block.textures.north", north)
                        out.set("block.textures.south", south)
                        out.set("block.textures.east", east)
                        out.set("block.textures.west", west)
                        out.set("block.texture-parent", "cube")
                    }
                }
            }

            else -> {
                out.set("block.texture", textures[0])
                result.warn(
                    "Item $id: block has ${textures.size} textures (expected 1 or 6) - " +
                        "only the first was used; set block.textures manually"
                )
            }
        }

        return true
    }
}
