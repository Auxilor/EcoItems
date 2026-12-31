package wiki.ecohub.ecoitems.api.recipe

/** A crafting recipe from the recipes folder, not tied to an item. */
interface StandaloneRecipe {
    /** The recipe's id. */
    val id: String

    /** The result, as an item lookup string. */
    val result: String

    /** The result amount; null for the result's own amount. */
    val giveAmount: Int?

    /** The ingredients as lookup strings: nine for shaped recipes, any number for shapeless ones. */
    val recipe: List<String>

    /** The permission needed to craft it; null for none. */
    val permission: String?

    /** Whether the recipe is shapeless. */
    val shapeless: Boolean
}
