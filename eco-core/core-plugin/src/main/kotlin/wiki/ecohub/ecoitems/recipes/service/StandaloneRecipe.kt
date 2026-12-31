package wiki.ecohub.ecoitems.recipes.service

import wiki.ecohub.ecoitems.api.recipe.StandaloneRecipe as ApiStandaloneRecipe

/** A recipe from the deprecated recipes/ folder, which crafts any item rather than an EcoItem. */
data class StandaloneRecipe(
    override val id: String,
    override val result: String,
    override val giveAmount: Int?,
    override val recipe: List<String>,
    override val permission: String?,
    override val shapeless: Boolean
) : ApiStandaloneRecipe
