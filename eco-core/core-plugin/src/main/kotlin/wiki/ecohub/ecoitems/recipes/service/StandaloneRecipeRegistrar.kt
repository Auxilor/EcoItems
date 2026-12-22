package wiki.ecohub.ecoitems.recipes.service

import java.util.concurrent.ConcurrentHashMap
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.game.item.Items
import wiki.ecohub.modules.recipe.crafting.Recipes

/** Registers standalone recipes with the server, and removes them before the next reload. */
class StandaloneRecipeRegistrar(private val plugin: EcoPlugin) {
    private val registeredIds: MutableSet<String> = ConcurrentHashMap.newKeySet()

    val size: Int
        get() = registeredIds.size

    fun isRegistered(id: String): Boolean = id in registeredIds

    /**
     * Recipe registration touches the server's recipe manager, which on
     * Folia belongs to the global region.
     *
     * The give amount is a legacy option.
     */
    fun register(recipe: StandaloneRecipe) {
        registeredIds.add(recipe.id)
        val item = Items.lookup(recipe.result).getItem().clone()

        if (recipe.giveAmount != null) {
            item.amount = recipe.giveAmount
        }

        plugin.scheduler.global().run {
            if (recipe.recipe.isNotEmpty() && !item.type.isAir) {
                Recipes.createAndRegisterRecipe(
                    plugin,
                    recipe.id,
                    item,
                    recipe.recipe,
                    recipe.permission,
                    recipe.shapeless
                )
            }
        }
    }

    fun unregisterAll() {
        for (id in registeredIds) {
            Recipes.unregister(plugin.createNamespacedKey(id))
        }
        registeredIds.clear()
    }
}
