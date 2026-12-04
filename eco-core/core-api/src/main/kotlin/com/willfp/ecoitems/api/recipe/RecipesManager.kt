package com.willfp.ecoitems.api.recipe

interface RecipesManager {
    fun getRecipes(): Collection<StandaloneRecipe>

    fun getRecipe(id: String): StandaloneRecipe?

    /** Whether [recipe] is registered with the server; false when it failed or is over the free limit. */
    fun isRegistered(recipe: StandaloneRecipe): Boolean
}
