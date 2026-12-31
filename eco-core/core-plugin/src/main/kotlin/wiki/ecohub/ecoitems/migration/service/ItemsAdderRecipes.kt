package wiki.ecohub.ecoitems.migration.service

import java.util.concurrent.ConcurrentHashMap
import org.bukkit.configuration.ConfigurationSection

private const val GRID_SIZE = 3
private const val EMPTY_ROW = "   "

private fun lookup(raw: String?): String? {
    val value = raw?.run { trim().takeIf { it.isNotEmpty() } }

    return when {
        value == null -> null
        ":" !in value -> value.lowercase()
        value.substringBefore(":").equals("minecraft", ignoreCase = true) -> value.substringAfterLast(":").lowercase()
        else -> "ecoitems:${value.substringAfterLast(":")}"
    }
}

private fun itemId(raw: String?): String? = raw?.trim()?.takeIf { it.isNotEmpty() }?.substringAfterLast(":")

private fun cooked(type: String, input: String, recipe: ConfigurationSection): Map<String, Any> = buildMap {
    this["type"] = type
    this["input"] = input
    if (recipe.contains("exp")) {
        this["experience"] = recipe.getDouble("exp")
    }
    if (recipe.contains("cook_time")) {
        this["cook-time"] = recipe.getInt("cook_time")
    }
}

private fun campfire(recipe: ConfigurationSection): Map<String, Any>? =
    lookup(recipe.getString("ingredient.item"))?.let { cooked(type = "campfire", input = it, recipe = recipe) }

private fun smithing(recipe: ConfigurationSection): Map<String, Any>? {
    val base = lookup(recipe.getString("base"))
    val addition = lookup(recipe.getString("addition"))
    val template = lookup(recipe.getString("template"))

    return if (base != null && addition != null && template != null) {
        mapOf("type" to "smithing_table", "template" to template, "base" to base, "addition" to addition)
    } else {
        null
    }
}

private fun brewing(recipe: ConfigurationSection): Map<String, Any>? {
    val base = lookup(recipe.getString("base.item"))
    val ingredient = lookup(recipe.getString("ingredient.item"))

    return if (base != null && ingredient != null) {
        buildMap {
            this["type"] = "brewing_stand"
            this["base"] = base
            this["ingredient"] = ingredient
            if (recipe.contains("brew_time")) {
                this["brew-time"] = recipe.getInt("brew_time")
            }
        }
    } else {
        null
    }
}

private fun stonecutter(recipe: ConfigurationSection): Map<String, Any>? =
    lookup(recipe.getString("ingredient.item"))?.let { mapOf("type" to "stonecutter", "input" to it) }

private fun shapeless(ingredients: ConfigurationSection): Map<String, Any>? =
    ingredients.getKeys(false).mapNotNull { lookup(ingredients.getString(it)) }
        .takeIf { it.isNotEmpty() }
        ?.let { mapOf("shapeless" to true, "recipe" to it) }

private fun shaped(recipe: ConfigurationSection, ingredients: ConfigurationSection): Map<String, Any>? {
    val rows = recipe.getStringList("pattern").take(GRID_SIZE).map { it.padEnd(GRID_SIZE).take(GRID_SIZE) }
    val grid = rows + List(GRID_SIZE - rows.size) { EMPTY_ROW }
    val slots = grid.flatMap { row ->
        row.map { char ->
            val key = char.toString()
            if (ingredients.contains(key)) lookup(ingredients.getString(key)) ?: "air" else "air"
        }
    }

    return if (rows.isEmpty() || slots.all { it == "air" }) null else mapOf("recipe" to slots)
}

/**
 * ItemsAdder recipes, which live in a `recipes:` section alongside the items
 * rather than on the item itself. They're collected up front, keyed by the item
 * each one produces, so an item can pick its recipe up whichever file it came from.
 *
 * IA allows several recipes per item; we take the first and skip the rest, since
 * an EcoItem has one recipe. Anvil repairs are skipped entirely - they restore
 * durability rather than produce an item, so they have no equivalent here.
 *
 * Rotations and mirrors of one recipe are usually written out as extra patterns
 * or extra recipes, so these are the norm rather than mistakes - counted and
 * reported once at the end instead of once each.
 *
 * In `crafting`: IA writes each rotation as pattern_2, pattern_3, and so on.
 *
 * In `shaped`: IA patterns can be smaller than 3x3 (a 2x2 recipe is two rows of two),
 * so pad them out to the 9 slots our recipes always use. X is IA's empty slot, but
 * only if it isn't a declared ingredient.
 *
 * `lookup`: The item an ingredient refers to, as one of our lookup strings.
 *
 * `itemId`: IA results are namespaced; our ids are the bare item name.
 */
