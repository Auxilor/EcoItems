package wiki.ecohub.ecoitems.loots.integration

import wiki.ecohub.ecoitems.core.error.LoadContext
import wiki.ecohub.ecoitems.core.registry.ConfigLoader
import wiki.ecohub.ecoitems.loots.service.Loot
import wiki.ecohub.config.Config
import wiki.ecohub.config.section.separatorAmbivalent
import wiki.ecohub.core.plugin.EcoPlugin

/** Reads a loot table from loots/. */
class LootLoader(
    private val plugin: EcoPlugin
) : ConfigLoader<Loot> {
    override fun load(id: String, config: Config, context: LoadContext): Loot =
        Loot(plugin, id, config.separatorAmbivalent())
}
