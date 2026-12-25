package wiki.ecohub.ecoitems.migration.service

import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.file.YamlConfiguration

private const val DEFAULT_GLYPH_SIZE = 8
private val GLYPH_SYSTEM_FILES = setOf("required.yml", "interface.yml", "shifts.yml")

private fun convertJukebox(jukebox: ConfigurationSection, out: YamlConfiguration) {
    jukebox.getString("description")?.let { out["jukebox.description"] = it }
    (jukebox.getSeconds("duration") ?: jukebox.getSeconds("length_in_seconds"))
        ?.let { out["jukebox.length-seconds"] = it }
    if (jukebox.contains("comparator_output")) {
        out["jukebox.comparator-output"] = jukebox.getInt("comparator_output")
    }
    if (jukebox.contains("range")) {
        out["jukebox.range"] = jukebox.getDouble("range")
    }
}

private val SOUND_ENTRY_KEYS = listOf("sound", "sounds", "replace", "jukebox")
private val UNSAFE_ID_CHARACTERS = Regex("[^a-z0-9_]")

/**
 * Converts Oraxen/Nexo glyphs and sounds.
 *
 * `convertGlyphs`: Oraxen names it font.yml, some forks fonts.yml.
 *
 * `convertSounds`: Some forks name it sounds.yml and/or use the Nexo-style
 * list; classic entries use dotted ids, which yaml parses as nesting - walk the tree.
 *
 * In `convertSound`: block.* / required.* entries are the wood/stone sound remap
 * machinery - EcoItems generates its own.
 */
internal class OraxenGlyphsAndSounds(session: OraxenSession) {
    private val plugin = session.plugin
    private val dialect = session.dialect
    private val result = session.result
    private val source = session.source

    fun convertGlyphs() {
        val folder = source.resolve("glyphs")
        val bitmaps = listOf("font.yml", "fonts.yml")
            .map { YamlConfiguration.loadConfiguration(source.resolve(it)) }
            .firstNotNullOfOrNull { it.getConfigurationSection("bitmaps") }
        val files = if (folder.isDirectory) folder.walkTopDown().filter { it.extension == "yml" } else emptySequence()

        for (file in files.filterNot { it.name in GLYPH_SYSTEM_FILES }) {
            val yaml = YamlConfiguration.loadConfiguration(file)
            for (id in yaml.getKeys(false)) {
                val out = yaml.getConfigurationSection(id)?.let { convertGlyph(id, it, bitmaps) }
                val target = plugin.dataFolder.resolve("glyphs/imported/${dialect.folder.lowercase()}/$id.yml")

                if (out != null && writeConverted(result, target, out)) {
                    result.glyphs++
                }
            }
        }
    }

    private fun convertGlyph(
        id: String,
        glyph: ConfigurationSection,
        bitmaps: ConfigurationSection?
    ): YamlConfiguration? {
        val out = YamlConfiguration()
        val bitmapRef = glyph.getConfigurationSection("bitmap")
        val sheet = bitmapRef?.let { bitmaps?.getConfigurationSection(it.getString("id").orEmpty()) }
        val sheetTexture = sheet?.getString("texture")
        val texture = glyph.getString("texture")

        if (bitmapRef != null && sheet != null && sheetTexture != null) {
            out["bitmap.texture"] = assetRef(sheetTexture)
            out["bitmap.rows"] = sheet.getInt("rows")
            out["bitmap.columns"] = sheet.getInt("columns")
            out["bitmap.row"] = (bitmapRef.getInt("row") - 1).coerceAtLeast(0)
            out["bitmap.column"] = (bitmapRef.getInt("column") - 1).coerceAtLeast(0)
            out["ascent"] = sheet.getInt("ascent", DEFAULT_GLYPH_SIZE)
            out["height"] = sheet.getInt("height", DEFAULT_GLYPH_SIZE)
        } else if (bitmapRef == null && texture != null) {
            out["texture"] = assetRef(texture)
            out["ascent"] = glyph.getInt("ascent", DEFAULT_GLYPH_SIZE)
            out["height"] = glyph.getInt("height", DEFAULT_GLYPH_SIZE)
        }

        if (bitmapRef != null && sheet == null) {
            result.warn("Glyph $id: bitmap sheet '${bitmapRef.getString("id").orEmpty()}' not found in fonts.yml")
        }

        glyph.getString("char")?.let { out["char"] = it }
        val placeholders = glyph.getStringList("chat.placeholders")
        if (placeholders.isNotEmpty()) {
            out["placeholders"] = placeholders
        }
        glyph.getString("chat.permission")?.takeIf { it.isNotEmpty() }?.let { out["permission"] = it }
        if (glyph.getBoolean("chat.tabcomplete")) {
            out["tab-complete"] = true
        }

        return out.takeIf { it.contains("texture") || it.contains("bitmap.texture") }
    }

