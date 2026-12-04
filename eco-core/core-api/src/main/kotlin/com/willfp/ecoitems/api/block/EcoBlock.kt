package com.willfp.ecoitems.api.block

/** A custom block, placed from the item of the same id. */
interface EcoBlock {
    val id: String

    /** Break time hardness, as vanilla's; negative for unbreakable. */
    val hardness: Double

    /** The light level it gives off, 0 to 15. */
    val light: Int
}
