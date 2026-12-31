package wiki.ecohub.ecoitems.api.recipe

/** Looks up standalone recipes. */
interface RecipesManager {
    /** Every loaded standalone recipe. */
    fun getRecipes(): Collection<StandaloneRecipe>

    /** The standalone recipe with this id; null when none is loaded. */
    fun getRecipe(id: String): StandaloneRecipe?

    /** Whether [recipe] is registered with the server; false when it failed or is over the free limit. */
    fun isRegistered(recipe: StandaloneRecipe): Boolean
}