    fun convertSounds() {
        when (dialect) {
            Dialect.ORAXEN -> {
                val yaml = listOf("sound.yml", "sounds.yml")
                    .map { source.resolve(it) }
                    .firstOrNull { it.exists() }
                    ?.let { YamlConfiguration.loadConfiguration(it) }

                if (yaml != null && yaml.isList("sounds")) {
                    convertSoundList(yaml.getMapList("sounds"))
                } else if (yaml != null) {
                    walkSounds(yaml.getConfigurationSection("sounds") ?: yaml, "")
                }
            }

            Dialect.NEXO -> {
                val file = source.resolve("sounds.yml")
                if (file.exists()) {
                    convertSoundList(YamlConfiguration.loadConfiguration(file).getMapList("sounds"))
                }
            }
        }
    }

    private fun convertSoundList(entries: List<Map<*, *>>) {
        for (entry in entries) {
            val id = entry["id"]?.toString() ?: continue
            val section = YamlConfiguration()
            for ((key, value) in entry) {
                if (key != null) {
                    section[key.toString()] = value
                }
            }
            convertSound(id, section)
        }
    }

    private var warnedRemapEntries = false

    private fun walkSounds(section: ConfigurationSection, path: String) {
        for (key in section.getKeys(false)) {
            val child = section.getConfigurationSection(key) ?: continue
            val childPath = if (path.isEmpty()) key else "$path.$key"

            if (SOUND_ENTRY_KEYS.any { child.contains(it) }) {
                convertSound(child.getString("id") ?: childPath, child)
            } else if (childPath != "settings") {
                walkSounds(child, childPath)
            }
        }
    }

    private fun convertSound(rawId: String, sound: ConfigurationSection) {
        val plainId = rawId.substringAfter(":")
        val isRemapEntry = plainId.startsWith("block.") || plainId.startsWith("required.")
        val files = if (sound.isList("sounds")) {
            sound.getStringList("sounds")
        } else {
            listOfNotNull(sound.getString("sound") ?: sound.getString("sounds"))
        }

        when {
            isRemapEntry -> warnRemapEntries()
            files.isEmpty() -> result.warn("Sound $rawId has no sound files; skipped")
            else -> writeSound(rawId, plainId.replace(UNSAFE_ID_CHARACTERS, "_").lowercase(), sound, files)
        }
    }

    private fun warnRemapEntries() {
        if (!warnedRemapEntries) {
            warnedRemapEntries = true
            result.warn("Skipped the source's block./required. sound remap entries (EcoItems generates its own)")
        }
    }

    private fun writeSound(rawId: String, id: String, sound: ConfigurationSection, files: List<String>) {
        val out = YamlConfiguration()

        sound.getString("category")?.let { out["category"] = it.lowercase() }
        sound.getString("subtitle")?.let { out["subtitle"] = it }
        val names = files.map { raw ->
            val name = raw.removeSuffix(".ogg").replace(oldChar = '\\', newChar = '/')
            if (":" in name) name else "minecraft:$name"
        }
        val options = readSoundOptions(sound)
        out["sounds"] = if (options.isEmpty()) names else names.map { mapOf("sound" to it) + options }

        (sound.getConfigurationSection("jukebox") ?: sound.getConfigurationSection("jukebox_playable"))
            ?.let { convertJukebox(it, out) }

        if (rawId != id && rawId.substringBefore(":") != "minecraft") {
            result.warn("Sound $rawId now plays as ecoitems:$id - update references")
        }

        val target = plugin.dataFolder.resolve("sounds/imported/${dialect.folder.lowercase()}/$id.yml")
        if (writeConverted(result, target, out)) {
            result.sounds++
        }
    }
}
