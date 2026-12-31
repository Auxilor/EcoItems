package wiki.ecohub.ecoitems.rarity.integration

import org.bukkit.inventory.ItemStack
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.ecoitems.core.config.EcoItemsSettings
import wiki.ecohub.ecoitems.core.error.LoadReport
import wiki.ecohub.ecoitems.core.registry.CategoryOptions
import wiki.ecohub.ecoitems.core.registry.ConfigDrivenRegistry
import wiki.ecohub.ecoitems.rarity.service.Rarity
import wiki.ecohub.ecoitems.rarity.service.RarityService

/** The rarity feature: its config folder and the service reading it, which each need the other. */
class RarityComponents(
    plugin: EcoPlugin,
    settings: EcoItemsSettings,
    report: LoadReport,
    configuredRarity: (ItemStack) -> Rarity?
) {
    val registry: ConfigDrivenRegistry<Rarity> = ConfigDrivenRegistry(
        id = "rarity",
        directory = "rarities",
        displayName = "rarities",
        loader = RarityLoader(plugin, ::service),
        report = report,
        options = CategoryOptions(onBeforeReload = ::invalidate)
    )

    val rarities: RarityService = RarityService(plugin, settings, registry, configuredRarity)

    private fun service(): RarityService = rarities

    private fun invalidate() {
        rarities.invalidate()
    }
}
