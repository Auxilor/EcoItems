package wiki.ecohub.ecoitems.pack.service.build

import wiki.ecohub.ecoitems.pack.service.glyphs.AssignedGlyph
import wiki.ecohub.ecoitems.pack.service.glyphs.ShiftChars
import wiki.ecohub.ecoitems.pack.service.glyphs.GlyphColors

import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.ecoitems.glyphs.service.GifTexture
import wiki.ecohub.ecoitems.pack.integration.PackLocation
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Generates the font providers, shift font, and (for animated glyphs) the
 * text core shaders. Runs after the pack/assets overlay copy so a
 * user-supplied minecraft:default font is merged rather than clobbered.
 */
object GlyphAssetGenerator {
    private const val DEFAULT_FONT = "assets/minecraft/font/default.json"
    private val gson = GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create()

    private val SHADER_VARIANTS = listOf(
        "rendertype_text",
        "rendertype_text_see_through",
        "rendertype_text_intensity",
        "rendertype_text_intensity_see_through"
    )

    /**
     * The glyph bitmap providers plus the space provider (shifts + animated
     * resets), for composing into fonts. Fresh json instances per call.
     */
    internal fun buildProviders(
        plugin: EcoPlugin,
        glyphs: Collection<AssignedGlyph>
    ): Pair<JsonArray, JsonObject> {
        val providers = JsonArray()
        val advances = JsonObject()

        for ((codepoint, advance) in ShiftChars.advances.toSortedMap()) {
            advances.addProperty(String(Character.toChars(codepoint)), advance)
        }

        val bitmapCells = mutableListOf<AssignedGlyph>()
        for (assigned in glyphs.sortedBy { it.glyph.id }) {
            if (assigned.glyph.bitmap != null && !assigned.glyph.isAnimated) {
                bitmapCells.add(assigned)
                continue
            }
            addGlyph(plugin, assigned, providers, advances)
        }
        addBitmapGrids(plugin, bitmapCells, providers)

        val spaceProvider = JsonObject()
        spaceProvider.addProperty("type", "space")
        spaceProvider.add("advances", advances)

        return providers to spaceProvider
    }

    fun generate(
        plugin: EcoPlugin,
        glyphs: Collection<AssignedGlyph>,
        entries: MutableMap<String, ByteArray>,
        shaders: Boolean = true
    ) {
        materializeGifs(plugin, glyphs)

        val (providers, spaceProvider) = buildProviders(plugin, glyphs)

        // The standalone shift font, for components that want an explicit font.
        val shiftFont = JsonObject()
        val shiftProviders = JsonArray()
        val shiftOnly = JsonObject()
        shiftOnly.addProperty("type", "space")
        val shiftAdvances = JsonObject()
        for ((codepoint, advance) in ShiftChars.advances.toSortedMap()) {
            shiftAdvances.addProperty(String(Character.toChars(codepoint)), advance)
        }
        shiftOnly.add("advances", shiftAdvances)
        shiftProviders.add(shiftOnly)
        shiftFont.add("providers", shiftProviders)
        entries["assets/ecoitems/font/shift.json"] = gson.toJson(shiftFont).encodeToByteArray()

        // Merge into minecraft:default - user-supplied providers first, since
        // the first provider defining a character wins.
        val font = JsonObject()
        val merged = JsonArray()
        entries[DEFAULT_FONT]?.let { existing ->
            runCatching { JsonParser.parseString(existing.decodeToString()).asJsonObject }
                .getOrNull()
                ?.getAsJsonArray("providers")
                ?.forEach { merged.add(it) }
                ?: plugin.logger.warning("pack/assets/minecraft/font/default.json is not a valid font file; replacing it")
        }
        providers.forEach { merged.add(it) }
        merged.add(spaceProvider)
        font.add("providers", merged)
        entries[DEFAULT_FONT] = gson.toJson(font).encodeToByteArray()

        val animated = glyphs.filter { it.glyph.isAnimated }
        if (animated.isNotEmpty()) {
            if (shaders) {
                generateShaders(plugin, animated, entries)
            } else {
                plugin.logger.warning(
                    "compatibility.glyph-shaders is disabled: ${animated.size} animated glyph(s) won't animate"
                )
            }
        }
    }

    /**
     * Glyphs with a .gif texture get it decoded into the vertical sprite
     * sheet png the animation pipeline expects, written next to the gif so
     * the artist can see (or tweak) the result. Regenerates when the gif is
     * newer than the sheet.
     */
    private fun materializeGifs(plugin: EcoPlugin, glyphs: Collection<AssignedGlyph>) {
        for (assigned in glyphs) {
            val glyph = assigned.glyph
            val animation = glyph.animation ?: continue

            val location = PackLocation.parse(glyph.texture.removeSuffix(".png")) ?: continue
            val gif = location.file(plugin, "textures", "gif")
            if (!gif.isFile) {
                continue
            }

            val png = location.file(plugin, "textures", "png")
            if (png.isFile && png.lastModified() >= gif.lastModified()) {
                continue
            }

            val sheet = GifTexture.sheet(gif, animation.frames)
            if (sheet == null) {
                plugin.logger.warning("Glyph ${glyph.id}: could not decode ${gif.name}")
                continue
            }

            png.parentFile.mkdirs()
            javax.imageio.ImageIO.write(sheet, "png", png)
            plugin.logger.info("Glyph ${glyph.id}: converted ${gif.name} to a ${animation.frames}-frame sprite sheet")
        }
    }