internal class ItemsAdderRecipes(private val result: MigrationResult) {
    private val byItem = ConcurrentHashMap<String, Map<String, Any>>()

    private var duplicates = 0
    private var extraPatterns = 0

    operator fun get(itemId: String): Map<String, Any>? = byItem[itemId]

    /** Report what was collapsed, once the whole setup has been read. */
    fun finish() {
        if (duplicates > 0) {
            result.warn(
                "Recipes: kept one recipe per item and skipped $duplicates others " +
                    "(rotated and mirrored variants don't need their own recipe here)"
            )
        }
        if (extraPatterns > 0) {
            result.warn("Recipes: used the first pattern of $extraPatterns recipes that had several")
        }
    }

    fun load(section: ConfigurationSection) {
        for (type in section.getKeys(false)) {
            val group = section.getConfigurationSection(type)
            val recipes = group?.getKeys(false).orEmpty().mapNotNull { name ->
                group?.getConfigurationSection(name)?.let { name to it }
            }

            for ((name, recipe) in recipes) {
                if (!recipe.contains("enabled") || recipe.getBoolean("enabled")) {
                    loadRecipe(type, name, recipe)
                }
            }
        }
    }

    private fun loadRecipe(type: String, name: String, recipe: ConfigurationSection) {
        val built = if (type == "anvil_repair") {
            result.warn("Recipe $name: anvil repairs have no EcoItems equivalent and were skipped")
            null
        } else {
            build(type, name, recipe)
        }
        val itemId = built?.let { itemId(recipe.getString("result.item")) }

        if (built != null && itemId == null) {
            result.warn("Recipe $name: only recipes resulting in a converted item are supported")
        }

        if (built != null && itemId != null) {
            val extras = buildMap {
                recipe.getString("permission")?.takeIf { it.isNotBlank() }?.let { this["permission"] = it }
                recipe.getInt("result.amount", 1).takeIf { it > 1 }?.let { this["give-amount"] = it }
            }

            if (byItem.putIfAbsent(itemId, built + extras) != null) {
                duplicates++
            }
        }
    }

    private fun build(type: String, name: String, recipe: ConfigurationSection): Map<String, Any>? = when (type) {
        "crafting_table" -> crafting(recipe)
        "cooking" -> cooking(name, recipe)
        "campfire_cooking" -> campfire(recipe)
        "smithing" -> smithing(recipe)
        "brewing" -> brewing(recipe)
        "stonecutter" -> stonecutter(recipe)
        else -> null.also { result.warn("Recipe $name: recipe type '$type' is not supported and was skipped") }
    }

    private fun crafting(recipe: ConfigurationSection): Map<String, Any>? {
        val ingredients = recipe.getConfigurationSection("ingredients")
        val isShapeless = recipe.getBoolean("shapeless")

        if (ingredients != null && !isShapeless && recipe.getKeys(false).any { it.startsWith("pattern_") }) {
            extraPatterns++
        }

        return when {
            ingredients == null -> null
            isShapeless -> shapeless(ingredients)
            else -> shaped(recipe, ingredients)
        }
    }

    private fun cooking(name: String, recipe: ConfigurationSection): Map<String, Any>? {
        val input = lookup(recipe.getString("ingredient.item"))
        val machines = recipe.getStringList("machines")

        if (input != null && machines.size > 1) {
            result.warn("Recipe $name: imported as ${machines.first().lowercase()} only, an item can have one recipe")
        }

        val type = when (machines.firstOrNull()?.uppercase()) {
            "BLAST_FURNACE" -> "blast_furnace"
            "SMOKER" -> "smoker"
            "CAMPFIRE" -> "campfire"
            else -> "furnace"
        }

        return input?.let { cooked(type = type, input = it, recipe = recipe) }
    }
}
