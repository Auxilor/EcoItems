package wiki.ecohub.ecoitems.loots.service

import wiki.ecohub.ecoitems.core.registry.ConfigDrivenRegistry
import io.mockk.every
import io.mockk.mockk
import org.bukkit.Location
import org.bukkit.entity.Player
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class LootServiceTest {
    private val loot = mockk<Loot>()
    private val registry = mockk<ConfigDrivenRegistry<Loot>> { every { all() } returns listOf(loot) }
    private val service = LootService(registry)
    private val player = mockk<Player>()

    @Test
    fun `lists the registry's loot`() = assertEquals(listOf(loot), service.all().toList())

    @Test
    fun `no world rolls nothing`() {
        val location = mockk<Location> { every { world } returns null }
        assertNull(service.rollFishing(location, player))
    }

}
