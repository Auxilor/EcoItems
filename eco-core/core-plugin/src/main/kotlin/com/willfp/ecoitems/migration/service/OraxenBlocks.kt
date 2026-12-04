package com.willfp.ecoitems.migration.service

import com.willfp.ecoitems.blocks.service.BlockBacking
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.file.YamlConfiguration

/** Converts Oraxen/Nexo custom block mechanics. */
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
        val backing = when {
            mechanic == "noteblock" -> BlockBacking.NOTEBLOCK
            mechanic == "stringblock" -> BlockBacking.STRINGBLOCK
            mechanic == "chorusblock" -> BlockBacking.CHORUS
            else -> when (config.getString("type")?.uppercase()) {
                "FULL", "NOTEBLOCK" -> BlockBacking.NOTEBLOCK
                "STRING", "STRINGBLOCK" -> BlockBacking.STRINGBLOCK
                "CHORUS", "CHORUSBLOCK" -> BlockBacking.CHORUS
                else -> {
                    result.warn("Item $id: custom block type '${config.getString("type")}' is not supported")
                    return
                }
            }
        }

        out.set("block.type", backing.id)

        (config.any("custom_variation") as? Number)?.let { raw ->
            val variation = translateVariation(backing, raw.toInt())
            if (variation != null) {
                out.set("block.variation", variation)
            } else {
                result.warn(
                    "Item $id: variation $raw doesn't translate; " +
                        "auto-assigning (already-placed blocks of it will look wrong)"
                )
            }
        }

        // The block's look: a map of textures (generated model, like our
        // block.textures), a positional textures list keyed by parent_model,
        // an explicit model, or the item's single texture - which then
        // belongs on the block, not the item.
        val textureMap = pack?.getConfigurationSection("textures")
        val listTextures = pack?.let { textureList(it, "textures", "texture") } ?: emptyList()
        val parentModel = pack?.getString("parent_model")?.removePrefix("block/")
        val listKeys = parentModel?.let { LIST_TEXTURE_KEYS[it] }
        // Mechanics-level `model` is often just Nexo's internal model name
        // (e.g. "andesite_bricks"), not an asset path - only trust it as a
        // literal override when it looks like a real location.
        val model = (config.anyString("model") ?: config.anySection("appearance")?.anyString("model"))
            ?.takeIf { "/" in it || ":" in it }
        when {
            textureMap != null -> {
                val raw = textureMap.getKeys(false).associateWith { textureMap.getString(it)!! }
                for ((key, texture) in normalizeTextureKeys(raw)) {
                    out.set("block.textures.$key", assetRef(texture))
                }
                normalizeTextureParent(parentModel, raw)?.let { out.set("block.texture-parent", it) }
                out.set("item.texture", null)
            }

            listKeys != null && listKeys.size == listTextures.size && listTextures.size > 1 -> {
                val raw = listKeys.zip(listTextures).toMap()
                for ((key, texture) in normalizeTextureKeys(raw)) {
                    out.set("block.textures.$key", assetRef(texture))
                }
                out.set("block.texture-parent", normalizeTextureParent(parentModel, raw))
                out.set("item.texture", null)
            }

            model != null && pack?.getBoolean("generate_model") != true ->
                out.set("block.texture", assetRef(model))

            out.contains("item.texture") -> {
                out.set("block.texture", out.getString("item.texture"))
                out.set("item.texture", null)
                out.set("item.texture-parent", null)
            }

            model != null -> out.set("block.texture", assetRef(model))
        }

        // Modern Nexo directional is a single config, like ours; the old
        // Oraxen parent/child form needs manual collapsing.
        config.getConfigurationSection("directional")?.let { directional ->
            val type = directional.getString("type")
            val oldForm = directional.getKeys(false).any { it == "parent_block" || it.endsWith("_block") }
            when {
                oldForm -> result.warn(
                    "Item $id: old-style directional (parent/child items) needs manual conversion - " +
                        "use one item with block.directional and delete the children"
                )

                type != null && type.uppercase() in setOf("LOG", "FURNACE", "DROPPER") -> {
                    out.set("block.directional", type.lowercase())
                    if (out.contains("block.variation")) {
                        out.set("block.variation", null)
                        result.warn("Item $id: directional blocks re-assign their states; placed ones may change look")
                    }
                }

                else -> result.warn("Item $id: directional type '$type' is not supported")
            }
        }

        if (config.contains("hardness")) out.set("block.hardness", config.getDouble("hardness"))
        if (config.contains("light")) out.set("block.light", config.getInt("light"))
        if (config.getBoolean("is_falling")) out.set("block.falling", true)

        config.anySection("drop")?.let { drop ->
            if (drop.contains("silktouch")) out.set("block.drops.silk-touch", drop.getBoolean("silktouch"))
            if (drop.contains("fortune")) out.set("block.drops.fortune", drop.getBoolean("fortune"))
            drop.anyString("minimal_type")?.let {
                out.set("block.minimum-tier", if (it.equals("wood", true)) "wooden" else it.lowercase())
            }
            val tools = drop.getStringList("best_tools") + drop.getStringList("best_tool")
            if (tools.isNotEmpty()) out.set("block.correct-tools", tools.map { it.uppercase() })

            val loots = drop.getMapList("loots").mapNotNull { loot -> convertLoot(dialect, loot) }
            if (loots.isNotEmpty()) out.set("block.drops.items", loots)
        }

        // Newer forks replace drop/hardness with a breaking: rule list; take
        // what maps cleanly from the first rule.
        (config.getMapList("breaking").firstOrNull())?.let { rule ->
            (rule["hardness"] as? Number)?.let { out.set("block.hardness", it.toDouble()) }
            (rule["when"] as? List<*>)?.let { tools ->
                val categories = tools.mapNotNull {
                    it.toString().substringAfterLast(":").substringAfterLast("_").uppercase()
                        .takeIf { t -> t in setOf("PICKAXE", "AXE", "SHOVEL", "HOE", "SWORD", "SHEARS") }
                }.distinct()
                if (categories.isNotEmpty()) out.set("block.correct-tools", categories)
            }
            result.warn("Item $id: breaking: rules partially converted - review hardness/drops")
        }

        config.anySection("block_sounds")?.let { convertBlockSounds(it, out, "block") }

        for (unsupported in listOf("storage", "logStrip", "farmblock", "sapling", "limited_placing")) {
            if (config.contains(unsupported)) {
                result.warn("Item $id: block option '$unsupported' is not supported and was skipped")
            }
        }

        result.blocks++
    }

    /**
     * Oraxen variations are our variations (same state math). Nexo renumbered
     * to instrument*50+note+powered*25 for note blocks and reordered the
     * tripwire property bits - translate through the actual blockstate.
     */
    private fun translateVariation(backing: BlockBacking, variation: Int): Int? {
        if (dialect == Dialect.ORAXEN) {
            return variation.takeIf { it in backing.variations }
        }

        return when (backing) {
            BlockBacking.NOTEBLOCK -> {
                val instrument = variation / 50
                val rest = variation % 50
                val note = rest % 25
                val powered = rest >= 25
                (instrument * 25 + note + (if (powered) 400 else 0) - 26).takeIf { it in backing.variations }
            }

            BlockBacking.STRINGBLOCK -> {
                // Nexo bits: N1 S2 E4 W8; ours: E1 W2 S4 N8. 16/32/64 match.
                val north = variation and 1 != 0
                val south = variation and 2 != 0
                val east = variation and 4 != 0
                val west = variation and 8 != 0
                var ours = variation and (16 or 32 or 64)
                if (east) ours = ours or 1
                if (west) ours = ours or 2
                if (south) ours = ours or 4
                if (north) ours = ours or 8
                ours.takeIf { it in backing.variations }
            }

            BlockBacking.CHORUS -> variation.takeIf { it in backing.variations }

            // Oraxen/Nexo have no mushroom mechanic; nothing maps here.
            BlockBacking.MUSHROOM, BlockBacking.MUSHROOM_RED, BlockBacking.MUSHROOM_STEM -> null
        }
    }
}
