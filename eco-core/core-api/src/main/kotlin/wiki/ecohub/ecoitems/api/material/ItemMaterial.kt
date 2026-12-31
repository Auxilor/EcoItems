package wiki.ecohub.ecoitems.api.material

/** A material that parts are made from, and that fills the slots of modular items. */
interface ItemMaterial {
    /** The material's id. */
    val id: String

    /** The display name, with colour codes. */
    val name: String

    /** The lore lines shown on items made from it, with colour codes. */
    val lore: List<String>

    /** The tint as packed RGB. */
    val color: Int
}
