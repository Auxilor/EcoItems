package wiki.ecohub.ecoitems.core.api

import wiki.ecohub.ecoitems.api.EcoItemsApi
import wiki.ecohub.ecoitems.api.EcoItemsContent
import wiki.ecohub.ecoitems.api.block.BlocksManager
import wiki.ecohub.ecoitems.api.furniture.FurnitureManager
import wiki.ecohub.ecoitems.api.item.EcoItemsManager
import wiki.ecohub.ecoitems.api.loot.LootManager
import wiki.ecohub.ecoitems.api.material.MaterialsManager
import wiki.ecohub.ecoitems.api.rarity.RaritiesManager
import wiki.ecohub.ecoitems.blocks.integration.BlockComponents
import wiki.ecohub.ecoitems.core.content.ContentComponents
import wiki.ecohub.ecoitems.furniture.integration.FurnitureComponents
import wiki.ecohub.ecoitems.items.integration.ItemComponents

/** The API, as registered with the services manager. */
class EcoItemsServices(
    override val rarities: RaritiesManager,
    itemComponents: ItemComponents,
    blockComponents: BlockComponents,
    furnitureComponents: FurnitureComponents,
    contentComponents: ContentComponents
) : EcoItemsApi {
    override val items: EcoItemsManager = itemComponents.items
    override val materials: MaterialsManager = itemComponents.materials
    override val blocks: BlocksManager = blockComponents.blocks
    override val furniture: FurnitureManager = furnitureComponents.actions
    override val loot: LootManager = contentComponents.loots
    override val content: EcoItemsContent =
        EcoItemsContentServices(contentComponents, itemComponents.standaloneRecipeService)
}
