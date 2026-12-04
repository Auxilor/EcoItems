package com.willfp.ecoitems.items.integration

import com.willfp.ecoitems.items.service.EcoItem
import com.willfp.ecoitems.materials.service.MaterialService
import org.bukkit.NamespacedKey
import org.bukkit.inventory.ItemStack
import wiki.ecohub.config.Config
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.game.item.Items
import wiki.ecohub.game.item.lookup.EmptyTestableItem
import wiki.ecohub.game.item.lookup.TestableItem
import wiki.ecohub.modules.recipe.workstation.AnvilRecipe
import wiki.ecohub.modules.recipe.workstation.BrewingRecipe
import wiki.ecohub.modules.recipe.workstation.SmeltingRecipe
import wiki.ecohub.modules.recipe.workstation.SmeltingType
import wiki.ecohub.modules.recipe.workstation.SmithingRecipe
import wiki.ecohub.modules.recipe.workstation.StonecuttingRecipe
import wiki.ecohub.modules.recipe.workstation.WorkstationRecipe

/**
 * Non-crafting-table recipes, registered against eco's shared workstation recipe
 * registry - eco itself owns the listeners that match them, so registering here is
 * all that's needed for the recipe to work in-game.
 *
 * Ingredient key names deliberately mirror EcoCrafting's so a recipe reads the same
 * in either plugin. Villager trading and grindstones stay EcoCrafting-exclusive, as
 * do the extras EcoItems doesn't carry (conditions, effects, prices, locking, and
 * the recipe book) - those keys are simply ignored if present.
 */

/** An ingredient: the predicate used to match it, and the item shown for it in vanilla UIs. */
private data class Ingredient(
    val testable: TestableItem,
    val display: ItemStack
)

private val SMELTING_TYPES = mapOf(
    "furnace" to SmeltingType.FURNACE,
    "blast_furnace" to SmeltingType.BLAST_FURNACE,
    "smoker" to SmeltingType.SMOKER,
    "campfire" to SmeltingType.CAMPFIRE
)

