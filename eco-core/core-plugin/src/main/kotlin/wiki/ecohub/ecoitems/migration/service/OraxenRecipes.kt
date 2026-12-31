package wiki.ecohub.ecoitems.migration.service

import java.io.File
import java.util.concurrent.ConcurrentHashMap
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.file.YamlConfiguration

private const val GRID_SIZE = 3
private const val EMPTY_ROW = "   "

private val COOKING_FILES = listOf(
    "furnace" to "furnace",
    "blasting" to "blast_furnace",
    "smoking" to "smoker",
    "campfire" to "campfire"
)

/**
 * Reads Oraxen/Nexo recipe files into item recipe sections.
 *
 * In `shapedRecipe`: Both dialects use _ (and plain spaces) for an empty slot.
 *
 * In `brewingRecipe`: input is the bottle in the lower slots, ingredient is the one on top.
 *
 * `ingredient`: An ingredient as one of our lookup strings, or null if it can't be converted.
 * Item tags have no single-item equivalent in a recipe slot.
 */
internal class OraxenRecipes(session: OraxenSession) {
    private val dialect = session.dialect
    private val result = session.result
    private val source = session.source

    /**
     * Every recipe, keyed by the id of the item it makes. Each entry is the set of
     * values that go under the item's recipes section.
     *
     * An item gets one recipe, so where a setup has several for the same result the
     * first wins and the rest are reported.
     *
     * Rotations and mirrors of one recipe are usually written out as separate
     * recipes, so duplicates are the norm rather than a mistake - counted and
     * reported once instead of once each.
     */
    fun loadRecipes(): Map<String, Map<String, Any>> {
        val collector = RecipeCollector(source.resolve("recipes"))

        if (collector.folder.isDirectory) {
            collector.load("shaped") { shapedRecipe(it) }
            collector.load("shapeless") { shapelessRecipe(it) }
            for ((fileName, type) in COOKING_FILES) {
                collector.load(fileName) { cookedRecipe(type, it) }
            }
            collector.load("stonecutting") { stonecuttingRecipe(it) }
            collector.load("brewing") { brewingRecipe(it) }
            collector.warnDuplicates()
        }

        return collector.recipes
    }

    private inner class RecipeCollector(val folder: File) {
        val recipes = ConcurrentHashMap<String, Map<String, Any>>()
        private var duplicates = 0

        fun load(fileName: String, build: (ConfigurationSection) -> Map<String, Any>?) {
            val file = folder.resolve("$fileName.yml")
            if (file.exists()) {
                val yaml = YamlConfiguration.loadConfiguration(file)
                for (name in yaml.getKeys(false)) {
                    yaml.getConfigurationSection(name)?.let { add(name, it, build) }
                }
            }
        }

        private fun add(
            name: String,
            recipe: ConfigurationSection,
            build: (ConfigurationSection) -> Map<String, Any>?
        ) {
            val resultId = recipe.getString("result.${dialect.itemRef}")
            val built = resultId?.let { build(recipe) }

            when {
                resultId == null -> {
                    result.warn("Recipe $name: only recipes resulting in a converted item are supported")
                }

                built == null -> {
                    result.warn("Recipe $name: an ingredient couldn't be converted, so it was skipped")
                }

                else -> {
                    val amount = recipe.getInt("result.amount", 1)
                    val entry = if (amount > 1) built + ("give-amount" to amount) else built
                    if (recipes.putIfAbsent(resultId, entry) != null) {
                        duplicates++
                    }
                }
            }
        }

        fun warnDuplicates() {
            if (duplicates > 0) {
                result.warn(
                    "Recipes: kept one recipe per item and skipped $duplicates others " +
                        "(rotated and mirrored variants don't need their own recipe here)"
                )
            }
        }
    }

    private fun shapedRecipe(recipe: ConfigurationSection): Map<String, Any>? {
        val shape = recipe.getStringList("shape").map { it.padEnd(GRID_SIZE) }.take(GRID_SIZE)
        val rows = shape + List(GRID_SIZE - shape.size) { EMPTY_ROW }
        val lookups = rows.flatMap { row -> row.take(GRID_SIZE).toList() }.map { char ->
            if (char == ' ' || char == '_') {
                "air"
            } else {
                ingredient(recipe.getConfigurationSection("ingredients.$char")) ?: "air"
            }
        }

        return if (shape.isEmpty() || lookups.all { it == "air" }) null else mapOf("recipe" to lookups)
    }

    private fun shapelessRecipe(recipe: ConfigurationSection): Map<String, Any>? {
        val ingredients = recipe.getConfigurationSection("ingredients")
        val parts = ingredients?.getKeys(false).orEmpty().mapNotNull { key ->
            ingredient(ingredients?.getConfigurationSection(key))
        }

        return if (parts.isEmpty()) null else mapOf("shapeless" to true, "recipe" to parts)
    }

    private fun cookedRecipe(type: String, recipe: ConfigurationSection): Map<String, Any>? =
        ingredient(recipe.getConfigurationSection("input"))?.let { input ->
            buildMap {
                this["type"] = type
                this["input"] = input
                if (recipe.contains("cookingTime")) {
                    this["cook-time"] = recipe.getInt("cookingTime")
                }
                if (recipe.contains("experience")) {
                    this["experience"] = recipe.getDouble("experience")
                }
            }
        }

    private fun stonecuttingRecipe(recipe: ConfigurationSection): Map<String, Any>? =
        ingredient(recipe.getConfigurationSection("input"))?.let { mapOf("type" to "stonecutter", "input" to it) }

    private fun brewingRecipe(recipe: ConfigurationSection): Map<String, Any>? {
        val base = ingredient(recipe.getConfigurationSection("input"))
        val addition = base?.let { ingredient(recipe.getConfigurationSection("ingredient")) }

        return if (base != null && addition != null) {
            mapOf("type" to "brewing_stand", "base" to base, "ingredient" to addition)
        } else {
            null
        }
    }

    private fun ingredient(section: ConfigurationSection?): String? {
        val reference = section?.getString(dialect.itemRef)
        val item = if (reference != null) "ecoitems:$reference" else section?.getString("minecraft_type")?.lowercase()
        val amount = section?.getInt("amount", 1) ?: 1

        return if (item != null && amount > 1) "$item $amount" else item
    }
}
