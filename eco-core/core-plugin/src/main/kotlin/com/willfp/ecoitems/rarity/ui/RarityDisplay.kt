package com.willfp.ecoitems.rarity.ui

import com.willfp.ecoitems.core.config.EcoItemsSettings
import com.willfp.ecoitems.rarity.service.RarityService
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
        if (!settings.rarityEnabled) {
            return
        }

        if (context.getProperties().inGui) {
            return
        }

        val baseRarity = rarities.rarityOf(context.getItemStack())

        if (baseRarity == null && !settings.rarityDisplayDefault) {
            return
        }

        if (baseRarity?.id == "none") {
            return
        }

        val rarity = baseRarity ?: rarities.getDefaultRarity() ?: return

        if (settings.rarityBlankLoreLine) {
            context.getLore().append(listOf(Component.empty()) + rarity.loreComponents)
        } else {
            context.getLore().append(rarity.loreComponents)
        }
    }
}