/** Registers items' recipes at workstations other than the crafting table. */
class WorkstationRecipeRegistrar(
    private val plugin: EcoPlugin,
    private val materials: MaterialService,
    private val permissions: WorkstationRecipePermissions
) {
    /**
     * Register this item's recipe at [workstation], reading its ingredients from the item's
     * recipes section. Does nothing if an ingredient doesn't resolve - a half-registered
     * recipe would match on the wrong items, so a bad lookup drops the whole recipe.
     */
    fun register(item: EcoItem, workstation: String, recipeConfig: Config): Unit = with(item) {
        val usesMaterial = recipeConfig.getKeys(false).any { recipeConfig.getStringOrNull(it) == "material" }
        val materialItems = materials.getMaterials().flatMap { it.items }

        if (!usesMaterial) {
            registerWorkstationRecipe(workstation, recipeConfig, id, materialItem = null)
        } else if (materialItems.isEmpty()) {
            plugin.logger.warning("Item ${id.key} uses any material in its recipe, but no materials are loaded")
        } else {
            materialItems.forEachIndexed { index, materialItem ->
                val recipeKey = plugin.createNamespacedKey("${id.key}_material_$index")
                registerWorkstationRecipe(workstation, recipeConfig, recipeKey, materialItem)
            }
        }
    }

    private fun EcoItem.registerWorkstationRecipe(
        workstation: String,
        recipeConfig: Config,
        recipeKey: NamespacedKey,
        materialItem: TestableItem?
    ) {
        val output = itemStack.apply {
            amount = recipeConfig.getIntOrNull("give-amount") ?: 1
        }

        val permission = recipeConfig.getStringOrNull("permission")?.takeIf { it.isNotBlank() }
        val smeltingType = SMELTING_TYPES[workstation]

        val recipe: WorkstationRecipe = when {
            smeltingType != null -> {
                val input = ingredient(recipeConfig, "input", materialItem) ?: return

                SmeltingRecipe.builder(recipeKey, output, input.testable, smeltingType)
                    .inputDisplay(input.display)
                    // -1 keeps the per-workstation vanilla default.
                    .cookTime(recipeConfig.getIntOrNull("cook-time") ?: -1)
                    .experience(recipeConfig.getStringOrNull("experience")?.toFloatOrNull() ?: 0f)
                    .also { builder -> permission?.let { builder.permission(it) } }
                    .build()
            }

            workstation == "stonecutter" -> {
                val input = ingredient(recipeConfig, "input", materialItem) ?: return

                StonecuttingRecipe.builder(recipeKey, output, input.testable)
                    .inputDisplay(input.display)
                    .also { builder -> permission?.let { builder.permission(it) } }
                    .build()
            }

            workstation == "smithing_table" -> {
                val template = ingredient(recipeConfig, "template", materialItem) ?: return
                val base = ingredient(recipeConfig, "base", materialItem) ?: return
                val addition = ingredient(recipeConfig, "addition", materialItem) ?: return

                SmithingRecipe.builder(recipeKey, output)
                    .template(template.testable, template.display)
                    .base(base.testable, base.display)
                    .addition(addition.testable, addition.display)
                    .also { builder -> permission?.let { builder.permission(it) } }
                    .build()
            }

            workstation == "anvil" -> {
                val base = ingredient(recipeConfig, "base", materialItem) ?: return
                // The second anvil slot is optional - no material means the base alone matches.
                val material = if (recipeConfig.getStringOrNull("material")?.isNotBlank() == true) {
                    ingredient(recipeConfig, "material", materialItem) ?: return
                } else {
                    null
                }

                // No result-name: the result is the item, which carries its own name.
                AnvilRecipe.builder(recipeKey, output, base.testable)
                    .baseDisplay(base.display)
                    .material(material?.testable)
                    .materialDisplay(material?.display)
                    .repairCost(recipeConfig.getIntOrNull("repair-cost") ?: 1)
                    .also { builder -> permission?.let { builder.permission(it) } }
                    .build()
            }

            workstation == "brewing_stand" -> {
                val base = ingredient(recipeConfig, "base", materialItem) ?: return
                val brewingIngredient = ingredient(recipeConfig, "ingredient", materialItem) ?: return

                BrewingRecipe.builder(recipeKey, output, base = base.testable, ingredient = brewingIngredient.testable)
                    .brewTime(recipeConfig.getIntOrNull("brew-time") ?: 400)
                    .also { builder -> permission?.let { builder.permission(it) } }
                    .build()
            }

            else -> {
                plugin.logger.warning(
                    "Item ${id.key} has an unknown recipe type '$workstation', so its recipe was skipped " +
                            "(valid: ${WORKSTATIONS.sorted().joinToString(", ")})"
                )
                return
            }
        }

        recipe.register()
        permissions.track(recipe)
    }

    /**
     * Look up the ingredient at [key], warning and returning null if it doesn't resolve. "material" is
     * [materialItem]: vanilla stations only match exact items, so each material item gets its own recipe.
     */
    private fun EcoItem.ingredient(recipeConfig: Config, key: String, materialItem: TestableItem?): Ingredient? {
        val lookup = recipeConfig.getStringOrNull(key)

        if (lookup.isNullOrBlank()) {
            plugin.logger.warning("Item ${id.key} is missing '$key' for its recipe, so the recipe was skipped")
            return null
        }

        val testable = if (lookup == "material") materialItem ?: EmptyTestableItem() else Items.lookup(lookup)

        if (testable is EmptyTestableItem) {
            plugin.logger.warning("Item ${id.key} has an invalid recipe $key '$lookup', so the recipe was skipped")
            return null
        }

        return Ingredient(testable, testable.getItem().clone())
    }

    companion object {
        /** Every workstation an item's recipe type may name. */
        val WORKSTATIONS = SMELTING_TYPES.keys +
            setOf("crafting_table", "stonecutter", "smithing_table", "anvil", "brewing_stand")
    }
}
