package com.willfp.ecoitems.migration.service

import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.file.YamlConfiguration

/** Converts Oraxen/Nexo glyphs and sounds. */
internal class OraxenGlyphsAndSounds(session: OraxenSession) {
    private val plugin = session.plugin
    private val dialect = session.dialect
    private val result = session.result
    private val source = session.source

    fun convertGlyphs() {
        val folder = source.resolve("glyphs")
        if (!folder.isDirectory) return

        // Oraxen names it font.yml, some forks fonts.yml.
        val bitmaps = listOf("font.yml", "fonts.yml")
            .map { YamlConfiguration.loadConfiguration(source.resolve(it)) }
            .firstNotNullOfOrNull { it.getConfigurationSection("bitmaps") }

        for (file in folder.walkTopDown().filter { it.extension == "yml" }) {
            if (file.name in setOf("required.yml", "interface.yml", "shifts.yml")) continue

            val yaml = YamlConfiguration.loadConfiguration(file)
            for (id in yaml.getKeys(false)) {
                val glyph = yaml.getConfigurationSection(id) ?: continue
                val out = YamlConfiguration()

                val bitmapRef = glyph.getConfigurationSection("bitmap")
                if (bitmapRef != null) {
                    val sheet = bitmaps?.getConfigurationSection(bitmapRef.getString("id") ?: "")
                    if (sheet == null) {
                        result.warn("Glyph $id: bitmap sheet '${bitmapRef.getString("id")}' not found in fonts.yml")
                        continue
                    }
                    out.set("bitmap.texture", assetRef(sheet.getString("texture")!!))
                    out.set("bitmap.rows", sheet.getInt("rows"))
                    out.set("bitmap.columns", sheet.getInt("columns"))
                    out.set("bitmap.row", (bitmapRef.getInt("row") - 1).coerceAtLeast(0))
                    out.set("bitmap.column", (bitmapRef.getInt("column") - 1).coerceAtLeast(0))
                    out.set("ascent", sheet.getInt("ascent", 8))
                    out.set("height", sheet.getInt("height", 8))
                } else {
                    out.set("texture", assetRef(glyph.getString("texture") ?: continue))
                    out.set("ascent", glyph.getInt("ascent", 8))
                    out.set("height", glyph.getInt("height", 8))
                }

                glyph.getString("char")?.let { out.set("char", it) }
                val placeholders = glyph.getStringList("chat.placeholders")
                if (placeholders.isNotEmpty()) out.set("placeholders", placeholders)
                glyph.getString("chat.permission")?.takeIf { it.isNotEmpty() }?.let { out.set("permission", it) }
                if (glyph.getBoolean("chat.tabcomplete")) out.set("tab-complete", true)

                val target = plugin.dataFolder.resolve("glyphs/imported/${dialect.folder.lowercase()}/$id.yml")
                if (writeConverted(result, target, out)) {
                    result.glyphs++
                }
            }
        }
    }

    fun convertSounds() {
        when (dialect) {
            Dialect.ORAXEN -> {
                // Some forks name it sounds.yml and/or use the Nexo-style
                // list; classic entries use dotted ids, which yaml parses as
                // nesting - walk the tree.
                val file = listOf("sound.yml", "sounds.yml")
                    .map { source.resolve(it) }
                    .firstOrNull { it.exists() } ?: return
                val yaml = YamlConfiguration.loadConfiguration(file)

                if (yaml.isList("sounds")) {
                    for (entry in yaml.getMapList("sounds")) {
                        val id = entry["id"]?.toString() ?: continue
                        val section = YamlConfiguration()
                        for ((key, value) in entry) section.set(key.toString(), value)
                        convertSound(id, section)
                    }
                    return
                }

                walkSounds(yaml.getConfigurationSection("sounds") ?: yaml, "")
            }

            Dialect.NEXO -> {
                val file = source.resolve("sounds.yml")
                if (!file.exists()) return
                for (entry in YamlConfiguration.loadConfiguration(file).getMapList("sounds")) {
                    val id = entry["id"]?.toString() ?: continue
                    val section = YamlConfiguration()
                    for ((key, value) in entry) section.set(key.toString(), value)
                    convertSound(id, section)
                }
            }
        }
    }

    private var warnedRemapEntries = false

    private fun walkSounds(section: ConfigurationSection, path: String) {
        for (key in section.getKeys(false)) {
            val child = section.getConfigurationSection(key) ?: continue
            val childPath = if (path.isEmpty()) key else "$path.$key"

            val isEntry = child.contains("sound") || child.contains("sounds") ||
                child.contains("replace") || child.contains("jukebox")
            if (!isEntry) {
                if (childPath != "settings") {
                    walkSounds(child, childPath)
                }
                continue
            }

            convertSound(child.getString("id") ?: childPath, child)
        }
    }

    private fun convertSound(rawId: String, sound: ConfigurationSection) {
        // block.* / required.* entries are the wood/stone sound remap
        // machinery - EcoItems generates its own.
        val plainId = rawId.substringAfter(":")
        if (plainId.startsWith("block.") || plainId.startsWith("required.")) {
            if (!warnedRemapEntries) {
                warnedRemapEntries = true
                result.warn("Skipped the source's block./required. sound remap entries (EcoItems generates its own)")
            }
            return
        }

        val id = plainId.replace(Regex("[^a-z0-9_]"), "_").lowercase()
        val out = YamlConfiguration()

        sound.getString("category")?.let { out.set("category", it.lowercase()) }
        sound.getString("subtitle")?.let { out.set("subtitle", it) }

        val files = when {
            sound.isList("sounds") -> sound.getStringList("sounds")
            else -> listOfNotNull(sound.getString("sound") ?: sound.getString("sounds"))
        }
        if (files.isEmpty()) {
            result.warn("Sound $rawId has no sound files; skipped")
            return
        }
        out.set("sounds", files.map { raw ->
            val name = raw.removeSuffix(".ogg").replace("\\", "/")
            if (":" in name) name else "minecraft:$name"
        })

        val jukebox = sound.getConfigurationSection("jukebox") ?: sound.getConfigurationSection("jukebox_playable")
        jukebox?.let {
            it.getString("description")?.let { d -> out.set("jukebox.description", d) }
            val duration = it.get("duration") ?: it.get("length_in_seconds")
            (duration as? Number)?.let { d -> out.set("jukebox.length-seconds", d.toDouble()) }
            if (it.contains("comparator_output")) out.set("jukebox.comparator-output", it.getInt("comparator_output"))
            if (it.contains("range")) out.set("jukebox.range", it.getDouble("range"))
        }

        if (rawId != id && rawId.substringBefore(":") != "minecraft") {
            result.warn("Sound $rawId now plays as ecoitems:$id - update references")
        }

        val target = plugin.dataFolder.resolve("sounds/imported/${dialect.folder.lowercase()}/$id.yml")
        if (writeConverted(result, target, out)) {
            result.sounds++
        }
    }
}
