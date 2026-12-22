package wiki.ecohub.ecoitems.blocks.service

import io.mockk.every
import io.mockk.mockk
import io.mockk.spyk
import org.bukkit.Location
import org.bukkit.block.Block
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test

class EcoBlockServiceTest {
    private val ore = mockk<EcoBlock> { every { id } returns "ruby_ore" }
    private val service = spyk(EcoBlockService(mockk(), mockk(), mockk())) {
        every { getBlocks() } returns listOf(ore)
        every { getBlock(any()) } returns null
        every { getBlock("ruby_ore") } returns ore
    }
    private val world = mockk<Block>()

    @Test
    fun `lists every block`() = assertEquals(listOf(ore), service.getBlocks().toList())

    @Test
    fun `finds a block by id`() = assertSame(ore, service.getBlock("ruby_ore"))

    @Test
    fun `finds the block in the world`() {
        every { service.blockAt(world) } returns PlacedBlock(ore, 0)
        assertSame(ore, service.getBlockAt(world))
    }

    @Test
    fun `vanilla block is null`() {
        every { service.blockAt(world) } returns null
        assertNull(service.getBlockAt(world))
    }

    @Test
    fun `places a loaded block`() {
        val location = mockk<Location>()
        every { service.place(ore, location, 0) } returns world
        assertSame(world, service.placeBlock(ore, location))
    }

    @Test
    fun `unloaded block places nothing`() {
        val other = mockk<EcoBlock> { every { id } returns "sapphire_ore" }
        assertNull(service.placeBlock(other, mockk()))
    }
}
