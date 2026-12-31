package wiki.ecohub.ecoitems.core.api

import wiki.ecohub.ecoitems.api.rarity.RaritiesManager
import wiki.ecohub.ecoitems.blocks.integration.BlockComponents
import wiki.ecohub.ecoitems.core.content.ContentComponents
import wiki.ecohub.ecoitems.furniture.integration.FurnitureComponents
import wiki.ecohub.ecoitems.items.integration.ItemComponents
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test

class EcoItemsServicesTest {
    private val rarities = mockk<RaritiesManager>()
    private val catalog = mockk<ItemComponents>(relaxed = true)
    private val blocks = mockk<BlockComponents>(relaxed = true)
    private val furniture = mockk<FurnitureComponents>(relaxed = true)
    private val content = mockk<ContentComponents>(relaxed = true)
    private val api = EcoItemsServices(rarities, catalog, blocks, furniture, content)

    @Test
    fun `exposes item managers`() {
        assertSame(rarities, api.rarities)
        assertSame(catalog.items, api.items)
        assertSame(catalog.materials, api.materials)
        assertSame(catalog.standaloneRecipeService, api.content.recipes)
    }

    @Test
    fun `exposes world managers`() {
        assertSame(blocks.blocks, api.blocks)
        assertSame(furniture.actions, api.furniture)
    }

    @Test
    fun `exposes content managers`() {
        assertSame(content.loots, api.loot)
        assertSame(content.glyphs, api.content.glyphs)
        assertSame(content.huds, api.content.huds)
        assertSame(content.paintings, api.content.paintings)
        assertSame(content.sounds, api.content.sounds)
        assertSame(content.dialogs, api.content.dialogs)
    }
}
