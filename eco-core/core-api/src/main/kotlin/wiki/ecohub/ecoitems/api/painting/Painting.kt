package wiki.ecohub.ecoitems.api.painting

/** A painting variant registered through the EcoItems datapack. */
interface Painting {
    /** The painting's id. */
    val id: String

    /** The texture path, `namespace:path`. */
    val texture: String

    /** Width in blocks, 1 to 16. */
    val width: Int

    /** Height in blocks, 1 to 16. */
    val height: Int

    /** The title shown on hover; null for none. */
    val title: String?

    /** The author shown on hover; null for none. */
    val author: String?
}