    private fun addGlyph(
        plugin: EcoPlugin,
        assigned: AssignedGlyph,
        providers: JsonArray,
        advances: JsonObject
    ) {
        val glyph = assigned.glyph
        val animation = glyph.animation

        val location = PackLocation.parse(glyph.texture.removeSuffix(".png"))
        if (location == null) {
            plugin.logger.warning("Skipping glyph ${glyph.id}: texture '${glyph.texture}' is not a valid location")
            return
        }

        val textureFile: File? = location.file(plugin, "textures", "png").takeIf { it.exists() }
        if (textureFile == null && location.namespace != "minecraft") {
            plugin.logger.warning(
                "Skipping glyph ${glyph.id}: texture file pack/${location.entry("textures", "png")} does not exist"
            )
            return
        }
        val textureRef = "${location.key}.png"

        if (glyph.ascent > glyph.height) {
            plugin.logger.warning("Skipping glyph ${glyph.id}: ascent (${glyph.ascent}) is larger than height (${glyph.height})")
            return
        }

        val bitmap = JsonObject()
        bitmap.addProperty("type", "bitmap")
        bitmap.addProperty("file", textureRef)
        bitmap.addProperty("ascent", glyph.ascent)
        bitmap.addProperty("height", glyph.height)
        val chars = JsonArray()

        if (animation == null) {
            chars.add(String(Character.toChars(assigned.frames.single())))
            bitmap.add("chars", chars)
            providers.add(bitmap)
            return
        }

        // Animated: figure out the sprite sheet layout from the png header.
        val dimensions = textureFile?.let { pngDimensions(it) }
        if (dimensions == null) {
            plugin.logger.warning("Skipping animated glyph ${glyph.id}: could not read the sprite sheet dimensions")
            return
        }

        val (width, height) = dimensions
        val frameWidth: Int
        val frameHeight: Int

        when {
            height % animation.frames == 0 && height / animation.frames <= width -> {
                // Vertical strip: one char-row per frame.
                frameWidth = width
                frameHeight = height / animation.frames
                for (frame in assigned.frames) {
                    chars.add(String(Character.toChars(frame)))
                }
            }

            width % animation.frames == 0 -> {
                // Horizontal strip: one row with every frame char.
                frameWidth = width / animation.frames
                frameHeight = height
                chars.add(buildString {
                    for (frame in assigned.frames) {
                        appendCodePoint(frame)
                    }
                })
            }

            else -> {
                plugin.logger.warning(
                    "Skipping animated glyph ${glyph.id}: sprite sheet is ${width}x$height, which doesn't divide into ${animation.frames} frames"
                )
                return
            }
        }

        bitmap.add("chars", chars)
        providers.add(bitmap)

        // Reset char: negative advance pulling the cursor back one frame width,
        // so consecutive frames render stacked at the same position.
        val renderedWidth = max(1, (glyph.height * frameWidth.toFloat() / frameHeight).roundToInt())
        advances.addProperty(String(Character.toChars(assigned.reset!!)), -renderedWidth)

        if (animation.offset != 0) {
            advances.addProperty(String(Character.toChars(assigned.offsetChar!!)), animation.offset)
        }
    }

    /**
     * Glyphs sharing a sprite sheet (same texture/rows/columns/ascent/height)
     * become one grid provider, with unused cells padded with \u0000.
     */
    private fun addBitmapGrids(
        plugin: EcoPlugin,
        cells: List<AssignedGlyph>,
        providers: JsonArray
    ) {
        val groups = cells.groupBy { assigned ->
            val bitmap = assigned.glyph.bitmap!!
            listOf(bitmap.texture, bitmap.rows, bitmap.columns, assigned.glyph.ascent, assigned.glyph.height)
        }

        for ((_, group) in groups) {
            val sample = group.first().glyph
            val bitmap = sample.bitmap!!

            val location = PackLocation.parse(bitmap.texture.removeSuffix(".png"))
            if (location == null) {
                plugin.logger.warning("Skipping bitmap sheet '${bitmap.texture}': not a valid location")
                continue
            }
            if (!location.file(plugin, "textures", "png").exists() && location.namespace != "minecraft") {
                plugin.logger.warning(
                    "Skipping bitmap sheet '${bitmap.texture}': pack/${location.entry("textures", "png")} does not exist"
                )
                continue
            }

            val grid = Array(bitmap.rows) { IntArray(bitmap.columns) }
            for (assigned in group) {
                val cell = assigned.glyph.bitmap!!
                if (cell.row !in 0 until bitmap.rows || cell.column !in 0 until bitmap.columns) {
                    continue // warned at config parse
                }
                if (grid[cell.row][cell.column] != 0) {
                    plugin.logger.warning(
                        "Glyph ${assigned.glyph.id} uses bitmap cell (${cell.row}, ${cell.column}), which is already taken; skipping it"
                    )
                    continue
                }
                grid[cell.row][cell.column] = assigned.frames.single()
            }

            val provider = JsonObject()
            provider.addProperty("type", "bitmap")
            provider.addProperty("file", "${location.key}.png")
            provider.addProperty("ascent", sample.ascent)
            provider.addProperty("height", sample.height)
            val chars = JsonArray()
            for (row in grid) {
                chars.add(buildString {
                    for (codepoint in row) {
                        appendCodePoint(codepoint)
                    }
                })
            }
            provider.add("chars", chars)
            providers.add(provider)
        }
    }

