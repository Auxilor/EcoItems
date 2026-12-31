package wiki.ecohub.ecoitems.items.integration

import wiki.ecohub.ecoitems.core.error.LoadReport
import wiki.ecohub.ecoitems.core.premium.PremiumFeatures
import wiki.ecohub.ecoitems.core.registry.CategoryOptions
import wiki.ecohub.ecoitems.core.registry.ConfigDrivenRegistry
import wiki.ecohub.ecoitems.items.service.EcoItem
import wiki.ecohub.ecoitems.items.service.EcoItemService
import wiki.ecohub.ecoitems.materials.integration.MaterialHolders
import wiki.ecohub.ecoitems.materials.integration.MaterialLoader
import wiki.ecohub.ecoitems.materials.service.Material
import wiki.ecohub.ecoitems.materials.service.MaterialItems
import wiki.ecohub.ecoitems.materials.service.MaterialService
import wiki.ecohub.ecoitems.materials.service.ModularItemService
import wiki.ecohub.ecoitems.paintings.service.PaintingService
import wiki.ecohub.ecoitems.rarity.service.RarityService
import wiki.ecohub.ecoitems.recipes.integration.StandaloneRecipeLoader
import wiki.ecohub.ecoitems.recipes.service.RecipeService
import wiki.ecohub.ecoitems.recipes.service.StandaloneRecipe
import wiki.ecohub.ecoitems.recipes.service.StandaloneRecipeRegistrar
import wiki.ecohub.ecoitems.sounds.service.SoundService
import wiki.ecohub.config.LegacyLocation
import wiki.ecohub.core.plugin.EcoPlugin

/** Wires items, the materials they are built from, and their recipes, so the composition root stays small. */
class ItemComponents(
    plugin: EcoPlugin,
    premium: PremiumFeatures,
    report: LoadReport,
    rarities: RarityService,
    paintings: PaintingService,
    sounds: SoundService
) {
    private val loader: EcoItemLoader = EcoItemLoader(
        plugin,
        premium,
        ItemTemplates(plugin),
        rarities,
        EcoItemStackFactory(plugin, premium, PendingRegistrations(paintings, sounds, premium.freeVersion)),
        ::itemService
    )

    val registry: ConfigDrivenRegistry<EcoItem> = ConfigDrivenRegistry(
        id = "item",
        directory = "items",
        displayName = "items",
        loader = loader,
        report = report,
        options = CategoryOptions(
            legacyLocation = LegacyLocation(filename = "items.yml", section = "items"),
            onBeforeReload = ::beforeItemsReload
        )
    )
    val items: EcoItemService = EcoItemService(registry)

    val holders = MaterialHolders(plugin)
    val materialRegistry: ConfigDrivenRegistry<Material> = ConfigDrivenRegistry(
        id = "material",
        directory = "materials",
        displayName = "materials",
        loader = MaterialLoader(plugin, premium),
        report = report,
        options = CategoryOptions(onBeforeReload = holders::clear)
    )
    val materials = MaterialService(materialRegistry, ::materialItemsOf)
    val materialItems = MaterialItems(materials, items, plugin)
    val modularItems = ModularItemService(items, materials)

    val permissions = WorkstationRecipePermissions(plugin)
    val recipes: ItemRecipeRegistrar =
        ItemRecipeRegistrar(plugin, WorkstationRecipeRegistrar(plugin, materials, permissions), permissions)

    // Deprecated and deliberately silent: its own report is never logged.
    val standaloneRecipes = StandaloneRecipeRegistrar(plugin)
    val recipeRegistry: ConfigDrivenRegistry<StandaloneRecipe> = ConfigDrivenRegistry(
        id = "recipe",
        directory = "recipes",
        displayName = "recipes",
        loader = StandaloneRecipeLoader(premium, standaloneRecipes),
        report = LoadReport(),
        options = CategoryOptions(
            legacyLocation = LegacyLocation(filename = "items.yml", section = "recipes"),
            onBeforeReload = standaloneRecipes::unregisterAll
        )
    )
    val standaloneRecipeService = RecipeService(recipeRegistry, standaloneRecipes)

    private fun itemService(): EcoItemService = items

    private fun beforeItemsReload() {
        recipes.unregisterAll()
        loader.reset()
    }

    private fun materialItemsOf(): MaterialItems = materialItems
}
