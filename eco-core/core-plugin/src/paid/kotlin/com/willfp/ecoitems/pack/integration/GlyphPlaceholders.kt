package com.willfp.ecoitems.pack.integration

import com.willfp.ecoitems.pack.service.glyphs.GlyphText
import com.willfp.ecoitems.pack.service.glyphs.ShiftChars
import java.util.regex.Pattern
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.ui.placeholder.PlaceholderContext
import wiki.ecohub.ui.placeholder.RegistrablePlaceholder

/** `%ecoitems_glyph_<id>%` - the glyph's characters (legacy-colored for animated). */
class GlyphPlaceholder(
    private val owner: EcoPlugin,
    private val text: GlyphText
) : RegistrablePlaceholder {
    private val pattern = Pattern.compile("glyph_([a-z0-9_]+)")

    override fun getPattern(): Pattern = pattern

    // Named owner: a bare `plugin` here resolves to the interface's own
    // getPlugin() and recurses.
    override fun getPlugin(): EcoPlugin = owner

    override fun getValue(params: String, ctx: PlaceholderContext): String? {
        val matcher = pattern.matcher(params)
        if (!matcher.matches()) {
            return null
        }

        val assigned = text.assignments[matcher.group(1)] ?: return null
        return if (assigned.glyph.isAnimated) {
            text.legacyChars(assigned, restore = "§r")
        } else {
            text.rawChars(assigned)
        }
    }
}

/** `%ecoitems_shift_<pixels>%` - shift characters, e.g. %ecoitems_shift_-12%. */
class ShiftPlaceholder(private val owner: EcoPlugin) : RegistrablePlaceholder {
    private val pattern = Pattern.compile("shift_(-?\\d+)")

    override fun getPattern(): Pattern = pattern

    override fun getPlugin(): EcoPlugin = owner

    override fun getValue(params: String, ctx: PlaceholderContext): String? {
        val matcher = pattern.matcher(params)
        if (!matcher.matches()) {
            return null
        }

        val pixels = matcher.group(1).toIntOrNull() ?: return null
        return ShiftChars.shift(pixels)
    }
}
