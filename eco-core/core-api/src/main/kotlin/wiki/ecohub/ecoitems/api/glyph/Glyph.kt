package wiki.ecohub.ecoitems.api.glyph

/** A custom character, shown in chat, signs and item text through its placeholders. */
interface Glyph {
    /** The glyph's id. */
    val id: String

    /** The texture path, `namespace:path`. */
    val texture: String

    /** Pixels the glyph is raised by in the font. */
    val ascent: Int

    /** The glyph's height in pixels. */
    val height: Int

    /** The text replaced by the glyph, such as `:smile:`. */
    val placeholders: List<String>

    /** The permission needed to use it in chat; empty for none. */
    val permission: String

    /** Whether the glyph cycles through animation frames. */
    val isAnimated: Boolean
}
