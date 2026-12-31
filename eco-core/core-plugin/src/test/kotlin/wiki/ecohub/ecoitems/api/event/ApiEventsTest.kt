package wiki.ecohub.ecoitems.api.event

import io.mockk.mockk
import org.bukkit.block.Block
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ApiEventsTest {
    private val block = mockk<Block>()
    private val player = mockk<Player>()

    @Test
    fun `block place event fields`() {
        val event = EcoBlockPlaceEvent(block, "ruby_ore", player)
        assertSame(block, event.block)
        assertEquals("ruby_ore", event.blockId)
        assertSame(player, event.player)
        assertSame(EcoBlockPlaceEvent.handlerList, event.handlers)
    }

    @Test
    fun `block place event cancels`() {
        val event = EcoBlockPlaceEvent(block, "ruby_ore", player)
        assertFalse(event.isCancelled)
        event.isCancelled = true
        assertTrue(event.isCancelled)
    }

    @Test
    fun `block break event fields`() {
        val event = EcoBlockBreakEvent(block, "ruby_ore", player)
        assertSame(block, event.block)
        assertEquals("ruby_ore", event.blockId)
        assertSame(player, event.player)
        assertSame(EcoBlockBreakEvent.handlerList, event.handlers)
    }

    @Test
    fun `block break event cancels`() {
        val event = EcoBlockBreakEvent(block, "ruby_ore", player)
        event.isCancelled = true
        assertTrue(event.isCancelled)
    }

    @Test
    fun `furniture place event fields`() {
        val event = FurniturePlaceEvent(block, "chair", player)
        assertSame(block, event.origin)
        assertEquals("chair", event.furnitureId)
        assertSame(player, event.player)
        assertSame(FurniturePlaceEvent.handlerList, event.handlers)
    }

    @Test
    fun `furniture place cancels`() {
        val event = FurniturePlaceEvent(block, "chair", player)
        event.isCancelled = true
        assertTrue(event.isCancelled)
    }

    @Test
    fun `furniture break event fields`() {
        val entity = mockk<Entity>()
        val event = FurnitureBreakEvent(entity, "chair", player)
        assertSame(entity, event.entity)
        assertEquals("chair", event.furnitureId)
        assertSame(player, event.player)
        assertSame(FurnitureBreakEvent.handlerList, event.handlers)
    }

    @Test
    fun `furniture break cancels`() {
        val event = FurnitureBreakEvent(mockk(), "chair", player)
        event.isCancelled = true
        assertTrue(event.isCancelled)
    }

    @Test
    fun `drop event fields`() {
        val tool = mockk<ItemStack>()
        val items = mutableListOf<ItemStack>()
        val event = EcoBlockDropEvent(block, "ruby_ore", player, tool, items, 3)
        assertSame(tool, event.tool)
        assertSame(items, event.items)
        assertEquals(3, event.xp)
        assertSame(EcoBlockDropEvent.handlerList, event.handlers)
    }

    @Test
    fun `drop event cancels`() {
        val event = EcoBlockDropEvent(block, "ruby_ore", null, null, mutableListOf(), 0)
        event.isCancelled = true
        assertTrue(event.isCancelled)
    }
}
