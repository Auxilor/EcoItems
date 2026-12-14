package com.willfp.ecoitems.recipes.integration

import com.willfp.ecoitems.core.error.LoadContext
import com.willfp.ecoitems.core.premium.PremiumFeature
import com.willfp.ecoitems.core.premium.PremiumFeatures
import com.willfp.ecoitems.core.registry.ConfigLoader
import com.willfp.ecoitems.recipes.service.StandaloneRecipe
import com.willfp.ecoitems.recipes.service.StandaloneRecipeRegistrar
import wiki.ecohub.config.Config

/**
 * Deprecated: standalone recipes in the recipes/ folder, which craft any item rather
 * than an EcoItem. Kept loading so existing setups keep working, but no longer
 * documented and deliberately silent - it never logs, so a server that isn't using
 * it never hears about it.
 *
 * Give the item its own config with a recipe instead; see WorkstationRecipeRegistrar.
 */
class StandaloneRecipeLoader(
    private val premium: PremiumFeatures,
    private val registrar: StandaloneRecipeRegistrar
) : ConfigLoader<StandaloneRecipe> {
    override fun load(id: String, config: Config, context: LoadContext): StandaloneRecipe? {
        if (!registrar.isRegistered(id) && registrar.size >= PremiumFeatures.FREE_LIMIT &&
            premium.isLocked(PremiumFeature.RECIPE_LIMIT, id)
        ) {
            return null
        }

        val recipe = StandaloneRecipe(
            id = id,
            result = config.getString("result"),
            giveAmount = if (config.has("recipe-give-amount")) config.getInt("recipe-give-amount") else null,
            recipe = config.getStrings("recipe"),
            permission = config.getStringOrNull("permission"),
            shapeless = config.getBool("shapeless")
        )
        registrar.register(recipe)
        return recipe
    }
}