    private fun generateShaders(
        plugin: EcoPlugin,
        animated: List<AssignedGlyph>,
        entries: MutableMap<String, ByteArray>
    ) {
        val constants = animConstants(animated)

        if (entries.keys.any { it.startsWith("assets/minecraft/shaders/core/") }) {
            plugin.logger.warning(
                "Imported or user-supplied text shaders were replaced by EcoItems' animated glyph shaders; " +
                    "their shader-based text features won't work"
            )
        }

        fun write(template: String, target: String) {
            val resource = javaClass.getResourceAsStream("/glyph-shaders/$template")
            if (resource == null) {
                plugin.logger.warning("Missing bundled shader template glyph-shaders/$template")
                return
            }
            val content = resource.use { it.readBytes().decodeToString() }
            entries[target] = content.replace("%ANIM_CONFIGS%", constants).encodeToByteArray()
        }

        // Only the GLSL: shader programs are defined in code from 1.21.5
        // onwards, so a shaders/core/*.json definition is dead weight the
        // shader loader can trip over.
        for (variant in SHADER_VARIANTS) {
            for (extension in listOf("vsh", "fsh")) {
                write("base/$variant.$extension", "assets/minecraft/shaders/core/$variant.$extension")
                write(
                    "base/$variant.$extension",
                    "overlay_pre_26/assets/minecraft/shaders/core/$variant.$extension"
                )
                // 1.21.8 runs on OpenGL 3.2 and rejects the #version 330
                // shaders every later client needs, so it gets GLSL 150
                // copies through its own overlay.
                write(
                    "overlay_1_21_8/$variant.$extension",
                    "overlay_1_21_8/assets/minecraft/shaders/core/$variant.$extension"
                )
            }
            for (extension in listOf("vsh", "fsh")) {
                write("overlay_26/$variant.$extension", "overlay_26/assets/minecraft/shaders/core/$variant.$extension")
            }
        }

        write("overlay_26_2/text.vsh", "overlay_26_2/assets/minecraft/shaders/core/text.vsh")
        write("overlay_26_2/text.fsh", "overlay_26_2/assets/minecraft/shaders/core/text.fsh")
        write("overlay_26_3/text.vsh", "overlay_26_3/assets/minecraft/shaders/core/text.vsh")
        write("overlay_26_3/text.fsh", "overlay_26_3/assets/minecraft/shaders/core/text.fsh")
        write("overlay_26_4/text.vsh", "overlay_26_4/assets/minecraft/shaders/core/text.vsh")
        write("overlay_26_4/text.fsh", "overlay_26_4/assets/minecraft/shaders/core/text.fsh")
    }

    /**
     * The shader whitelist of (green channel, frame count) pairs, so ordinary
     * #FExxxx gradient colors aren't mistaken for animation markers.
     */
    private fun animConstants(animated: List<AssignedGlyph>): String {
        val configs = linkedSetOf<Pair<Int, Int>>()
        for (assigned in animated) {
            val animation = assigned.glyph.animation!!
            configs.add(GlyphColors.greenChannel(animation) to animation.frames)
        }

        val builder = StringBuilder()
        builder.appendLine("const int ECOITEMS_ANIM_CONFIG_COUNT = ${configs.size};")
        builder.appendLine("const ivec2 ECOITEMS_ANIM_CONFIGS[${max(1, configs.size)}] = ivec2[](")
        if (configs.isEmpty()) {
            builder.appendLine("    ivec2(0, 0)")
        } else {
            builder.appendLine(configs.joinToString(",\n") { (green, frames) -> "    ivec2($green, $frames)" })
        }
        builder.append(");")
        return builder.toString()
    }

    /** Reads png dimensions from the IHDR chunk without decoding the image. */
    private fun pngDimensions(file: File): Pair<Int, Int>? {
        val header = ByteArray(24)
        file.inputStream().use { input ->
            if (input.read(header) < 24) {
                return null
            }
        }

        // PNG magic + "IHDR" at offset 12.
        if (header[1].toInt() != 'P'.code || header[12].toInt() != 'I'.code) {
            return null
        }

        fun int(offset: Int): Int =
            ((header[offset].toInt() and 0xFF) shl 24) or
                ((header[offset + 1].toInt() and 0xFF) shl 16) or
                ((header[offset + 2].toInt() and 0xFF) shl 8) or
                (header[offset + 3].toInt() and 0xFF)

        return int(16) to int(20)
    }
}
