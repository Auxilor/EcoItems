package com.willfp.ecoitems.api.glyph

import org.bukkit.entity.Player

interface GlyphsManager {
    fun getGlyphs(): Collection<Glyph>

    fun getGlyph(id: String): Glyph?

    /** The characters that draw [glyph], as `/ecoitems glyph` gives; null when not loaded, or on the free version. */
    fun getCharacters(glyph: Glyph): String?

    /**
     * [text] with every glyph placeholder replaced by its characters, as chat and signs are. With a [player],
     * placeholders for glyphs they lack the permission for stay as text. Unchanged on the free version.
     */
    fun replaceGlyphs(text: String, player: Player?): String

    /** Whether [player] may use [glyph] in chat, signs and the picker. */
    fun hasPermission(player: Player, glyph: Glyph): Boolean

    /**
     * Opens the glyph picker book for [player], as `/ecoitems glyphs` does. Fires no event.
     *
     * @return False when they have no usable glyphs, or on the free version.
     */
    fun openPicker(player: Player): Boolean
}
