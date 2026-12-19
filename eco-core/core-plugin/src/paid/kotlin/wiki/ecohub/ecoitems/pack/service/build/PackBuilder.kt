package wiki.ecohub.ecoitems.pack.service.build

import wiki.ecohub.ecoitems.pack.integration.PackSettings

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.ecoitems.pack.service.PackServices
import wiki.ecohub.ecoitems.pack.service.glyphs.AssignedGlyph
import wiki.ecohub.ecoitems.pack.service.glyphs.GlyphText
import java.io.File
import java.security.DigestOutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

class PackBuilder(
    private val services: PackServices,
    private val text: GlyphText
) {
    /**
     * Assembles and writes the pack zip.
     *
     * The pack folder mirrors a vanilla resource pack: assets/<namespace>/...
     * plus pack.png, an optional pack.mcmeta (only its overlay entries are
     * used), and overlay directories - all copied as-is. The exceptions are
     * pack/imports/ (external packs, merged lowest-priority) and
     * assets/minecraft/lang/global.json (applied to every language).
     */
    fun build(
        settings: PackSettings,
        assets: List<ItemPackAsset>,
        glyphs: Collection<AssignedGlyph>,
        imports: ImportedPacks
    ): BuiltPack {
        val plugin = services.plugin
        val sounds = services.sounds.all()
        val huds = services.huds.all()
        val entries = sortedMapOf<String, ByteArray>()

        // External packs are the lowest-priority layer: everything EcoItems
        // generates and everything in the pack folder wins on collision, and
        // the font/sounds/lang generators merge with what the imports put here.
        entries.putAll(imports.entries)

        val userOverlays = userMcmetaOverlays(plugin)

        entries["pack.png"] = bundledPackPng()

        ItemAssetGenerator.generate(plugin, assets, entries)
        MaterialAssetGenerator.generate(services, entries)
        BlockAssetGenerator.generate(services, settings, entries)

        // Feature assets (currently the 2D head models) ship in every build
        // rather than being extracted to the pack folder, so fixes reach
        // existing installs; the pack folder still wins on collision.
        bundledBuiltins(entries)

        AtlasGenerator.generate(plugin, entries)

        // The pack folder wins on collisions with generated files and
        // imports, except mergeable files (fonts/sounds/lang/atlases),
        // which merge with the incoming file winning.
        mergeTree(plugin.dataFolder.resolve("pack"), entries) { path ->
            path.startsWith("imports/") ||
                path == "pack.mcmeta" ||
                path == LangAssetGenerator.GLOBAL_LANG
        }

        // After the pack folder, so user-supplied font/sounds/lang files are
        // merged into the generated ones rather than replaced.
        GlyphAssetGenerator.generate(plugin, glyphs, entries, settings.glyphShaders)
        InterfaceShaders.generate(plugin, settings, entries)
        HudFontGenerator.generate(plugin, huds, glyphs, entries)
        SoundAssetGenerator.generate(plugin, sounds, entries)
        LangAssetGenerator.generate(plugin, text, entries)

        // Last, so the overlay directories the pack ended up with are known.
        // Both the animated glyph shaders and the interface tweaks ship
        // per-client-version GLSL, which only the overlays can select.
        val hasAnimatedGlyphs = glyphs.any { it.glyph.isAnimated } && settings.glyphShaders
        entries["pack.mcmeta"] = PackMcmeta.json(
            settings.description,
            hasAnimatedGlyphs || InterfaceShaders.isEnabled(settings),
            (imports.overlays + userOverlays).map { it.toString() },
            PackMcmeta.CONTENT_OVERLAYS
                .filterKeys { directory -> entries.keys.any { it.startsWith("$directory/") } }
                .values.toList()
        ).encodeToByteArray()

        if (settings.obfuscate) {
            PackObfuscator.obfuscate(entries)
        }

        if (settings.minifyJson) {
            minifyJson(entries)
        }

        return write(plugin.dataFolder.resolve("pack.zip"), entries)
    }

    /** Compacts json entries for size; malformed files are left as-is. */
    private fun minifyJson(entries: MutableMap<String, ByteArray>) {
        val gson = Gson()

        for (path in entries.keys.toList()) {
            if (!path.endsWith(".json") && !path.endsWith(".mcmeta")) {
                continue
            }

            runCatching {
                val parsed = JsonParser.parseString(entries.getValue(path).decodeToString())
                entries[path] = gson.toJson(parsed).encodeToByteArray()
            }
        }
    }

    private fun userMcmetaOverlays(plugin: EcoPlugin): List<JsonObject> {
        val file = plugin.dataFolder.resolve("pack/pack.mcmeta")
        if (!file.isFile) {
            return emptyList()
        }

        return PackImports.overlayEntries(plugin, "pack/pack.mcmeta", file.readBytes())
    }

    private fun bundledPackPng(): ByteArray =
        checkNotNull(javaClass.getResourceAsStream("/pack/defaults/pack.png")) {
            "Bundled pack.png is missing"
        }.use { it.readBytes() }

    private fun bundledBuiltins(entries: MutableMap<String, ByteArray>) {
        ZipFile(services.jar).use { zip ->
            for (entry in zip.entries()) {
                if (entry.isDirectory || !entry.name.startsWith("pack/builtin/")) {
                    continue
                }

                entries[entry.name.removePrefix("pack/builtin/")] =
                    zip.getInputStream(entry).use { it.readBytes() }
            }
        }
    }

    private fun mergeTree(
        directory: File,
        entries: MutableMap<String, ByteArray>,
        skip: (String) -> Boolean
    ) {
        if (!directory.isDirectory) {
            return
        }

        for (file in directory.walkTopDown().filter { it.isFile }) {
            val path = file.relativeTo(directory).invariantSeparatorsPath
            if (skip(path)) {
                continue
            }

            val incoming = file.readBytes()
            val existing = entries[path]

            entries[path] = if (existing != null) {
                PackImports.merge(path, existing, incoming) ?: incoming
            } else {
                incoming
            }
        }
    }

    private fun write(target: File, entries: Map<String, ByteArray>): BuiltPack {
        val digest = MessageDigest.getInstance("SHA-1")

        DigestOutputStream(target.outputStream().buffered(), digest).use { out ->
            ZipOutputStream(out).use { zip ->
                // Sorted paths and fixed timestamps keep the hash stable across
                // reloads with unchanged content, so re-uploads and client
                // re-downloads become no-ops.
                for ((path, bytes) in entries) {
                    val entry = ZipEntry(path)
                    entry.time = 0L
                    zip.putNextEntry(entry)
                    zip.write(bytes)
                    zip.closeEntry()
                }
            }
        }

        val sha1 = digest.digest().joinToString("") { "%02x".format(it) }
        return BuiltPack(target, sha1)
    }
}
