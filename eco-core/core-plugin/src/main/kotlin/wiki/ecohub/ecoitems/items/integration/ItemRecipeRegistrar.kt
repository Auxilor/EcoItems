package wiki.ecohub.ecoitems.items.integration

import wiki.ecohub.ecoitems.items.service.EcoItem
import java.util.concurrent.ConcurrentHashMap
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.modules.recipe.crafting.Recipes
import wiki.ecohub.modules.recipe.crafting.CraftingRecipe
import wiki.ecohub.modules.recipe.workstation.WorkstationRecipes

/**
 * Registers each item's recipe once every item has loaded, so ingredients naming other EcoItems
 * resolve regardless of load order, and removes them again before the next reload.
 *
 * In `register`: Having a recipe is what makes an item craftable. craftable is kept only
 * so existing configs that switch it off still switch it off.
 *
 * In `register`: The recipe lives in its own section, keyed the same way as EcoCrafting so
 * a recipe reads the same in either plugin. It's called recipes rather than
 * recipe because item.recipe is already the crafting grid below.
 *
 * In `register`: The original flat layout, kept working for configs written before the
 * recipes section existed. Crafting tables only.
 */
class ItemRecipeRegistrar(
    private val plugin: EcoPlugin,
    private val workstations: WorkstationRecipeRegistrar,
    private val permissions: WorkstationRecipePermissions
) {
    private val craftingRecipes = ConcurrentHashMap<String, CraftingRecipe>()

    /**
     * Drop our old workstation recipes so deleted items don't leave one behind.
     * Scoped to our own namespace - the registry is shared with other plugins -
     * and taken from a real key so it always matches the ones we register.
     */
    fun registerAll(items: Collection<EcoItem>) {
        permissions.clear()

        WorkstationRecipes.clear(plugin.createNamespacedKey("recipe").namespace)

        for (item in items) {
            register(item)
        }
    }

    fun unregisterAll() {
        for (recipe in craftingRecipes.values) {
            Recipes.unregister(recipe)
        }
        craftingRecipes.clear()
    }

    private fun register(item: EcoItem) {
        val config = item.config

        if (config.has("item.craftable") && !config.getBool("item.craftable")) return

        val recipeConfig = config.getSubsectionOrNull("item.recipes")

        if (recipeConfig != null) {
            val type = recipeConfig.getStringOrNull("type")?.lowercase() ?: "crafting_table"

            if (type == "crafting_table") {
                registerCraftingRecipe(
                    item,
                    CraftingRecipeSettings(
                        recipeConfig.getStrings("recipe"),
                        recipeConfig.getStringOrNull("permission"),
                        recipeConfig.getBool("shapeless"),
                        recipeConfig.getIntOrNull("give-amount") ?: 1
                    )
                )
            } else {
                workstations.register(item, type, recipeConfig)
            }

            return
        }

        registerCraftingRecipe(
            item,
            CraftingRecipeSettings(
                config.getStrings("item.recipe"),
                config.getStringOrNull("item.crafting-permission"),
                config.getBool("item.shapeless"),
                config.getIntOrNull("item.recipe-give-amount") ?: 1
            )
        )
    }

    private fun registerCraftingRecipe(item: EcoItem, settings: CraftingRecipeSettings) {
        if (settings.recipe.isEmpty()) return

        val recipe = Recipes.createAndRegisterRecipe(
            plugin,
            item.id.key,
            item.itemStack.apply { amount = settings.giveAmount },
            settings.recipe,
            settings.permission,
            settings.shapeless
        ) ?: return
        craftingRecipes[item.id.key] = recipe
    }

    private data class CraftingRecipeSettings(
        val recipe: List<String>,
        val permission: String?,
        val shapeless: Boolean,
        val giveAmount: Int
    )
}
