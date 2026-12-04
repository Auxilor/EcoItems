package com.willfp.ecoitems.api.glyph

/** A custom character, shown in chat, signs and item text through its placeholders. */
interface Glyph {
    val id: String

    /** The texture path, `namespace:path`. */
    val texture: String

    val ascent: Int

    val height: Int

    /** The text replaced by the glyph, such as `:smile:`. */
    val placeholders: List<String>

    /** The permission needed to use it in chat; empty for none. */
    val permission: String

    val isAnimated: Boolean
}
