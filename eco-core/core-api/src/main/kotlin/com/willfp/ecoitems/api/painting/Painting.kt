package com.willfp.ecoitems.api.painting

/** A painting variant registered through the EcoItems datapack. */
interface Painting {
    val id: String

    /** The texture path, `namespace:path`. */
    val texture: String

    /** Width in blocks, 1 to 16. */
    val width: Int

    /** Height in blocks, 1 to 16. */
    val height: Int

    val title: String?

    val author: String?
}
