package wiki.ecohub.ecoitems.glyphs.service

import org.bukkit.entity.Player

/** Glyph characters and text replacement, from the resource pack system (paid builds). */
interface GlyphRenderer {
    /** The raw characters for a glyph, or null if no such glyph is loaded. */
    fun chars(id: String): String?

    fun replace(text: String, player: Player?): String

    /** Opens the glyph picker book; false if [player] has no usable glyphs. */
    fun openPicker(player: Player): Boolean
}
