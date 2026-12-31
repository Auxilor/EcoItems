package wiki.ecohub.ecoitems.items.integration

import wiki.ecohub.ecoitems.items.service.EcoItem
import wiki.ecohub.ecoitems.materials.service.MaterialService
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

/** What every recipe builder needs: where the config is, what it makes, and who may use it. */
private class RecipeContext(
    val itemKey: String,
    val config: Config,
    val key: NamespacedKey,
    val output: ItemStack,
    val permission: String?,
    val materialItem: TestableItem?
)

private inline fun <T> T.withPermission(permission: String?, set: T.(String) -> T): T =
    if (permission != null) set(permission) else this

private const val DEFAULT_COOK_TIME = -1
private const val DEFAULT_BREW_TIME = 400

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

/**
 * Registers items' recipes at workstations other than the crafting table.
 *
 * `DEFAULT_COOK_TIME`: -1 keeps the per-workstation vanilla default.
 *
 * In `anvil`: The second anvil slot is optional - no material means the base alone matches.
 *
 * In `registerWorkstationRecipe`: No result-name: the result is the item, which carries its own name.
 *
 * `ingredient`: Look up the ingredient at `key`, warning and returning null if it doesn't resolve.
 * "material" is the context's material item: vanilla stations only match exact items, so each
 * material item gets its own recipe.
 */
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
        val context = RecipeContext(
            itemKey = id.key,
            config = recipeConfig,
            key = recipeKey,
            output = output,
            permission = recipeConfig.getStringOrNull("permission")?.takeIf { it.isNotBlank() },
            materialItem = materialItem
        )
        val smeltingType = SMELTING_TYPES[workstation]

        val recipe: WorkstationRecipe? = when {
            smeltingType != null -> smelting(context, smeltingType)
            workstation == "stonecutter" -> stonecutting(context)
            workstation == "smithing_table" -> smithing(context)
            workstation == "anvil" -> anvil(context)
            workstation == "brewing_stand" -> brewing(context)
            else -> null.also {
                plugin.logger.warning(
                    "Item ${id.key} has an unknown recipe type '$workstation', so its recipe was skipped " +
                        "(valid: ${WORKSTATIONS.sorted().joinToString(", ")})"
                )
            }
        }

        if (recipe != null) {
            recipe.register()
            permissions.track(recipe)
        }
    }

    private fun smelting(context: RecipeContext, type: SmeltingType): WorkstationRecipe? {
        val input = ingredient(context, "input")
        val wantsFuel = context.config.getStringOrNull("required-fuel") != null
        val requiredFuel = if (input != null && wantsFuel) ingredient(context, "required-fuel") else null

        val hasFuel = !wantsFuel || requiredFuel != null

        return if (input != null && hasFuel) {
            SmeltingRecipe.builder(context.key, context.output, input.testable, type)
                .inputDisplay(input.display)
                .cookTime(context.config.getIntOrNull("cook-time") ?: DEFAULT_COOK_TIME)
                .experience(context.config.getStringOrNull("experience")?.toFloatOrNull() ?: 0f)
                .also { builder -> if (requiredFuel != null) builder.requiredFuel(requiredFuel.testable) }
                .withPermission(context.permission) { permission(it) }
                .build()
        } else {
            null
        }
    }

    private fun stonecutting(context: RecipeContext): WorkstationRecipe? =
        ingredient(context, "input")?.let { input ->
            StonecuttingRecipe.builder(context.key, context.output, input.testable)
                .inputDisplay(input.display)
                .withPermission(context.permission) { permission(it) }
                .build()
        }

    private fun smithing(context: RecipeContext): WorkstationRecipe? {
        val template = ingredient(context, "template")
        val base = template?.let { ingredient(context, "base") }
        val addition = base?.let { ingredient(context, "addition") }

        return if (template != null && base != null && addition != null) {
            SmithingRecipe.builder(context.key, context.output)
                .template(template.testable, template.display)
                .base(base.testable, base.display)
                .addition(addition.testable, addition.display)
                .withPermission(context.permission) { permission(it) }
                .build()
        } else {
            null
        }
    }

    private fun anvil(context: RecipeContext): WorkstationRecipe? {
        val base = ingredient(context, "base")
        val wantsMaterial = context.config.getStringOrNull("material")?.isNotBlank() == true
        val material = if (base != null && wantsMaterial) ingredient(context, "material") else null

        return if (base != null && (!wantsMaterial || material != null)) {
            AnvilRecipe.builder(context.key, context.output, base.testable)
                .baseDisplay(base.display)
                .material(material?.testable)
                .materialDisplay(material?.display)
                .repairCost(context.config.getIntOrNull("repair-cost") ?: 1)
                .withPermission(context.permission) { permission(it) }
                .build()
        } else {
            null
        }
    }

    private fun brewing(context: RecipeContext): WorkstationRecipe? {
        val base = ingredient(context, "base")
        val brewingIngredient = base?.let { ingredient(context, "ingredient") }
        val wantsFuel = context.config.getStringOrNull("required-fuel") != null
        val requiredFuel = if (brewingIngredient != null && wantsFuel) ingredient(context, "required-fuel") else null

        val hasFuel = !wantsFuel || requiredFuel != null

        return if (base != null && brewingIngredient != null && hasFuel) {
            BrewingRecipe.builder(
                context.key,
                context.output,
                base = base.testable,
                ingredient = brewingIngredient.testable
            )
                .brewTime(context.config.getIntOrNull("brew-time") ?: DEFAULT_BREW_TIME)
                .fuelCost(context.config.getIntOrNull("fuel-cost") ?: BrewingRecipe.DEFAULT_FUEL_COST)
                .also { builder -> if (requiredFuel != null) builder.requiredFuel(requiredFuel.testable) }
                .withPermission(context.permission) { permission(it) }
                .build()
        } else {
            null
        }
    }

    private fun ingredient(context: RecipeContext, key: String): Ingredient? {
        val lookup = context.config.getStringOrNull(key)
        val testable = when {
            lookup.isNullOrBlank() -> null
            lookup == "material" -> context.materialItem ?: EmptyTestableItem()
            else -> Items.lookup(lookup)
        }

        when {
            testable == null -> plugin.logger.warning(
                "Item ${context.itemKey} is missing '$key' for its recipe, so the recipe was skipped"
            )

            testable is EmptyTestableItem -> plugin.logger.warning(
                "Item ${context.itemKey} has an invalid recipe $key '${lookup.orEmpty()}', so the recipe was skipped"
            )

            else -> Unit
        }

        return testable?.takeUnless { it is EmptyTestableItem }?.let { Ingredient(it, it.getItem().clone()) }
    }

    companion object {
        /** Every workstation an item's recipe type may name. */
        val WORKSTATIONS = SMELTING_TYPES.keys +
            setOf("crafting_table", "stonecutter", "smithing_table", "anvil", "brewing_stand")
    }
}
