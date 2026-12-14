package com.willfp.ecoitems.pack.service.glyphs

import com.willfp.ecoitems.glyphs.service.GlyphRenderer
import com.willfp.ecoitems.pack.ui.GlyphPicker
import org.bukkit.entity.Player

/** Glyph characters and text replacement from the pack's assigned glyphs. */
class PackGlyphRenderer(
    private val text: GlyphText,
    private val picker: GlyphPicker
) : GlyphRenderer {
    override fun chars(id: String): String? = text.assignments[id]?.let { text.rawChars(it) }

    override fun replace(text: String, player: Player?): String =
        this.text.replaceLegacy(text, player, checkPermissions = player != null)

    override fun openPicker(player: Player): Boolean = picker.open(player)
}
