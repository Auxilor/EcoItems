package wiki.ecohub.ecoitems.blocks.service

import wiki.ecohub.ecoitems.api.event.EcoBlockPlaceEvent
import io.mockk.every
import java.util.concurrent.CopyOnWriteArrayList
import io.mockk.mockk
import org.bukkit.block.Block
import org.bukkit.entity.Player
import org.bukkit.event.Event
import org.bukkit.event.block.BlockPlaceEvent
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import wiki.ecohub.core.plugin.EcoPlugin

class BlockPlacementsTest {
    private val fired = CopyOnWriteArrayList<Event>()
    private val target = mockk<Block>()
    private val placer = mockk<Player>()

    private fun placeEvent(cancelled: Boolean) = mockk<BlockPlaceEvent> {
        every { isCancelled } returns cancelled
        every { canBuild() } returns true
        every { block } returns target
        every { player } returns placer
    }

    private fun placements(allow: Boolean) =
        BlockPlacements(
            plugin = mockk<EcoPlugin>(relaxed = true),
            settings = mockk(),
            events = { event ->
                fired += event
                allow
            },
            active = { true }
        )

    @Test
    fun `fires the place event`() {
        assertTrue(placements(allow = true).callPlaceEvent(placeEvent(cancelled = false), "ruby_ore"))
        assertEquals("ruby_ore", (fired.single() as EcoBlockPlaceEvent).blockId)
    }

    @Test
    fun `cancelled place event refuses`() =
        assertFalse(placements(allow = false).callPlaceEvent(placeEvent(cancelled = false), "ruby_ore"))

    @Test
    fun `bukkit cancel skips our event`() {
        assertFalse(placements(allow = true).callPlaceEvent(placeEvent(cancelled = true), "ruby_ore"))
        assertTrue(fired.isEmpty())
    }
}
