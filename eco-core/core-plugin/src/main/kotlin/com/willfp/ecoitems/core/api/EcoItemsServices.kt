package com.willfp.ecoitems.core.api

import com.willfp.ecoitems.api.EcoItemsApi
import com.willfp.ecoitems.api.EcoItemsContent
import com.willfp.ecoitems.api.block.BlocksManager
import com.willfp.ecoitems.api.furniture.FurnitureManager
import com.willfp.ecoitems.api.item.EcoItemsManager
import com.willfp.ecoitems.api.loot.LootManager
import com.willfp.ecoitems.api.material.MaterialsManager
import com.willfp.ecoitems.api.rarity.RaritiesManager
import com.willfp.ecoitems.blocks.integration.BlockComponents
import com.willfp.ecoitems.core.content.ContentComponents
import com.willfp.ecoitems.furniture.integration.FurnitureComponents
import com.willfp.ecoitems.items.integration.ItemComponents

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
