package wiki.ecohub.ecoitems.rarity.integration

import wiki.ecohub.ecoitems.core.error.LoadContext
import wiki.ecohub.ecoitems.core.registry.ConfigLoader
import wiki.ecohub.ecoitems.rarity.service.Rarity
import wiki.ecohub.ecoitems.rarity.service.RarityService
import wiki.ecohub.config.Config
import wiki.ecohub.core.plugin.EcoPlugin
import wiki.ecohub.game.item.Items
import wiki.ecohub.game.item.lookup.EmptyTestableItem
import wiki.ecohub.ui.text.StringUtils

/** Reads a rarity from rarities/, and makes it a `ecoitems:<id>` item tag. */
class RarityLoader(
    private val plugin: EcoPlugin,
    private val rarities: () -> RarityService
) : ConfigLoader<Rarity> {
    override fun load(id: String, config: Config, context: LoadContext): Rarity {
        val rarity = Rarity(
            id = id,
            items = config.getStrings("items")
                .map { Items.lookup(it) }
                .filterNot { it is EmptyTestableItem },
            weight = config.getInt("weight"),
            lore = config.getFormattedStrings("lore"),
            loreComponents = config.getStrings("lore").map { StringUtils.formatToRichComponent(it) }
        )

        if (id != "item") {
            Items.registerTag(RarityTag(plugin, rarity, rarities()))
        }

        return rarity
    }
}
