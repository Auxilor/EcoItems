package com.willfp.ecoitems.recipes.service

import com.willfp.ecoitems.api.recipe.RecipesManager
import com.willfp.ecoitems.api.recipe.StandaloneRecipe as ApiStandaloneRecipe
import com.willfp.ecoitems.core.registry.ConfigDrivenRegistry

/** Lookups over the loaded standalone recipes, and whether each registered. */
class RecipeService(
    private val registry: ConfigDrivenRegistry<StandaloneRecipe>,
    private val registrar: StandaloneRecipeRegistrar
) : RecipesManager {
    override fun getRecipes(): Collection<StandaloneRecipe> = registry.all()

    override fun getRecipe(id: String): StandaloneRecipe? = registry.find(id)

    override fun isRegistered(recipe: ApiStandaloneRecipe): Boolean = registrar.isRegistered(recipe.id)
}
