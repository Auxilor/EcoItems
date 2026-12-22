package wiki.ecohub.ecoitems.furniture.service

import wiki.ecohub.ecoitems.api.item.EcoItem as ApiEcoItem
import wiki.ecohub.ecoitems.items.service.EcoItem
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.bukkit.NamespacedKey
import org.bukkit.block.Block
import org.bukkit.entity.Entity
import org.bukkit.entity.ItemDisplay
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FurnitureActionsTest {
    private val chair = mockk<EcoItem>()
    private val entity = mockk<Entity>()
    private val display = mockk<ItemDisplay>()
    private val placed = mockk<PlacedFurniture>(relaxed = true) {
        every { item } returns chair
        every { base } returns display
    }
    private val service = mockk<FurnitureService> {
        every { fromEntity(any()) } returns null
        every { fromEntity(entity) } returns placed
    }
    private val placer = mockk<FurniturePlacer>()
    private val connections = mockk<FurnitureConnections>(relaxed = true)
    private val actions = FurnitureActions(service, placer, connections)

    private fun apiItem(key: String) = mockk<ApiEcoItem> { every { id } returns NamespacedKey("ecoitems", key) }

    @Test
    fun `finds furniture by entity`() = assertSame(chair, actions.getFurniture(entity))

    @Test
    fun `other entity is not furniture`() = assertNull(actions.getFurniture(mockk()))

    @Test
    fun `places furniture`() {
        val config = mockk<Furniture>()
        val origin = mockk<Block>()
        every { service.item("chair") } returns chair
        every { chair.furniture } returns config
        every {
            placer.place(item = chair, furniture = config, origin = origin, yaw = 90f, pitch = 0f)
        } returns placed
        assertSame(display, actions.placeFurniture(apiItem("chair"), origin, 90f))
        verify { connections.update(placed) }
    }

    @Test
    fun `non furniture places nothing`() {
        every { service.item("ruby") } returns null
        assertNull(actions.placeFurniture(apiItem("ruby"), mockk(), 0f))
    }

    @Test
    fun `removes furniture`() {
        assertTrue(actions.removeFurniture(entity, drop = true))
        verify { placed.remove(null, true) }
    }

    @Test
    fun `removing non furniture fails`() = assertFalse(actions.removeFurniture(mockk(), drop = false))
}
