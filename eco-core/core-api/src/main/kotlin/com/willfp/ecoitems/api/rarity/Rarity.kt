package com.willfp.ecoitems.api.rarity

interface Rarity {
    val id: String

    /** Rarities with a higher weight win when several match an item. */
    val weight: Int

    /** The lore lines the rarity adds, with colour codes. */
    val lore: List<String>
}
