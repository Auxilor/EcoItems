package com.willfp.ecoitems.recipes.service

/** A recipe from the deprecated recipes/ folder, which crafts any item rather than an EcoItem. */
data class StandaloneRecipe(
    val id: String,
    val result: String,
    val giveAmount: Int?,
    val recipe: List<String>,
    val permission: String?,
    val shapeless: Boolean
)
