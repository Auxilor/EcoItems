package wiki.ecohub.ecoitems.rarity.ui

import wiki.ecohub.ecoitems.core.config.EcoItemsSettings
import wiki.ecohub.ecoitems.rarity.service.RarityService
import net.kyori.adventure.text.Component
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.ui.display.DisplayContext
import wiki.ecohub.ui.display.DisplayModule
import wiki.ecohub.ui.display.DisplayPriority

class RarityDisplay(
    plugin: EcoPlugin,
    private val settings: EcoItemsSettings,
    private val rarities: RarityService
) : DisplayModule(plugin, DisplayPriority.HIGHEST.weight + 1) {
    override fun display(context: DisplayContext) {
        val isShown = settings.rarityEnabled && !context.getProperties().inGui
        val baseRarity = if (isShown) rarities.rarityOf(context.getItemStack()) else null
        val rarity = when {
            !isShown || baseRarity?.id == "none" -> null
            baseRarity != null -> baseRarity
            settings.rarityDisplayDefault -> rarities.getDefaultRarity()
            else -> null
        }

        if (rarity != null) {
            val lines = if (settings.rarityBlankLoreLine) {
                listOf(Component.empty()) + rarity.loreComponents
            } else {
                rarity.loreComponents
            }
            context.getLore().append(lines)
        }
    }
}
