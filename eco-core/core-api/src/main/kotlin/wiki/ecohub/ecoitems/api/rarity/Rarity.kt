package wiki.ecohub.ecoitems.api.rarity

/** An item rarity, adding lore to the items it applies to. */
interface Rarity {
    /** The rarity's id. */
    val id: String

    /** Rarities with a higher weight win when several match an item. */
    val weight: Int

    /** The lore lines the rarity adds, with colour codes. */
    val lore: List<String>
}
